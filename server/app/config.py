import os


class Settings:
    def __init__(self) -> None:
        self.database_url: str = os.getenv("DATABASE_URL", "sqlite:///./playwithmy_dev.db")
        self.admin_username: str = os.getenv("ADMIN_USERNAME", "admin")
        self.admin_password: str = os.getenv("ADMIN_PASSWORD", "changeme")
        self.invite_ttl_seconds: int = int(os.getenv("INVITE_TTL_SECONDS", "120"))
        self.fcm_service_account_json: str | None = os.getenv("FCM_SERVICE_ACCOUNT_JSON")


settings = Settings()
