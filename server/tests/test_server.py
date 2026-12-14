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
    approve = client.post(
        f"/admin/users/{antek['user_id']}/approve",
        auth=("admin", "secret"),
        follow_redirects=False,
    )
    assert approve.status_code == 303

    me = client.get("/api/me", headers=auth_header(antek["auth_token"]))
    assert me.status_code == 200
    assert me.json()["status"] == "APPROVED"


def test_friends_by_exact_id_and_2_minute_invite_flow(client: TestClient):
    antek = client.post("/api/register", json={"display_name": "Antek"}).json()
    babcia = client.post("/api/register", json={"display_name": "Babcia Zosia"}).json()

    # Approve both via admin
    client.post(f"/admin/users/{antek['user_id']}/approve", auth=("admin", "secret"))
    client.post(f"/admin/users/{babcia['user_id']}/approve", auth=("admin", "secret"))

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
    client.post(f"/admin/users/{u1['user_id']}/approve", auth=("admin", "secret"))
    client.post(f"/admin/users/{u2['user_id']}/approve", auth=("admin", "secret"))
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
    client.post(f"/admin/users/{u1['user_id']}/approve", auth=("admin", "secret"))
    client.post(f"/admin/users/{u2['user_id']}/approve", auth=("admin", "secret"))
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
    resp = client.post(f"/admin/users/{user['user_id']}/approve", auth=("admin", "secret"))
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
    client.post(f"/admin/users/{u2['user_id']}/block", auth=("admin", "secret"))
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
