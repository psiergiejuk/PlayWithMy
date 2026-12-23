from datetime import datetime, timezone
from sqlalchemy import BigInteger, Column, DateTime, ForeignKey, Integer, String, Text, UniqueConstraint, create_engine, inspect, text
from sqlalchemy.orm import DeclarativeBase, sessionmaker

from .config import settings


def utc_now() -> datetime:
    return datetime.now(timezone.utc).replace(tzinfo=None)


class Base(DeclarativeBase):
    pass


class User(Base):
    __tablename__ = "users"

    id = Column(String(12), primary_key=True)
    display_name = Column(String(64), nullable=False)
    auth_token = Column(String(64), nullable=False, unique=True, index=True)
    fcm_token = Column(String(255), nullable=True)
    avatar_b64 = Column(Text, nullable=True)
    avatar_version = Column(Integer, nullable=False, default=0)
    status = Column(String(16), nullable=False, default="PENDING", index=True)
    created_at = Column(DateTime, nullable=False, default=utc_now)


class Friendship(Base):
    __tablename__ = "friendships"
    __table_args__ = (UniqueConstraint("user_id", "friend_id", name="uq_user_friend"),)

    id = Column(Integer, primary_key=True, autoincrement=True)
    user_id = Column(String(12), ForeignKey("users.id", ondelete="CASCADE"), nullable=False)
    friend_id = Column(String(12), ForeignKey("users.id", ondelete="CASCADE"), nullable=False)
    created_at = Column(DateTime, nullable=False, default=utc_now)


class Invite(Base):
    __tablename__ = "invites"

    id = Column(String(36), primary_key=True)
    from_user_id = Column(String(12), ForeignKey("users.id", ondelete="CASCADE"), nullable=False)
    to_user_id = Column(String(12), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    status = Column(String(16), nullable=False, default="PENDING", index=True)
    created_at = Column(DateTime, nullable=False, default=utc_now)
    expires_at = Column(DateTime, nullable=False, index=True)


class PendingChatFlag(Base):
    """Stores ONLY a flag/counter and numeric watermarks for pending P2P messages (zero content)."""

    __tablename__ = "pending_chat_flags"
    __table_args__ = (UniqueConstraint("from_user_id", "to_user_id", name="uq_pending_chat_pair"),)

    id = Column(Integer, primary_key=True, autoincrement=True)
    from_user_id = Column(String(12), ForeignKey("users.id", ondelete="CASCADE"), nullable=False)
    to_user_id = Column(String(12), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    pending_count = Column(Integer, nullable=False, default=1)
    latest_seq = Column(BigInteger, nullable=False, default=0)
    acked_seq = Column(BigInteger, nullable=False, default=0)
    updated_at = Column(DateTime, nullable=False, default=utc_now)


def create_db_engine(database_url: str):
    connect_args = {"check_same_thread": False} if database_url.startswith("sqlite") else {}
    return create_engine(
        database_url,
        pool_pre_ping=True,
        connect_args=connect_args,
    )


engine = create_db_engine(settings.database_url)
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)


def init_db(target_engine=None) -> None:
    eng = target_engine or engine
    Base.metadata.create_all(bind=eng)
    # Lightweight migrations for existing databases missing newer columns
    inspector = inspect(eng)
    tables = set(inspector.get_table_names())
    if "users" in tables:
        cols = {c["name"] for c in inspector.get_columns("users")}
        with eng.begin() as conn:
            if "avatar_b64" not in cols:
                conn.execute(text("ALTER TABLE users ADD COLUMN avatar_b64 TEXT NULL"))
            if "avatar_version" not in cols:
                conn.execute(text("ALTER TABLE users ADD COLUMN avatar_version INTEGER NOT NULL DEFAULT 0"))
    if "pending_chat_flags" in tables:
        flag_cols = {c["name"] for c in inspector.get_columns("pending_chat_flags")}
        with eng.begin() as conn:
            if "latest_seq" not in flag_cols:
                conn.execute(text("ALTER TABLE pending_chat_flags ADD COLUMN latest_seq BIGINT NOT NULL DEFAULT 0"))
            if "acked_seq" not in flag_cols:
                conn.execute(text("ALTER TABLE pending_chat_flags ADD COLUMN acked_seq BIGINT NOT NULL DEFAULT 0"))
