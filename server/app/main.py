import base64
import binascii
import html
import secrets
import uuid
from contextlib import asynccontextmanager
from datetime import timedelta

from fastapi import Depends, FastAPI, Form, Header, HTTPException, Query, WebSocket, WebSocketDisconnect, status
from fastapi.responses import HTMLResponse, RedirectResponse
from fastapi.security import HTTPBasic, HTTPBasicCredentials
from pydantic import BaseModel, Field
from sqlalchemy import and_, or_
from sqlalchemy.orm import Session

from .config import settings
from .models import Friendship, Invite, PendingChatFlag, SessionLocal, User, init_db, utc_now
from .push import send_invite_push
from .realtime import realtime

# Unambiguous alphabet for human-readable 6-character user IDs (no 0/O/1/I/L)
ID_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
admin_security = HTTPBasic()


@asynccontextmanager
async def lifespan(_app: FastAPI):
    init_db()
    yield


app = FastAPI(
    title="PlayWithMy Family Server",
    version="1.0.0",
    lifespan=lifespan,
)


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def generate_user_id(db: Session) -> str:
    for _ in range(30):
        candidate = "".join(secrets.choice(ID_ALPHABET) for _ in range(6))
        if db.get(User, candidate) is None:
            return candidate
    raise RuntimeError("Could not generate unique user ID")


def get_current_user(
    authorization: str | None = Header(default=None),
    db: Session = Depends(get_db),
) -> User:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Missing bearer token")
    token = authorization.removeprefix("Bearer ").strip()
    user = db.query(User).filter(User.auth_token == token).first()
    if user is None:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid token")
    if user.status == "BLOCKED":
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Account blocked")
    return user


def require_approved_user(user: User = Depends(get_current_user)) -> User:
    if user.status != "APPROVED":
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Account is waiting for admin approval",
        )
    return user


def require_admin(credentials: HTTPBasicCredentials = Depends(admin_security)) -> str:
    user_ok = secrets.compare_digest(credentials.username, settings.admin_username)
    pass_ok = secrets.compare_digest(credentials.password, settings.admin_password)
    if not (user_ok and pass_ok):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid admin credentials",
            headers={"WWW-Authenticate": "Basic"},
        )
    return credentials.username


# --- Pydantic Schemas ---


class RegisterRequest(BaseModel):
    display_name: str = Field(..., min_length=2, max_length=40)


class RegisterResponse(BaseModel):
    user_id: str
    display_name: str
    auth_token: str
    status: str


class MeResponse(BaseModel):
    user_id: str
    display_name: str
    status: str
    avatar_version: int = 0


class AvatarUpdateRequest(BaseModel):
    avatar_b64: str = Field(..., max_length=160_000)


class AvatarResponse(BaseModel):
    user_id: str
    avatar_version: int
    avatar_b64: str | None = None


class FcmTokenRequest(BaseModel):
    fcm_token: str = Field(..., min_length=8, max_length=255)


class AddFriendRequest(BaseModel):
    friend_id: str = Field(..., min_length=4, max_length=12)


class FriendItem(BaseModel):
    user_id: str
    display_name: str
    online: bool
    avatar_version: int = 0
    pending_messages: int = 0
    pending_seq: int = 0


class ChatNotifyRequest(BaseModel):
    to_user_id: str = Field(..., min_length=4, max_length=12)
    count: int = Field(default=1, ge=1, le=500)
    latest_seq: int | None = Field(default=None, ge=0)


class ChatAckRequest(BaseModel):
    from_user_id: str = Field(..., min_length=4, max_length=12)
    through_seq: int | None = Field(default=None, ge=0)


class ChatPendingItem(BaseModel):
    from_user_id: str
    from_display_name: str
    pending_count: int
    online: bool
    latest_seq: int = 0


class ChatSyncRequest(BaseModel):
    peer_user_id: str = Field(..., min_length=4, max_length=12)


class ChatSyncResponse(BaseModel):
    room_id: str
    peer_online: bool


class CreateInviteRequest(BaseModel):
    to_user_id: str = Field(..., min_length=4, max_length=12)


class InviteResponse(BaseModel):
    invite_id: str
    from_user_id: str
    from_display_name: str
    to_user_id: str
    status: str
    remaining_seconds: int


# --- Health ---


@app.get("/health")
def health():
    return {"status": "ok", "service": "PlayWithMyServer"}


# --- User Registration & Profile ---


@app.post("/api/register", response_model=RegisterResponse, status_code=status.HTTP_201_CREATED)
def register(req: RegisterRequest, db: Session = Depends(get_db)):
    clean_name = req.display_name.strip()
    if len(clean_name) < 2:
        raise HTTPException(status_code=400, detail="Display name too short")

    user = User(
        id=generate_user_id(db),
        display_name=clean_name,
        auth_token=secrets.token_hex(32),
        status="PENDING",
        created_at=utc_now(),
    )
    db.add(user)
    db.commit()
    db.refresh(user)
    return RegisterResponse(
        user_id=user.id,
        display_name=user.display_name,
        auth_token=user.auth_token,
        status=user.status,
    )


@app.get("/api/me", response_model=MeResponse)
def get_me(user: User = Depends(get_current_user)):
    return MeResponse(
        user_id=user.id,
        display_name=user.display_name,
        status=user.status,
        avatar_version=user.avatar_version or 0,
    )


@app.put("/api/me/avatar")
def update_avatar(
    req: AvatarUpdateRequest,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    cleaned = req.avatar_b64.strip()
    if cleaned:
        try:
            base64.b64decode(cleaned, validate=True)
        except (binascii.Error, ValueError):
            raise HTTPException(status_code=400, detail="Invalid base64 avatar")
    user.avatar_b64 = cleaned if cleaned else None
    user.avatar_version = (user.avatar_version or 0) + 1
    db.commit()
    return {"avatar_version": user.avatar_version}


@app.get("/api/users/{target_id}/avatar", response_model=AvatarResponse)
def get_user_avatar(
    target_id: str,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    tid = target_id.strip().upper()
    if tid != user.id:
        is_friend = (
            db.query(Friendship)
            .filter(Friendship.user_id == user.id, Friendship.friend_id == tid)
            .first()
        )
        if is_friend is None:
            raise HTTPException(status_code=403, detail="Not a friend")
    target = db.get(User, tid)
    if target is None:
        raise HTTPException(status_code=404, detail="User not found")
    return AvatarResponse(
        user_id=target.id,
        avatar_version=target.avatar_version or 0,
        avatar_b64=target.avatar_b64,
    )


@app.put("/api/me/fcm")
def update_fcm_token(
    req: FcmTokenRequest,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    user.fcm_token = req.fcm_token.strip()
    db.commit()
    return {"status": "updated"}


# --- Friends (strictly by exact ID, NO public search) ---


def _is_flag_active(flag: PendingChatFlag) -> bool:
    if (flag.pending_count or 0) <= 0:
        return False
    latest = flag.latest_seq or 0
    acked = flag.acked_seq or 0
    if latest > 0 and latest <= acked:
        return False
    return True


@app.get("/api/friends", response_model=list[FriendItem])
def list_friends(
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    rows = (
        db.query(User)
        .join(Friendship, Friendship.friend_id == User.id)
        .filter(Friendship.user_id == user.id, User.status == "APPROVED")
        .order_by(User.display_name.asc())
        .all()
    )
    pending_map: dict[str, tuple[int, int]] = {
        row.from_user_id: (row.pending_count, row.latest_seq or 0)
        for row in db.query(PendingChatFlag).filter(PendingChatFlag.to_user_id == user.id).all()
        if _is_flag_active(row)
    }
    return [
        FriendItem(
            user_id=friend.id,
            display_name=friend.display_name,
            online=realtime.is_online(friend.id),
            avatar_version=friend.avatar_version or 0,
            pending_messages=pending_map.get(friend.id, (0, 0))[0],
            pending_seq=pending_map.get(friend.id, (0, 0))[1],
        )
        for friend in rows
    ]


@app.post("/api/friends", response_model=FriendItem, status_code=status.HTTP_201_CREATED)
def add_friend_by_id(
    req: AddFriendRequest,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    target_id = req.friend_id.strip().upper()
    if target_id == user.id:
        raise HTTPException(status_code=400, detail="Cannot add yourself")

    target = db.query(User).filter(User.id == target_id, User.status == "APPROVED").first()
    if target is None:
        # Generic 404 prevents probing unapproved or non-existent IDs
        raise HTTPException(status_code=404, detail="User ID not found")

    existing = (
        db.query(Friendship)
        .filter(Friendship.user_id == user.id, Friendship.friend_id == target.id)
        .first()
    )
    if existing is None:
        now = utc_now()
        db.add(Friendship(user_id=user.id, friend_id=target.id, created_at=now))
        reverse_exists = (
            db.query(Friendship)
            .filter(Friendship.user_id == target.id, Friendship.friend_id == user.id)
            .first()
        )
        if reverse_exists is None:
            db.add(Friendship(user_id=target.id, friend_id=user.id, created_at=now))
        db.commit()

    return FriendItem(
        user_id=target.id,
        display_name=target.display_name,
        online=realtime.is_online(target.id),
        avatar_version=target.avatar_version or 0,
        pending_messages=0,
    )


@app.delete("/api/friends/{friend_id}")
def remove_friend(
    friend_id: str,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    target_id = friend_id.strip().upper()
    db.query(Friendship).filter(
        or_(
            and_(Friendship.user_id == user.id, Friendship.friend_id == target_id),
            and_(Friendship.user_id == target_id, Friendship.friend_id == user.id),
        )
    ).delete(synchronize_session=False)
    db.query(PendingChatFlag).filter(
        or_(
            and_(PendingChatFlag.from_user_id == user.id, PendingChatFlag.to_user_id == target_id),
            and_(PendingChatFlag.from_user_id == target_id, PendingChatFlag.to_user_id == user.id),
        )
    ).delete(synchronize_session=False)
    db.query(Invite).filter(
        Invite.status == "PENDING",
        or_(
            and_(Invite.from_user_id == user.id, Invite.to_user_id == target_id),
            and_(Invite.from_user_id == target_id, Invite.to_user_id == user.id),
        ),
    ).update({"status": "EXPIRED"}, synchronize_session=False)
    db.commit()
    return {"status": "removed"}


# --- Invites (valid for 2 minutes = 120s) ---


def _expire_stale_invites(db: Session) -> None:
    now = utc_now()
    db.query(Invite).filter(Invite.status == "PENDING", Invite.expires_at < now).update(
        {"status": "EXPIRED"}, synchronize_session=False
    )
    db.commit()


def _to_invite_response(invite: Invite, from_name: str) -> InviteResponse:
    remaining = max(0, int((invite.expires_at - utc_now()).total_seconds()))
    return InviteResponse(
        invite_id=invite.id,
        from_user_id=invite.from_user_id,
        from_display_name=from_name,
        to_user_id=invite.to_user_id,
        status=invite.status,
        remaining_seconds=remaining,
    )


@app.post("/api/invites", response_model=InviteResponse, status_code=status.HTTP_201_CREATED)
async def send_invite(
    req: CreateInviteRequest,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    _expire_stale_invites(db)
    target_id = req.to_user_id.strip().upper()

    is_friend = (
        db.query(Friendship)
        .filter(Friendship.user_id == user.id, Friendship.friend_id == target_id)
        .first()
    )
    if is_friend is None:
        raise HTTPException(status_code=403, detail="You can only invite users from your friends list")

    target = db.query(User).filter(User.id == target_id, User.status == "APPROVED").first()
    if target is None:
        raise HTTPException(status_code=404, detail="Recipient unavailable")

    now = utc_now()
    invite = Invite(
        id=str(uuid.uuid4()),
        from_user_id=user.id,
        to_user_id=target.id,
        status="PENDING",
        created_at=now,
        expires_at=now + timedelta(seconds=settings.invite_ttl_seconds),
    )
    db.add(invite)
    db.commit()
    db.refresh(invite)

    response = _to_invite_response(invite, user.display_name)
    await realtime.notify_user(
        target.id,
        {"type": "invite_received", "invite": response.model_dump()},
    )
    await send_invite_push(
        fcm_token=target.fcm_token,
        from_name=user.display_name,
        invite_id=invite.id,
        ttl_seconds=settings.invite_ttl_seconds,
    )
    return response


@app.get("/api/invites/incoming", response_model=list[InviteResponse])
def list_incoming_invites(
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    _expire_stale_invites(db)
    now = utc_now()
    rows = (
        db.query(Invite, User.display_name)
        .join(User, User.id == Invite.from_user_id)
        .filter(
            Invite.to_user_id == user.id,
            Invite.status == "PENDING",
            Invite.expires_at >= now,
        )
        .order_by(Invite.created_at.desc())
        .all()
    )
    return [_to_invite_response(inv, name) for inv, name in rows]


@app.get("/api/invites/{invite_id}", response_model=InviteResponse)
def get_invite_status(
    invite_id: str,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    _expire_stale_invites(db)
    invite = db.get(Invite, invite_id)
    if invite is None or user.id not in (invite.from_user_id, invite.to_user_id):
        raise HTTPException(status_code=404, detail="Invite not found")
    if invite.status == "PENDING" and utc_now() > invite.expires_at:
        invite.status = "EXPIRED"
        db.commit()
        db.refresh(invite)
    sender = db.get(User, invite.from_user_id)
    return _to_invite_response(invite, sender.display_name if sender else "")


@app.post("/api/invites/{invite_id}/accept", response_model=InviteResponse)
async def accept_invite(
    invite_id: str,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    _expire_stale_invites(db)
    invite = db.get(Invite, invite_id)
    if invite is None or invite.to_user_id != user.id:
        raise HTTPException(status_code=404, detail="Invite not found")
    if invite.status == "EXPIRED" or utc_now() > invite.expires_at:
        invite.status = "EXPIRED"
        db.commit()
        raise HTTPException(status_code=410, detail="Invite expired")
    if invite.status != "PENDING":
        raise HTTPException(status_code=409, detail=f"Invite is already {invite.status}")

    invite.status = "ACCEPTED"
    db.commit()
    db.refresh(invite)

    sender = db.get(User, invite.from_user_id)
    sender_name = sender.display_name if sender else ""
    response = _to_invite_response(invite, sender_name)

    await realtime.notify_user(
        invite.from_user_id,
        {
            "type": "invite_accepted",
            "invite_id": invite.id,
            "by_user_id": user.id,
            "by_display_name": user.display_name,
        },
    )
    return response


@app.post("/api/invites/{invite_id}/decline", response_model=InviteResponse)
async def decline_invite(
    invite_id: str,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    _expire_stale_invites(db)
    invite = db.get(Invite, invite_id)
    if invite is None or invite.to_user_id != user.id:
        raise HTTPException(status_code=404, detail="Invite not found")
    if invite.status == "EXPIRED" or utc_now() > invite.expires_at:
        invite.status = "EXPIRED"
        db.commit()
        raise HTTPException(status_code=410, detail="Invite expired")
    if invite.status != "PENDING":
        raise HTTPException(status_code=409, detail=f"Invite is already {invite.status}")

    invite.status = "DECLINED"
    db.commit()
    db.refresh(invite)

    sender = db.get(User, invite.from_user_id)
    response = _to_invite_response(invite, sender.display_name if sender else "")

    await realtime.notify_user(
        invite.from_user_id,
        {"type": "invite_declined", "invite_id": invite.id, "by_user_id": user.id},
    )
    return response


# --- P2P Chat Flags & Sync Signaling (ZERO message content stored on server) ---


def _chat_room_id(user_a: str, user_b: str) -> str:
    a, b = sorted([user_a.upper(), user_b.upper()])
    return f"chat:{a}:{b}"


@app.post("/api/chat/notify")
async def notify_pending_chat(
    req: ChatNotifyRequest,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    target_id = req.to_user_id.strip().upper()
    if target_id == user.id:
        raise HTTPException(status_code=400, detail="Cannot notify yourself")

    is_friend = (
        db.query(Friendship)
        .filter(Friendship.user_id == user.id, Friendship.friend_id == target_id)
        .first()
    )
    if is_friend is None:
        raise HTTPException(status_code=403, detail="You can only message users from your friends list")

    target = db.query(User).filter(User.id == target_id, User.status == "APPROVED").first()
    if target is None:
        raise HTTPException(status_code=404, detail="Recipient unavailable")

    flag = (
        db.query(PendingChatFlag)
        .filter(PendingChatFlag.from_user_id == user.id, PendingChatFlag.to_user_id == target_id)
        .first()
    )
    now = utc_now()
    should_notify = True

    if req.latest_seq is not None and req.latest_seq > 0:
        seq = req.latest_seq
        if flag is None:
            flag = PendingChatFlag(
                from_user_id=user.id,
                to_user_id=target_id,
                pending_count=req.count,
                latest_seq=seq,
                acked_seq=0,
                updated_at=now,
            )
            db.add(flag)
            db.commit()
        else:
            acked_seq = flag.acked_seq or 0
            current_latest = flag.latest_seq or 0
            if seq <= acked_seq:
                # Delayed notification for an already-acknowledged batch — ignore!
                return {
                    "status": "already_acked",
                    "pending_count": flag.pending_count if _is_flag_active(flag) else 0,
                    "latest_seq": current_latest,
                    "acked_seq": acked_seq,
                }
            if seq < current_latest:
                # Out-of-order stale retry from an older message — keep newer state intact
                return {
                    "status": "stale",
                    "pending_count": flag.pending_count if _is_flag_active(flag) else 0,
                    "latest_seq": current_latest,
                    "acked_seq": acked_seq,
                }
            if seq == current_latest:
                # Idempotent retry of the same batch — normalize count without re-spamming WS
                flag.pending_count = req.count
                db.commit()
                should_notify = False
            else:
                flag.pending_count = req.count
                flag.latest_seq = seq
                flag.updated_at = now
                db.commit()
    else:
        # Legacy clients without latest_seq retain additive counter semantics
        if flag is None:
            flag = PendingChatFlag(
                from_user_id=user.id,
                to_user_id=target_id,
                pending_count=req.count,
                latest_seq=0,
                acked_seq=0,
                updated_at=now,
            )
            db.add(flag)
        else:
            flag.pending_count = max((flag.pending_count or 0) + 1, req.count)
            flag.updated_at = now
        db.commit()

    if should_notify:
        await realtime.notify_user(
            target_id,
            {
                "type": "chat_pending",
                "from_user_id": user.id,
                "from_display_name": user.display_name,
                "pending_count": flag.pending_count,
                "latest_seq": flag.latest_seq or 0,
            },
        )
    return {
        "status": "flagged",
        "pending_count": flag.pending_count,
        "latest_seq": flag.latest_seq or 0,
        "acked_seq": flag.acked_seq or 0,
    }


@app.get("/api/chat/pending", response_model=list[ChatPendingItem])
def list_pending_chats(
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    rows = (
        db.query(PendingChatFlag, User.display_name)
        .join(User, User.id == PendingChatFlag.from_user_id)
        .filter(
            PendingChatFlag.to_user_id == user.id,
            PendingChatFlag.pending_count > 0,
            User.status == "APPROVED",
        )
        .order_by(PendingChatFlag.updated_at.desc())
        .all()
    )
    return [
        ChatPendingItem(
            from_user_id=flag.from_user_id,
            from_display_name=name,
            pending_count=flag.pending_count,
            online=realtime.is_online(flag.from_user_id),
            latest_seq=flag.latest_seq or 0,
        )
        for flag, name in rows
        if _is_flag_active(flag)
    ]


@app.post("/api/chat/ack")
async def ack_pending_chat(
    req: ChatAckRequest,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    from_id = req.from_user_id.strip().upper()
    flag = (
        db.query(PendingChatFlag)
        .filter(PendingChatFlag.from_user_id == from_id, PendingChatFlag.to_user_id == user.id)
        .first()
    )
    now = utc_now()
    remaining_pending = 0
    acked_seq = 0
    status_text = "cleared"

    if req.through_seq is not None and req.through_seq > 0:
        if flag is None:
            flag = PendingChatFlag(
                from_user_id=from_id,
                to_user_id=user.id,
                pending_count=0,
                latest_seq=0,
                acked_seq=req.through_seq,
                updated_at=now,
            )
            db.add(flag)
            acked_seq = req.through_seq
        else:
            acked_seq = max(flag.acked_seq or 0, req.through_seq)
            flag.acked_seq = acked_seq
            if (flag.latest_seq or 0) <= acked_seq:
                flag.pending_count = 0
            else:
                remaining_pending = flag.pending_count or 0
                status_text = "partial"
            flag.updated_at = now
        db.commit()
    elif flag is not None:
        acked_seq = max(flag.acked_seq or 0, flag.latest_seq or 0)
        flag.acked_seq = acked_seq
        flag.pending_count = 0
        flag.updated_at = now
        db.commit()

    if status_text == "cleared":
        await realtime.notify_user(
            user.id,
            {
                "type": "chat_acked",
                "from_user_id": from_id,
                "pending_count": 0,
                "acked_seq": acked_seq,
            },
        )
    return {"status": status_text, "pending_count": remaining_pending, "acked_seq": acked_seq}


@app.post("/api/chat/sync-request", response_model=ChatSyncResponse)
async def request_chat_sync(
    req: ChatSyncRequest,
    user: User = Depends(require_approved_user),
    db: Session = Depends(get_db),
):
    peer_id = req.peer_user_id.strip().upper()
    is_friend = (
        db.query(Friendship)
        .filter(Friendship.user_id == user.id, Friendship.friend_id == peer_id)
        .first()
    )
    if is_friend is None:
        raise HTTPException(status_code=403, detail="Not a friend")

    target = db.query(User).filter(User.id == peer_id, User.status == "APPROVED").first()
    if target is None:
        raise HTTPException(status_code=404, detail="Recipient unavailable")

    room_id = _chat_room_id(user.id, peer_id)
    await realtime.notify_user(
        peer_id,
        {
            "type": "chat_sync_request",
            "room_id": room_id,
            "from_user_id": user.id,
            "from_display_name": user.display_name,
        },
    )
    return ChatSyncResponse(room_id=room_id, peer_online=realtime.is_online(peer_id))


# --- WebSockets: User Presence & WebRTC P2P Signaling ---


def _ws_token(ws: WebSocket, query_token: str | None) -> str | None:
    """Token from the Authorization header (preferred); query param kept as fallback
    for older clients that still put it in the URL."""
    auth = ws.headers.get("authorization", "")
    if auth.startswith("Bearer "):
        return auth.removeprefix("Bearer ").strip()
    return query_token


@app.websocket("/ws/user")
async def user_websocket(ws: WebSocket, token: str | None = Query(default=None)):
    db = SessionLocal()
    try:
        user = db.query(User).filter(User.auth_token == _ws_token(ws, token), User.status == "APPROVED").first()
        if user is None:
            await ws.close(code=4401)
            return
        user_id = user.id
    finally:
        db.close()

    await realtime.connect_user(user_id, ws)
    try:
        while True:
            msg = await ws.receive_text()
            if msg == "ping":
                await ws.send_text("pong")
    except WebSocketDisconnect:
        pass
    except Exception:
        try:
            await ws.close(code=1011)
        except Exception:
            pass
    finally:
        realtime.disconnect_user(user_id, ws)


@app.websocket("/ws/signal/{invite_id}")
async def webrtc_signaling(ws: WebSocket, invite_id: str, token: str | None = Query(default=None)):
    """Relays WebRTC SDP offer/answer and ICE candidates ONLY between the 2 matched users."""
    db = SessionLocal()
    try:
        user = db.query(User).filter(User.auth_token == _ws_token(ws, token), User.status == "APPROVED").first()
        invite = db.get(Invite, invite_id)
        if (
            user is None
            or invite is None
            or invite.status != "ACCEPTED"
            or user.id not in (invite.from_user_id, invite.to_user_id)
        ):
            await ws.close(code=4403)
            return
        user_id = user.id
    finally:
        db.close()

    await realtime.join_signal_room(invite_id, user_id, ws)
    try:
        while True:
            data = await ws.receive_json()
            if isinstance(data, dict):
                await realtime.relay_signal(invite_id, user_id, data)
    except WebSocketDisconnect:
        pass
    except Exception:
        try:
            await ws.close(code=1003)
        except Exception:
            pass
    finally:
        realtime.leave_signal_room(invite_id, user_id, ws)


@app.websocket("/ws/chat-signal/{room_id}")
async def webrtc_chat_signaling(ws: WebSocket, room_id: str, token: str | None = Query(default=None)):
    """Relays WebRTC SDP/ICE for silent P2P chat & media sync between two approved friends."""
    parts = room_id.split(":")
    if len(parts) != 3 or parts[0] != "chat":
        await ws.close(code=4403)
        return
    peer_a, peer_b = parts[1].upper(), parts[2].upper()
    canonical_room = _chat_room_id(peer_a, peer_b)
    if room_id != canonical_room:
        await ws.close(code=4403)
        return

    db = SessionLocal()
    try:
        user = db.query(User).filter(User.auth_token == _ws_token(ws, token), User.status == "APPROVED").first()
        if user is None or user.id not in (peer_a, peer_b):
            await ws.close(code=4403)
            return
        other_id = peer_b if user.id == peer_a else peer_a
        is_friend = (
            db.query(Friendship)
            .filter(Friendship.user_id == user.id, Friendship.friend_id == other_id)
            .first()
        )
        if is_friend is None:
            await ws.close(code=4403)
            return
        user_id = user.id
    finally:
        db.close()

    await realtime.join_signal_room(canonical_room, user_id, ws)
    try:
        while True:
            data = await ws.receive_json()
            if isinstance(data, dict):
                await realtime.relay_signal(canonical_room, user_id, data)
    except WebSocketDisconnect:
        pass
    except Exception:
        try:
            await ws.close(code=1003)
        except Exception:
            pass
    finally:
        realtime.leave_signal_room(canonical_room, user_id, ws)


# --- Admin Panel (HTTP Basic Auth) ---

# Single-use-ish CSRF tokens issued with the admin panel (protects the POST forms
# against cross-site request forgery, which plain Basic Auth does not cover).
_admin_csrf_tokens: set[str] = set()


def _issue_admin_csrf() -> str:
    token = secrets.token_urlsafe(32)
    _admin_csrf_tokens.add(token)
    # Bound memory: keep only the most recent tokens.
    if len(_admin_csrf_tokens) > 500:
        _admin_csrf_tokens.clear()
        _admin_csrf_tokens.add(token)
    return token


def _valid_admin_csrf(token: str) -> bool:
    return token in _admin_csrf_tokens


@app.get("/admin", response_class=HTMLResponse)
def admin_panel(
    _admin: str = Depends(require_admin),
    db: Session = Depends(get_db),
):
    users = db.query(User).order_by(User.created_at.desc()).all()
    csrf_field = f'<input type="hidden" name="csrf" value="{_issue_admin_csrf()}">'
    rows_html = []
    for u in users:
        safe_name = html.escape(u.display_name)
        safe_id = html.escape(u.id)
        badge_color = {
            "PENDING": "#d97706",
            "APPROVED": "#16a34a",
            "BLOCKED": "#dc2626",
        }.get(u.status, "#475569")
        actions = ""
        if u.status != "APPROVED":
            actions += (
                f'<form method="post" action="/admin/users/{safe_id}/approve" style="display:inline">'
                f"{csrf_field}"
                f'<button style="background:#16a34a;color:#fff;border:none;padding:6px 12px;border-radius:6px;cursor:pointer">Zatwierdź</button>'
                f"</form> "
            )
        if u.status != "BLOCKED":
            actions += (
                f'<form method="post" action="/admin/users/{safe_id}/block" style="display:inline">'
                f"{csrf_field}"
                f'<button style="background:#f59e0b;color:#fff;border:none;padding:6px 12px;border-radius:6px;cursor:pointer">Zablokuj</button>'
                f"</form> "
            )
        actions += (
            f'<form method="post" action="/admin/users/{safe_id}/delete" style="display:inline" '
            f'onsubmit="return confirm(\'Usunąć trwale konto {safe_id} ({safe_name})?\')">'
            f"{csrf_field}"
            f'<button style="background:#dc2626;color:#fff;border:none;padding:6px 12px;border-radius:6px;cursor:pointer">Usuń</button>'
            f"</form>"
        )
        rows_html.append(
            f"<tr>"
            f"<td><code><strong>{safe_id}</strong></code></td>"
            f"<td>{safe_name}</td>"
            f'<td><span style="color:{badge_color};font-weight:bold">{u.status}</span></td>'
            f"<td>{u.created_at.strftime('%Y-%m-%d %H:%M')} UTC</td>"
            f"<td>{actions}</td>"
            f"</tr>"
        )

    body = f"""<!DOCTYPE html>
<html lang="pl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>PlayWithMy — Panel Admina</title>
  <style>
    body {{ font-family: system-ui, sans-serif; max-width: 900px; margin: 24px auto; padding: 0 16px; background: #f8fafc; color: #0f172a; }}
    table {{ width: 100%; border-collapse: collapse; background: #fff; border-radius: 12px; overflow: hidden; box-shadow: 0 1px 3px rgba(0,0,0,0.08); }}
    th, td {{ padding: 12px; border-bottom: 1px solid #e2e8f0; text-align: left; }}
    th {{ background: #f1f5f9; }}
  </style>
</head>
  <body>
  <h1>PlayWithMy — Panel Admina</h1>
  <p>Zatwierdzaj wyłącznie zaufanych członków rodziny i znajomych.</p>
  {csrf_field}
  <table>
    <thead>
      <tr><th>ID</th><th>Nazwa</th><th>Status</th><th>Data rejestracji</th><th>Akcje</th></tr>
    </thead>
    <tbody>
      {"".join(rows_html) if rows_html else '<tr><td colspan="5">Brak zarejestrowanych użytkowników.</td></tr>'}
    </tbody>
  </table>
</body>
</html>"""
    return HTMLResponse(content=body)


@app.post("/admin/users/{user_id}/approve")
def admin_approve_user(
    user_id: str,
    csrf: str = Form(...),
    _admin: str = Depends(require_admin),
    db: Session = Depends(get_db),
):
    if not _valid_admin_csrf(csrf):
        raise HTTPException(status_code=403, detail="Invalid CSRF token")
    user = db.get(User, user_id.strip().upper())
    if user is None:
        raise HTTPException(status_code=404, detail="User not found")
    user.status = "APPROVED"
    db.commit()
    return RedirectResponse(url="/admin", status_code=status.HTTP_303_SEE_OTHER)


@app.post("/admin/users/{user_id}/block")
async def admin_block_user(
    user_id: str,
    csrf: str = Form(...),
    _admin: str = Depends(require_admin),
    db: Session = Depends(get_db),
):
    if not _valid_admin_csrf(csrf):
        raise HTTPException(status_code=403, detail="Invalid CSRF token")
    uid = user_id.strip().upper()
    user = db.get(User, uid)
    if user is None:
        raise HTTPException(status_code=404, detail="User not found")
    user.status = "BLOCKED"
    db.commit()
    await realtime.disconnect_all_user_sockets(uid, code=4403)
    await realtime.disconnect_user_signal_rooms(uid, code=4403)
    return RedirectResponse(url="/admin", status_code=status.HTTP_303_SEE_OTHER)


@app.post("/admin/users/{user_id}/delete")
async def admin_delete_user(
    user_id: str,
    csrf: str = Form(...),
    _admin: str = Depends(require_admin),
    db: Session = Depends(get_db),
):
    if not _valid_admin_csrf(csrf):
        raise HTTPException(status_code=403, detail="Invalid CSRF token")
    uid = user_id.strip().upper()
    user = db.get(User, uid)
    if user is None:
        raise HTTPException(status_code=404, detail="User not found")

    await realtime.disconnect_all_user_sockets(uid, code=4401)
    await realtime.disconnect_user_signal_rooms(uid, code=4401)
    db.query(Friendship).filter(
        (Friendship.user_id == uid) | (Friendship.friend_id == uid)
    ).delete(synchronize_session=False)
    db.query(Invite).filter(
        (Invite.from_user_id == uid) | (Invite.to_user_id == uid)
    ).delete(synchronize_session=False)
    db.query(PendingChatFlag).filter(
        (PendingChatFlag.from_user_id == uid) | (PendingChatFlag.to_user_id == uid)
    ).delete(synchronize_session=False)
    db.delete(user)
    db.commit()
    return RedirectResponse(url="/admin", status_code=status.HTTP_303_SEE_OTHER)
