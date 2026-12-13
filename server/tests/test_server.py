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
