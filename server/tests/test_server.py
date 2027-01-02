import re
from datetime import timedelta

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.orm import sessionmaker

from app import main as server_main
from app import models as server_models


@pytest.fixture()
def client(tmp_path):
    db_path = tmp_path / "test_playwithmy.db"
    test_engine = server_models.create_db_engine(f"sqlite:///{db_path}")
    test_session_local = sessionmaker(autocommit=False, autoflush=False, bind=test_engine)
    server_models.init_db(test_engine)

    # Override DB session for both HTTP endpoints and WebSockets
    server_models.engine = test_engine
    server_models.SessionLocal = test_session_local
    server_main.SessionLocal = test_session_local
    server_main.settings.admin_username = "admin"
    server_main.settings.admin_password = "secret"
    server_main.settings.invite_ttl_seconds = 120

    with TestClient(server_main.app) as c:
        yield c


def auth_header(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def admin_post(client: TestClient, path: str, **kwargs):
    """POST to an admin endpoint, attaching a CSRF token fetched from the /admin panel."""
    html = client.get("/admin", auth=("admin", "secret")).text
    match = re.search(r'name="csrf" value="([^"]+)"', html)
    assert match, "admin panel did not embed a CSRF token"
    data = dict(kwargs.pop("data", None) or {})
    data["csrf"] = match.group(1)
    return client.post(path, data=data, auth=("admin", "secret"), **kwargs)


def test_health(client: TestClient):
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "ok"


def test_registration_requires_admin_approval_before_adding_friends(client: TestClient):
    r1 = client.post("/api/register", json={"display_name": "Antek"})
    assert r1.status_code == 201
    antek = r1.json()
    assert len(antek["user_id"]) == 6
    assert antek["status"] == "PENDING"

    # Unapproved user cannot list friends
    denied = client.get("/api/friends", headers=auth_header(antek["auth_token"]))
    assert denied.status_code == 403

    # Admin panel requires Basic Auth
    unauth_admin = client.get("/admin")
    assert unauth_admin.status_code == 401

    # Admin approves Antek
    approve = admin_post(client, f"/admin/users/{antek['user_id']}/approve", follow_redirects=False)
    assert approve.status_code == 303

    me = client.get("/api/me", headers=auth_header(antek["auth_token"]))
    assert me.status_code == 200
    assert me.json()["status"] == "APPROVED"


def test_friends_by_exact_id_and_2_minute_invite_flow(client: TestClient):
    antek = client.post("/api/register", json={"display_name": "Antek"}).json()
    babcia = client.post("/api/register", json={"display_name": "Babcia Zosia"}).json()

    # Approve both via admin
    admin_post(client, f"/admin/users/{antek['user_id']}/approve")
    admin_post(client, f"/admin/users/{babcia['user_id']}/approve")

    # Cannot invite someone who is not on friends list yet
    no_friend_invite = client.post(
        "/api/invites",
        headers=auth_header(antek["auth_token"]),
        json={"to_user_id": babcia["user_id"]},
    )
    assert no_friend_invite.status_code == 403

    # Add friend by exact ID (mutual)
    add = client.post(
        "/api/friends",
        headers=auth_header(antek["auth_token"]),
        json={"friend_id": babcia["user_id"]},
    )
    assert add.status_code == 201
    assert add.json()["display_name"] == "Babcia Zosia"

    babcia_friends = client.get("/api/friends", headers=auth_header(babcia["auth_token"])).json()
    assert len(babcia_friends) == 1
    assert babcia_friends[0]["user_id"] == antek["user_id"]

    # Send invite (valid 2 minutes)
    inv_resp = client.post(
        "/api/invites",
        headers=auth_header(antek["auth_token"]),
        json={"to_user_id": babcia["user_id"]},
    )
    assert inv_resp.status_code == 201
    invite = inv_resp.json()
    assert invite["status"] == "PENDING"
    assert 100 <= invite["remaining_seconds"] <= 120

    # Babcia sees incoming invite and accepts it
    incoming = client.get("/api/invites/incoming", headers=auth_header(babcia["auth_token"])).json()
    assert len(incoming) == 1
    assert incoming[0]["invite_id"] == invite["invite_id"]

    accept = client.post(
        f"/api/invites/{invite['invite_id']}/accept",
        headers=auth_header(babcia["auth_token"]),
    )
    assert accept.status_code == 200
    assert accept.json()["status"] == "ACCEPTED"

    # Both peers can now exchange WebRTC SDP signaling over /ws/signal/{invite_id}
    with client.websocket_connect(
        f"/ws/signal/{invite['invite_id']}?token={antek['auth_token']}"
    ) as ws_antek:
        with client.websocket_connect(
            f"/ws/signal/{invite['invite_id']}?token={babcia['auth_token']}"
        ) as ws_babcia:
            # Consume peer_joined messages
            assert ws_antek.receive_json()["type"] == "peer_joined"
            assert ws_babcia.receive_json()["type"] == "peer_joined"

            ws_antek.send_json({"type": "offer", "sdp": "v=0-fake-sdp"})
            relayed = ws_babcia.receive_json()
            assert relayed["type"] == "offer"
            assert relayed["sdp"] == "v=0-fake-sdp"
            assert relayed["from"] == antek["user_id"]


def test_expired_invite_cannot_be_accepted(client: TestClient):
    u1 = client.post("/api/register", json={"display_name": "Kasia"}).json()
    u2 = client.post("/api/register", json={"display_name": "Dziadek"}).json()
    admin_post(client, f"/admin/users/{u1['user_id']}/approve")
    admin_post(client, f"/admin/users/{u2['user_id']}/approve")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    invite = client.post(
        "/api/invites",
        headers=auth_header(u1["auth_token"]),
        json={"to_user_id": u2["user_id"]},
    ).json()

    # Force expiration past 2 minutes directly in DB
    db = server_models.SessionLocal()
    try:
        row = db.get(server_models.Invite, invite["invite_id"])
        row.expires_at = server_models.utc_now() - timedelta(seconds=5)
        db.commit()
    finally:
        db.close()

    resp = client.post(
        f"/api/invites/{invite['invite_id']}/accept",
        headers=auth_header(u2["auth_token"]),
    )
    assert resp.status_code == 410


def test_avatars_and_pending_chat_flags_and_chat_signaling(client: TestClient):
    u1 = client.post("/api/register", json={"display_name": "Mama"}).json()
    u2 = client.post("/api/register", json={"display_name": "Tomek"}).json()
    admin_post(client, f"/admin/users/{u1['user_id']}/approve")
    admin_post(client, f"/admin/users/{u2['user_id']}/approve")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    # Upload avatar for u1
    av = client.put(
        "/api/me/avatar",
        headers=auth_header(u1["auth_token"]),
        json={"avatar_b64": "ZmFrZS1qcGVn"},
    )
    assert av.status_code == 200
    assert av.json()["avatar_version"] == 1

    # u2 sees avatar_version=1 in friends list and can fetch avatar
    friends = client.get("/api/friends", headers=auth_header(u2["auth_token"])).json()
    assert friends[0]["avatar_version"] == 1
    got_av = client.get(f"/api/users/{u1['user_id']}/avatar", headers=auth_header(u2["auth_token"])).json()
    assert got_av["avatar_b64"] == "ZmFrZS1qcGVn"

    # u1 flags pending P2P chat message for u2
    flagged = client.post(
        "/api/chat/notify",
        headers=auth_header(u1["auth_token"]),
        json={"to_user_id": u2["user_id"], "count": 2},
    )
    assert flagged.status_code == 200
    assert flagged.json()["pending_count"] == 2

    # u2 sees pending flag via GET /api/chat/pending
    pending = client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json()
    assert len(pending) == 1
    assert pending[0]["from_user_id"] == u1["user_id"]
    assert pending[0]["pending_count"] == 2

    # u2 requests P2P chat sync room and relays SDP over /ws/chat-signal/{room_id}
    sync_resp = client.post(
        "/api/chat/sync-request",
        headers=auth_header(u2["auth_token"]),
        json={"peer_user_id": u1["user_id"]},
    ).json()
    room_id = sync_resp["room_id"]
    with client.websocket_connect(f"/ws/chat-signal/{room_id}?token={u1['auth_token']}") as ws1:
        with client.websocket_connect(f"/ws/chat-signal/{room_id}?token={u2['auth_token']}") as ws2:
            assert ws1.receive_json()["type"] == "peer_joined"
            assert ws2.receive_json()["type"] == "peer_joined"
            ws2.send_json({"type": "offer", "sdp": "chat-sdp"})
            assert ws1.receive_json()["sdp"] == "chat-sdp"

    # u2 acknowledges receipt -> pending flag cleared
    ack = client.post(
        "/api/chat/ack",
        headers=auth_header(u2["auth_token"]),
        json={"from_user_id": u1["user_id"]},
    )
    assert ack.status_code == 200
    assert client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json() == []


def _create_approved_user(client: TestClient, name: str) -> dict:
    user = client.post("/api/register", json={"display_name": name}).json()
    resp = admin_post(client, f"/admin/users/{user['user_id']}/approve")
    assert resp.status_code in (200, 303)
    return user


def test_cannot_add_self_or_unknown_and_remove_friend_is_mutual(client: TestClient):
    u1 = _create_approved_user(client, "Ola")
    u2 = _create_approved_user(client, "Piotr")
    pending = client.post("/api/register", json={"display_name": "Nowy"}).json()

    # Cannot add self
    self_add = client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u1["user_id"]})
    assert self_add.status_code == 400

    # Cannot add unapproved or nonexistent user
    assert client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": pending["user_id"]}).status_code == 404
    assert client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": "ZZZZZZ"}).status_code == 404

    # Add & remove friend removes both directions
    assert client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]}).status_code == 201
    assert client.delete(f"/api/friends/{u2['user_id']}", headers=auth_header(u1["auth_token"])).status_code == 200
    assert client.get("/api/friends", headers=auth_header(u1["auth_token"])).json() == []
    assert client.get("/api/friends", headers=auth_header(u2["auth_token"])).json() == []


def test_non_friends_blocked_from_avatars_chat_flags_and_chat_signaling(client: TestClient):
    u1 = _create_approved_user(client, "Adam")
    u2 = _create_approved_user(client, "Ewa")

    client.put("/api/me/avatar", headers=auth_header(u1["auth_token"]), json={"avatar_b64": "AAAA"})

    # Own avatar is allowed
    own = client.get(f"/api/users/{u1['user_id']}/avatar", headers=auth_header(u1["auth_token"]))
    assert own.status_code == 200
    assert own.json()["avatar_b64"] == "AAAA"

    # Non-friend cannot read avatar, flag chat, or request chat sync
    assert client.get(f"/api/users/{u1['user_id']}/avatar", headers=auth_header(u2["auth_token"])).status_code == 403
    assert client.post("/api/chat/notify", headers=auth_header(u2["auth_token"]), json={"to_user_id": u1["user_id"]}).status_code == 403
    assert client.post("/api/chat/sync-request", headers=auth_header(u2["auth_token"]), json={"peer_user_id": u1["user_id"]}).status_code == 403

    # Non-friend cannot join /ws/chat-signal room
    room = f"chat:{min(u1['user_id'], u2['user_id'])}:{max(u1['user_id'], u2['user_id'])}"
    with pytest.raises(Exception):
        with client.websocket_connect(f"/ws/chat-signal/{room}?token={u2['auth_token']}") as ws:
            ws.receive_json()


def test_avatar_clear_increments_version(client: TestClient):
    u1 = _create_approved_user(client, "Zosia")
    r1 = client.put("/api/me/avatar", headers=auth_header(u1["auth_token"]), json={"avatar_b64": "aW1n"})
    assert r1.json()["avatar_version"] == 1

    r2 = client.put("/api/me/avatar", headers=auth_header(u1["auth_token"]), json={"avatar_b64": ""})
    assert r2.json()["avatar_version"] == 2
    av = client.get(f"/api/users/{u1['user_id']}/avatar", headers=auth_header(u1["auth_token"])).json()
    assert av["avatar_version"] == 2
    assert av["avatar_b64"] is None


def test_admin_block_revokes_access_and_decline_invite_notifies_sender(client: TestClient):
    u1 = _create_approved_user(client, "Marek")
    u2 = _create_approved_user(client, "Ania")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    # Send invite and decline while sender is connected on /ws/user
    with client.websocket_connect(f"/ws/user?token={u1['auth_token']}") as ws_u1:
        inv = client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).json()
        dec = client.post(f"/api/invites/{inv['invite_id']}/decline", headers=auth_header(u2["auth_token"]))
        assert dec.status_code == 200
        assert dec.json()["status"] == "DECLINED"

        event = ws_u1.receive_json()
        assert event["type"] == "invite_declined"
        assert event["invite_id"] == inv["invite_id"]

    # Declined invite cannot be accepted later
    assert client.post(f"/api/invites/{inv['invite_id']}/accept", headers=auth_header(u2["auth_token"])).status_code == 409

    # Blocking user revokes API access
    admin_post(client, f"/admin/users/{u2['user_id']}/block")
    assert client.get("/api/me", headers=auth_header(u2["auth_token"])).status_code == 403


def test_realtime_ws_presence_chat_pending_and_sync_request(client: TestClient):
    u1 = _create_approved_user(client, "Kuba")
    u2 = _create_approved_user(client, "Basia")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    with client.websocket_connect(f"/ws/user?token={u2['auth_token']}") as ws_u2:
        # Ping/pong works
        ws_u2.send_text("ping")
        assert ws_u2.receive_text() == "pong"

        # u1 sees u2 as online
        friends_of_u1 = client.get("/api/friends", headers=auth_header(u1["auth_token"])).json()
        assert friends_of_u1[0]["online"] is True

        # u1 notifies pending chat -> u2 receives real-time chat_pending over WS
        client.post("/api/chat/notify", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"], "count": 1})
        ev1 = ws_u2.receive_json()
        assert ev1["type"] == "chat_pending"
        assert ev1["from_user_id"] == u1["user_id"]
        assert ev1["pending_count"] == 1

        # Second notify increments pending_count and shows up in /api/friends
        client.post("/api/chat/notify", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"], "count": 1})
        ev2 = ws_u2.receive_json()
        assert ev2["pending_count"] == 2
        friends_of_u2 = client.get("/api/friends", headers=auth_header(u2["auth_token"])).json()
        assert friends_of_u2[0]["pending_messages"] == 2

        # u1 requests chat sync -> u2 receives chat_sync_request over WS
        sync = client.post("/api/chat/sync-request", headers=auth_header(u1["auth_token"]), json={"peer_user_id": u2["user_id"]}).json()
        assert sync["peer_online"] is True
        ev3 = ws_u2.receive_json()
        assert ev3["type"] == "chat_sync_request"
        assert ev3["room_id"] == sync["room_id"]


def test_legacy_db_migration_adds_avatar_columns(tmp_path):
    from sqlalchemy import inspect, text

    db_path = tmp_path / "legacy.db"
    eng = server_models.create_db_engine(f"sqlite:///{db_path}")
    with eng.begin() as conn:
        conn.execute(
            text(
                "CREATE TABLE users ("
                "id VARCHAR(12) PRIMARY KEY, "
                "display_name VARCHAR(64) NOT NULL, "
                "auth_token VARCHAR(64) NOT NULL, "
                "fcm_token VARCHAR(255), "
                "status VARCHAR(16) NOT NULL, "
                "created_at DATETIME NOT NULL)"
            )
        )

    server_models.init_db(eng)
    cols = {c["name"] for c in inspect(eng).get_columns("users")}
    assert "avatar_b64" in cols
    assert "avatar_version" in cols
    assert "pending_chat_flags" in inspect(eng).get_table_names()


def test_admin_delete_user_removes_account_and_related_records(client: TestClient):
    u1 = _create_approved_user(client, "DoUsuniecia")
    u2 = _create_approved_user(client, "Zostaje")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})
    client.post("/api/chat/notify", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"], "count": 2})
    client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]})

    # Admin panel includes delete action button
    admin_html = client.get("/admin", auth=("admin", "secret")).text
    assert f'/admin/users/{u1["user_id"]}/delete' in admin_html

    # Delete u1 via admin panel
    del_resp = admin_post(client, f'/admin/users/{u1["user_id"]}/delete', follow_redirects=False)
    assert del_resp.status_code == 303

    # Deleted user's token now gets 401
    assert client.get("/api/me", headers=auth_header(u1["auth_token"])).status_code == 401

    # Friend's list and pending flags/invites are completely cleaned up
    assert client.get("/api/friends", headers=auth_header(u2["auth_token"])).json() == []
    assert client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json() == []
    assert client.get("/api/invites/incoming", headers=auth_header(u2["auth_token"])).json() == []

    # Deleting nonexistent user returns 404
    assert admin_post(client, "/admin/users/NOPE99/delete").status_code == 404


def test_realtime_leave_signal_room_does_not_evict_newer_socket():
    import asyncio
    from app.realtime import RealtimeManager

    class DummyWs:
        async def accept(self):
            pass

        async def send_json(self, data):
            pass

    rm = RealtimeManager()
    old_ws = DummyWs()
    new_ws = DummyWs()

    asyncio.run(rm.join_signal_room("room1", "USERA", old_ws))
    asyncio.run(rm.join_signal_room("room1", "USERA", new_ws))

    # Stale old_ws closing must NOT evict new_ws!
    rm.leave_signal_room("room1", "USERA", old_ws)
    assert rm.signal_rooms["room1"]["USERA"] is new_ws

    # Closing new_ws cleanly removes it and deletes empty room
    rm.leave_signal_room("room1", "USERA", new_ws)
    assert "room1" not in rm.signal_rooms


def test_admin_auth_rejects_wrong_credentials_and_unknown_users(client: TestClient):
    assert client.get("/admin", auth=("admin", "wrong")).status_code == 401
    assert client.post("/admin/users/ABC123/approve", auth=("admin", "wrong")).status_code == 401
    assert client.post("/admin/users/ABC123/block", auth=("admin", "wrong")).status_code == 401
    assert client.post("/admin/users/ABC123/delete", auth=("admin", "wrong")).status_code == 401
    # Unknown users return 404 for valid admin
    assert admin_post(client, "/admin/users/NOPE99/approve").status_code == 404
    assert admin_post(client, "/admin/users/NOPE99/block").status_code == 404


def test_register_auth_and_profile_edge_cases(client: TestClient):
    # Whitespace-only display name rejected
    assert client.post("/api/register", json={"display_name": "   "}).status_code == 400
    # Missing / invalid bearer token rejected
    assert client.get("/api/me").status_code == 401
    assert client.get("/api/me", headers={"Authorization": "Bearer invalid"}).status_code == 401

    u = _create_approved_user(client, "ProfilTest")
    # Update FCM token (too short -> 422, valid -> 200)
    assert client.put("/api/me/fcm", headers=auth_header(u["auth_token"]), json={"fcm_token": "short"}).status_code == 422
    assert client.put("/api/me/fcm", headers=auth_header(u["auth_token"]), json={"fcm_token": "fcm-token-1234567890"}).status_code == 200
    # Self-avatar fetch works even with no friends; updating avatar increments version in /api/me
    me_av = client.get(f'/api/users/{u["user_id"]}/avatar', headers=auth_header(u["auth_token"]))
    assert me_av.status_code == 200
    assert me_av.json()["avatar_version"] == 0
    assert client.put("/api/me/avatar", headers=auth_header(u["auth_token"]), json={"avatar_b64": "Zm9v"}).status_code == 200
    assert client.get("/api/me", headers=auth_header(u["auth_token"])).json()["avatar_version"] == 1
    assert client.get(f'/api/users/{u["user_id"]}/avatar', headers=auth_header(u["auth_token"])).json()["avatar_version"] == 1
    # Oversized avatar rejected by validation
    huge_b64 = "A" * 300_000
    assert client.put("/api/me/avatar", headers=auth_header(u["auth_token"]), json={"avatar_b64": huge_b64}).status_code == 422


def test_invite_conflicts_and_foreign_user_paths(client: TestClient):
    u1 = _create_approved_user(client, "Sender")
    u2 = _create_approved_user(client, "Receiver")
    u3 = _create_approved_user(client, "Outsider")

    # Inviting non-friend returns 403
    assert client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).status_code == 403

    # Adding same friend twice is idempotent
    assert client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]}).status_code == 201
    assert client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]}).status_code == 201

    inv = client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).json()
    inv_id = inv["invite_id"]

    # Sender and outsider cannot accept or decline recipient's invite
    assert client.post(f"/api/invites/{inv_id}/accept", headers=auth_header(u1["auth_token"])).status_code == 404
    assert client.post(f"/api/invites/{inv_id}/accept", headers=auth_header(u3["auth_token"])).status_code == 404
    assert client.post(f"/api/invites/{inv_id}/decline", headers=auth_header(u3["auth_token"])).status_code == 404

    # Accepting twice returns 409 on second call; declining after accept returns 409
    assert client.post(f"/api/invites/{inv_id}/accept", headers=auth_header(u2["auth_token"])).status_code == 200
    assert client.post(f"/api/invites/{inv_id}/accept", headers=auth_header(u2["auth_token"])).status_code == 409
    assert client.post(f"/api/invites/{inv_id}/decline", headers=auth_header(u2["auth_token"])).status_code == 409


def test_websocket_auth_rejection_and_ping_pong(client: TestClient):
    from starlette.websockets import WebSocketDisconnect

    u1 = _create_approved_user(client, "WsUser1")
    u2 = _create_approved_user(client, "WsUser2")
    pending = client.post("/api/register", json={"display_name": "PendingWs"}).json()

    # Invalid token and unapproved user rejected on /ws/user
    with pytest.raises(WebSocketDisconnect) as exc_bad:
        with client.websocket_connect("/ws/user?token=invalid_token") as ws:
            ws.receive_text()
    assert exc_bad.value.code == 4401

    with pytest.raises(WebSocketDisconnect) as exc_pending:
        with client.websocket_connect(f'/ws/user?token={pending["auth_token"]}') as ws:
            ws.receive_text()
    assert exc_pending.value.code == 4401

    # Valid user ping -> pong
    with client.websocket_connect(f'/ws/user?token={u1["auth_token"]}') as ws:
        ws.send_text("ping")
        assert ws.receive_text() == "pong"

    # /ws/signal rejects unknown invite
    with pytest.raises(WebSocketDisconnect) as exc_sig:
        with client.websocket_connect(f'/ws/signal/nonexistent?token={u1["auth_token"]}') as ws:
            ws.receive_text()
    assert exc_sig.value.code == 4403

    # /ws/chat-signal rejects non-friend and invalid token
    with pytest.raises(WebSocketDisconnect) as exc_chat:
        with client.websocket_connect(f'/ws/chat-signal/{u2["user_id"]}?token={u1["auth_token"]}') as ws:
            ws.receive_text()
    assert exc_chat.value.code == 4403

    with pytest.raises(WebSocketDisconnect) as exc_chat_bad:
        with client.websocket_connect(f'/ws/chat-signal/{u2["user_id"]}?token=invalid_tok') as ws:
            ws.receive_text()
    assert exc_chat_bad.value.code == 4403


def test_server_extra_edge_branches(client: TestClient, tmp_path, monkeypatch):
    import asyncio
    import json
    import sys
    import types
    from starlette.websockets import WebSocketDisconnect
    from app import push as server_push
    from app.realtime import RealtimeManager

    # 1. Non-Bearer Authorization header -> 401
    assert client.get("/api/me", headers={"Authorization": "Basic abc"}).status_code == 401

    # 2. Invite to blocked friend -> 404; nonexistent invite accept/decline -> 404
    u1 = _create_approved_user(client, "EdgeA")
    u2 = _create_approved_user(client, "EdgeB")
    u3 = _create_approved_user(client, "EdgeC")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})
    assert client.post("/api/invites/does-not-exist/accept", headers=auth_header(u1["auth_token"])).status_code == 404
    assert client.post("/api/invites/does-not-exist/decline", headers=auth_header(u1["auth_token"])).status_code == 404

    # Pending invite cannot be joined on /ws/signal; accepted invite cannot be joined by outsider
    inv = client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).json()
    with pytest.raises(WebSocketDisconnect) as exc_unacc:
        with client.websocket_connect(f'/ws/signal/{inv["invite_id"]}?token={u1["auth_token"]}') as ws:
            ws.receive_text()
    assert exc_unacc.value.code == 4403

    client.post(f'/api/invites/{inv["invite_id"]}/accept', headers=auth_header(u2["auth_token"]))
    with pytest.raises(WebSocketDisconnect) as exc_out:
        with client.websocket_connect(f'/ws/signal/{inv["invite_id"]}?token={u3["auth_token"]}') as ws:
            ws.receive_text()
    assert exc_out.value.code == 4403

    # Non-ping message on /ws/user is ignored safely
    with client.websocket_connect(f'/ws/user?token={u1["auth_token"]}') as ws:
        ws.send_text("hello-ignored")
        ws.send_text("ping")
        assert ws.receive_text() == "pong"

    # Block u2 -> u1 inviting blocked friend returns 404; /admin renders all statuses
    admin_post(client, f'/admin/users/{u2["user_id"]}/block')
    assert client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).status_code == 404
    client.post("/api/register", json={"display_name": "PendingAdminView"})
    admin_html = client.get("/admin", auth=("admin", "secret")).text
    assert "BLOCKED" in admin_html and "PENDING" in admin_html and "APPROVED" in admin_html

    # 3. RealtimeManager dead sockets, multi-socket disconnect, disconnect_all_user_sockets
    class FailingWs:
        def __init__(self, fail_send=False, fail_close=False):
            self.fail_send = fail_send
            self.fail_close = fail_close
            self.closed = False
            self.sent = []

        async def accept(self):
            pass

        async def send_json(self, data):
            if self.fail_send:
                raise RuntimeError("broken pipe")
            self.sent.append(data)

        async def close(self, code=1000):
            if self.fail_close:
                raise RuntimeError("already closed")
            self.closed = True

    rm = RealtimeManager()
    w1 = FailingWs(fail_send=True, fail_close=True)
    w2 = FailingWs()
    asyncio.run(rm.connect_user("U1", w1))
    asyncio.run(rm.connect_user("U1", w2))
    # notify_user prunes dead w1 and delivers to w2
    asyncio.run(rm.notify_user("U1", {"type": "test"}))
    assert w2.sent == [{"type": "test"}]
    assert w1 not in rm.user_sockets.get("U1", set())
    # disconnect_user when unknown user is a no-op; disconnecting 1 of 2 sockets keeps user online
    rm.disconnect_user("UNKNOWN", w1)
    asyncio.run(rm.connect_user("U1", w1))
    rm.disconnect_user("U1", w1)
    assert rm.is_online("U1")
    # disconnect_all_user_sockets handles both failing and healthy sockets + unknown user
    asyncio.run(rm.connect_user("U1", w1))
    asyncio.run(rm.disconnect_all_user_sockets("U1", code=4403))
    assert w2.closed is True
    assert not rm.is_online("U1")
    asyncio.run(rm.disconnect_all_user_sockets("UNKNOWN", code=4403))

    # Signal room dead peer handling & leave on missing room
    p_dead = FailingWs(fail_send=True)
    p_ok = FailingWs()
    asyncio.run(rm.join_signal_room("r1", "A", p_dead))
    asyncio.run(rm.join_signal_room("r1", "B", p_ok))
    asyncio.run(rm.relay_signal("r1", "B", {"type": "ice"}))
    rm.leave_signal_room("missing_room", "A", p_ok)
    rm.leave_signal_room("r1", "A", p_dead)
    rm.leave_signal_room("r1", "B", p_ok)

    # 4. push.py branches (no token, empty sa_path, missing file, 200 ok, 500 fail, exception)
    assert asyncio.run(server_push.send_invite_push(None, "A", "inv1", 120)) is False
    monkeypatch.setattr(server_push.settings, "fcm_service_account_json", "")
    assert asyncio.run(server_push.send_invite_push("tok", "A", "inv1", 120)) is False
    monkeypatch.setattr(server_push.settings, "fcm_service_account_json", str(tmp_path / "does-not-exist.json"))
    assert asyncio.run(server_push.send_invite_push("tok", "A", "inv1", 120)) is False

    # Cover init_db idempotency on an already-migrated DB
    idemp_eng = server_models.create_db_engine(f"sqlite:///{tmp_path / 'idemp.db'}")
    server_models.init_db(idemp_eng)
    server_models.init_db(idemp_eng)

    sa_file = tmp_path / "sa.json"
    sa_file.write_text(json.dumps({"project_id": "demo-proj"}), encoding="utf-8")
    monkeypatch.setattr(server_push.settings, "fcm_service_account_json", str(sa_file))

    class FakeCreds:
        token = "fake-jwt"
        def refresh(self, req):
            pass

    fake_google = types.ModuleType("google")
    fake_auth = types.ModuleType("google.auth")
    fake_transport = types.ModuleType("google.auth.transport")
    fake_requests = types.ModuleType("google.auth.transport.requests")
    fake_requests.Request = lambda: object()
    fake_oauth2 = types.ModuleType("google.oauth2")
    fake_sa = types.ModuleType("google.oauth2.service_account")
    fake_sa.Credentials = types.SimpleNamespace(from_service_account_info=lambda info, scopes: FakeCreds())
    monkeypatch.setitem(sys.modules, "google", fake_google)
    monkeypatch.setitem(sys.modules, "google.auth", fake_auth)
    monkeypatch.setitem(sys.modules, "google.auth.transport", fake_transport)
    monkeypatch.setitem(sys.modules, "google.auth.transport.requests", fake_requests)
    monkeypatch.setitem(sys.modules, "google.oauth2", fake_oauth2)
    monkeypatch.setitem(sys.modules, "google.oauth2.service_account", fake_sa)

    import httpx

    class FakeResp:
        def __init__(self, status_code, text="ok"):
            self.status_code = status_code
            self.text = text

    def make_client(status_code=200, raise_err=False):
        class FakeClient:
            def __init__(self, *a, **kw): pass
            async def __aenter__(self): return self
            async def __aexit__(self, *a): pass
            async def post(self, *a, **kw):
                if raise_err:
                    raise RuntimeError("network down")
                return FakeResp(status_code, "err")
        return FakeClient

    monkeypatch.setattr(httpx, "AsyncClient", make_client(200))
    assert asyncio.run(server_push.send_invite_push("tok", "A", "inv1", 120)) is True

    monkeypatch.setattr(httpx, "AsyncClient", make_client(500))
    assert asyncio.run(server_push.send_invite_push("tok", "A", "inv1", 120)) is False

    monkeypatch.setattr(httpx, "AsyncClient", make_client(raise_err=True))
    assert asyncio.run(server_push.send_invite_push("tok", "A", "inv1", 120)) is False


def test_chat_seq_watermark_prevents_ghost_flags_and_partial_ack_loss(client: TestClient):
    u1 = _create_approved_user(client, "SeqSender")
    u2 = _create_approved_user(client, "SeqRecv")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    with client.websocket_connect(f"/ws/user?token={u2['auth_token']}") as ws_u2:
        # 1. Notify batch seq=100 (count=2)
        r1 = client.post(
            "/api/chat/notify",
            headers=auth_header(u1["auth_token"]),
            json={"to_user_id": u2["user_id"], "count": 2, "latest_seq": 100},
        )
        assert r1.status_code == 200
        assert r1.json()["pending_count"] == 2
        ev = ws_u2.receive_json()
        assert ev["type"] == "chat_pending"
        assert ev["latest_seq"] == 100
        assert ev["pending_count"] == 2

        # 2. Retry same seq=100 -> idempotent (count stays 2, no duplicate WS event)
        r_retry = client.post(
            "/api/chat/notify",
            headers=auth_header(u1["auth_token"]),
            json={"to_user_id": u2["user_id"], "count": 2, "latest_seq": 100},
        )
        assert r_retry.status_code == 200
        assert r_retry.json()["pending_count"] == 2

        # 3. Older seq=90 arriving out of order -> ignored as stale
        r_stale = client.post(
            "/api/chat/notify",
            headers=auth_header(u1["auth_token"]),
            json={"to_user_id": u2["user_id"], "count": 1, "latest_seq": 90},
        )
        assert r_stale.status_code == 200
        assert r_stale.json()["status"] == "stale"
        assert r_stale.json()["pending_count"] == 2

        # 4. Newer message seq=200 arrives before ack(through_seq=100)
        r2 = client.post(
            "/api/chat/notify",
            headers=auth_header(u1["auth_token"]),
            json={"to_user_id": u2["user_id"], "count": 1, "latest_seq": 200},
        )
        assert r2.status_code == 200
        assert r2.json()["pending_count"] == 1
        ev2 = ws_u2.receive_json()
        assert ev2["type"] == "chat_pending"
        assert ev2["latest_seq"] == 200

        # 5. Ack through_seq=100 must NOT wipe out newer seq=200 flag
        ack_partial = client.post(
            "/api/chat/ack",
            headers=auth_header(u2["auth_token"]),
            json={"from_user_id": u1["user_id"], "through_seq": 100},
        )
        assert ack_partial.status_code == 200
        assert ack_partial.json()["status"] == "partial"
        assert ack_partial.json()["pending_count"] == 1
        pending = client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json()
        assert len(pending) == 1
        assert pending[0]["latest_seq"] == 200

        # 6. Ack through_seq=200 clears flag completely & emits chat_acked
        ack_done = client.post(
            "/api/chat/ack",
            headers=auth_header(u2["auth_token"]),
            json={"from_user_id": u1["user_id"], "through_seq": 200},
        )
        assert ack_done.status_code == 200
        assert ack_done.json()["status"] == "cleared"
        assert ack_done.json()["pending_count"] == 0
        ev_ack = ws_u2.receive_json()
        assert ev_ack["type"] == "chat_acked"
        assert ev_ack["from_user_id"] == u1["user_id"]
        assert client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json() == []
        friends = client.get("/api/friends", headers=auth_header(u2["auth_token"])).json()
        assert friends[0]["pending_messages"] == 0
        assert friends[0]["pending_seq"] == 0

        # 7. Delayed notify for seq=200 arriving AFTER ack must NOT resurrect a ghost flag
        r_ghost = client.post(
            "/api/chat/notify",
            headers=auth_header(u1["auth_token"]),
            json={"to_user_id": u2["user_id"], "count": 1, "latest_seq": 200},
        )
        assert r_ghost.status_code == 200
        assert r_ghost.json()["status"] == "already_acked"
        assert r_ghost.json()["pending_count"] == 0
        assert client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json() == []

    # 8. Ack arriving BEFORE delayed notify (watermark row created preemptively)
    r_pre_ack = client.post(
        "/api/chat/ack",
        headers=auth_header(u1["auth_token"]),
        json={"from_user_id": u2["user_id"], "through_seq": 500},
    )
    assert r_pre_ack.json()["status"] == "cleared"
    r_late = client.post(
        "/api/chat/notify",
        headers=auth_header(u2["auth_token"]),
        json={"to_user_id": u1["user_id"], "count": 1, "latest_seq": 500},
    )
    assert r_late.json()["status"] == "already_acked"
    assert client.get("/api/chat/pending", headers=auth_header(u1["auth_token"])).json() == []


def test_get_invite_status_polling_fallback_and_access_control(client: TestClient):
    u1 = _create_approved_user(client, "HostPoll")
    u2 = _create_approved_user(client, "GuestPoll")
    u3 = _create_approved_user(client, "StrangerPoll")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    inv = client.post(
        "/api/invites",
        headers=auth_header(u1["auth_token"]),
        json={"to_user_id": u2["user_id"]},
    ).json()
    inv_id = inv["invite_id"]

    # Sender and recipient can poll PENDING status; outsider gets 404
    r_sender = client.get(f"/api/invites/{inv_id}", headers=auth_header(u1["auth_token"]))
    assert r_sender.status_code == 200
    assert r_sender.json()["status"] == "PENDING"

    r_guest = client.get(f"/api/invites/{inv_id}", headers=auth_header(u2["auth_token"]))
    assert r_guest.status_code == 200
    assert r_guest.json()["status"] == "PENDING"

    assert client.get(f"/api/invites/{inv_id}", headers=auth_header(u3["auth_token"])).status_code == 404
    assert client.get("/api/invites/does-not-exist", headers=auth_header(u1["auth_token"])).status_code == 404

    # After recipient accepts, sender polling sees ACCEPTED even without /ws/user
    assert client.post(f"/api/invites/{inv_id}/accept", headers=auth_header(u2["auth_token"])).status_code == 200
    r_accepted = client.get(f"/api/invites/{inv_id}", headers=auth_header(u1["auth_token"]))
    assert r_accepted.status_code == 200
    assert r_accepted.json()["status"] == "ACCEPTED"

    # Declined invite reports DECLINED
    inv2 = client.post(
        "/api/invites",
        headers=auth_header(u1["auth_token"]),
        json={"to_user_id": u2["user_id"]},
    ).json()
    assert client.post(f"/api/invites/{inv2['invite_id']}/decline", headers=auth_header(u2["auth_token"])).status_code == 200
    r_declined = client.get(f"/api/invites/{inv2['invite_id']}", headers=auth_header(u1["auth_token"]))
    assert r_declined.status_code == 200
    assert r_declined.json()["status"] == "DECLINED"


def test_server_hardening_cleanup_validation_and_ws_disconnect(client: TestClient, tmp_path):
    import asyncio
    from sqlalchemy import inspect, text
    from starlette.websockets import WebSocketDisconnect
    from app.realtime import RealtimeManager

    u1 = _create_approved_user(client, "HardA")
    u2 = _create_approved_user(client, "HardB")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})

    # Invalid base64 avatar rejected
    assert client.put("/api/me/avatar", headers=auth_header(u1["auth_token"]), json={"avatar_b64": "!!!not-b64!!!"}).status_code == 400
    # Self-notify rejected
    assert client.post("/api/chat/notify", headers=auth_header(u1["auth_token"]), json={"to_user_id": u1["user_id"]}).status_code == 400

    # Non-canonical chat-signal room rejected
    non_canonical = f"chat:{max(u1['user_id'], u2['user_id'])}:{min(u1['user_id'], u2['user_id'])}"
    if u1["user_id"] != u2["user_id"]:
        with pytest.raises(WebSocketDisconnect) as exc_nc:
            with client.websocket_connect(f"/ws/chat-signal/{non_canonical}?token={u1['auth_token']}") as ws:
                ws.receive_text()
        assert exc_nc.value.code == 4403

    # Removing friend deletes pending chat flags and expires pending invites
    client.post("/api/chat/notify", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"], "count": 3, "latest_seq": 77})
    client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]})
    assert len(client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json()) == 1
    assert len(client.get("/api/invites/incoming", headers=auth_header(u2["auth_token"])).json()) == 1
    assert client.delete(f"/api/friends/{u2['user_id']}", headers=auth_header(u1["auth_token"])).status_code == 200
    assert client.get("/api/chat/pending", headers=auth_header(u2["auth_token"])).json() == []
    assert client.get("/api/invites/incoming", headers=auth_header(u2["auth_token"])).json() == []

    # Re-add friend, expire invite, decline returns 410
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u2["user_id"]})
    inv = client.post("/api/invites", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).json()
    db = server_models.SessionLocal()
    try:
        row = db.get(server_models.Invite, inv["invite_id"])
        row.expires_at = server_models.utc_now() - timedelta(seconds=10)
        db.commit()
    finally:
        db.close()
    assert client.post(f"/api/invites/{inv['invite_id']}/decline", headers=auth_header(u2["auth_token"])).status_code == 410

    # Block u2 -> notify & sync-request return 404
    admin_post(client, f"/admin/users/{u2['user_id']}/block")
    assert client.post("/api/chat/notify", headers=auth_header(u1["auth_token"]), json={"to_user_id": u2["user_id"]}).status_code == 404
    assert client.post("/api/chat/sync-request", headers=auth_header(u1["auth_token"]), json={"peer_user_id": u2["user_id"]}).status_code == 404

    # disconnect_user_signal_rooms and dead relay cleanup
    class DummyWs:
        def __init__(self, fail_send=False):
            self.fail_send = fail_send
            self.closed = False

        async def accept(self):
            pass

        async def send_json(self, data):
            if self.fail_send:
                raise RuntimeError("dead")

        async def close(self, code=1000):
            self.closed = True

    rm = RealtimeManager()
    dead_ws = DummyWs(fail_send=True)
    ok_ws = DummyWs()
    asyncio.run(rm.join_signal_room("r_clean", "U1", dead_ws))
    asyncio.run(rm.join_signal_room("r_clean", "U2", ok_ws))
    asyncio.run(rm.relay_signal("r_clean", "U2", {"type": "ice"}))
    assert "U1" not in rm.signal_rooms.get("r_clean", {})
    asyncio.run(rm.disconnect_user_signal_rooms("U2", code=4403))
    assert ok_ws.closed is True
    assert "r_clean" not in rm.signal_rooms

    # Malformed frame on /ws/chat-signal cleans up room without leaving zombie entry
    u3 = _create_approved_user(client, "HardC")
    client.post("/api/friends", headers=auth_header(u1["auth_token"]), json={"friend_id": u3["user_id"]})
    room = f"chat:{min(u1['user_id'], u3['user_id'])}:{max(u1['user_id'], u3['user_id'])}"
    with pytest.raises(Exception):
        with client.websocket_connect(f"/ws/chat-signal/{room}?token={u1['auth_token']}") as ws:
            ws.send_text("{not-json")
            ws.receive_text()
    assert room not in server_main.realtime.signal_rooms

    # Migration adds latest_seq & acked_seq to legacy pending_chat_flags table
    db_path = tmp_path / "legacy_flags.db"
    eng = server_models.create_db_engine(f"sqlite:///{db_path}")
    with eng.begin() as conn:
        conn.execute(
            text(
                "CREATE TABLE pending_chat_flags ("
                "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                "from_user_id VARCHAR(12) NOT NULL, "
                "to_user_id VARCHAR(12) NOT NULL, "
                "pending_count INTEGER NOT NULL DEFAULT 1, "
                "updated_at DATETIME NOT NULL)"
            )
        )
    server_models.init_db(eng)
    fcols = {c["name"] for c in inspect(eng).get_columns("pending_chat_flags")}
    assert "latest_seq" in fcols and "acked_seq" in fcols
