import json
import logging
from pathlib import Path

from .config import settings

logger = logging.getLogger("playwithmy.push")


async def send_invite_push(
    fcm_token: str | None,
    from_name: str,
    invite_id: str,
    ttl_seconds: int,
) -> bool:
    """
    Optional FCM HTTP v1 push notification trigger.
    If FCM_SERVICE_ACCOUNT_JSON is not configured yet, logs and returns False
    (connected clients still receive invites immediately over WebSocket).
    """
    if not fcm_token:
        return False

    sa_path = settings.fcm_service_account_json
    if not sa_path or not Path(sa_path).is_file():
        logger.info("FCM not configured; skipping push for invite=%s", invite_id)
        return False

    try:
        # Lazy import so google-auth is optional until FCM is enabled
        import httpx
        from google.auth.transport.requests import Request
        from google.oauth2 import service_account

        sa_info = json.loads(Path(sa_path).read_text(encoding="utf-8"))
        project_id = sa_info["project_id"]
        credentials = service_account.Credentials.from_service_account_info(
            sa_info,
            scopes=["https://www.googleapis.com/auth/firebase.messaging"],
        )
        credentials.refresh(Request())

        url = f"https://fcm.googleapis.com/v1/projects/{project_id}/messages:send"
        payload = {
            "message": {
                "token": fcm_token,
                "android": {
                    "priority": "HIGH",
                    "ttl": f"{ttl_seconds}s",
                },
                "data": {
                    "type": "GAME_INVITE",
                    "invite_id": invite_id,
                    "from_name": from_name,
                    "ttl_seconds": str(ttl_seconds),
                },
            }
        }
        async with httpx.AsyncClient(timeout=5.0) as client:
            resp = await client.post(
                url,
                headers={"Authorization": f"Bearer {credentials.token}"},
                json=payload,
            )
            if resp.status_code == 200:
                return True
            logger.warning("FCM push failed (%s): %s", resp.status_code, resp.text)
            return False
    except Exception as exc:
        logger.warning("FCM push error for invite=%s: %s", invite_id, exc)
        return False
