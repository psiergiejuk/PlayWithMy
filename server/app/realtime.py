from collections import defaultdict
from fastapi import WebSocket


class RealtimeManager:
    """Tracks online user sockets and WebRTC signaling rooms (in-memory)."""

    def __init__(self) -> None:
        self.user_sockets: dict[str, set[WebSocket]] = defaultdict(set)
        self.signal_rooms: dict[str, dict[str, WebSocket]] = defaultdict(dict)

    async def connect_user(self, user_id: str, ws: WebSocket) -> None:
        await ws.accept()
        self.user_sockets[user_id].add(ws)

    def disconnect_user(self, user_id: str, ws: WebSocket) -> None:
        sockets = self.user_sockets.get(user_id)
        if sockets is not None:
            sockets.discard(ws)
            if not sockets:
                self.user_sockets.pop(user_id, None)

    async def disconnect_all_user_sockets(self, user_id: str, code: int = 4403) -> None:
        sockets = list(self.user_sockets.pop(user_id, ()))
        for ws in sockets:
            try:
                await ws.close(code=code)
            except Exception:
                pass

    async def disconnect_user_signal_rooms(self, user_id: str, code: int = 4403) -> None:
        for room_id in list(self.signal_rooms.keys()):
            room = self.signal_rooms.get(room_id)
            if not room:
                continue
            ws = room.pop(user_id, None)
            if not room:
                self.signal_rooms.pop(room_id, None)
            if ws is not None:
                try:
                    await ws.close(code=code)
                except Exception:
                    pass

    def is_online(self, user_id: str) -> bool:
        return bool(self.user_sockets.get(user_id))

    async def notify_user(self, user_id: str, payload: dict) -> None:
        sockets = list(self.user_sockets.get(user_id, ()))
        dead: list[WebSocket] = []
        for ws in sockets:
            try:
                await ws.send_json(payload)
            except Exception:
                dead.append(ws)
        for ws in dead:
            self.disconnect_user(user_id, ws)

    async def join_signal_room(self, invite_id: str, user_id: str, ws: WebSocket) -> None:
        await ws.accept()
        room = self.signal_rooms[invite_id]
        room[user_id] = ws
        # Inform peer if already waiting
        for peer_id, peer_ws in list(room.items()):
            if peer_id != user_id:
                try:
                    await peer_ws.send_json({"type": "peer_joined", "user_id": user_id})
                    await ws.send_json({"type": "peer_joined", "user_id": peer_id})
                except Exception:
                    pass

    def leave_signal_room(self, invite_id: str, user_id: str, ws: WebSocket | None = None) -> None:
        room = self.signal_rooms.get(invite_id)
        if room is not None:
            if ws is None or room.get(user_id) is ws:
                room.pop(user_id, None)
            if not room:
                self.signal_rooms.pop(invite_id, None)

    async def relay_signal(self, invite_id: str, sender_id: str, message: dict) -> None:
        room = self.signal_rooms.get(invite_id, {})
        dead: list[tuple[str, WebSocket]] = []
        for peer_id, peer_ws in list(room.items()):
            if peer_id != sender_id:
                try:
                    await peer_ws.send_json({"from": sender_id, **message})
                except Exception:
                    dead.append((peer_id, peer_ws))
        for peer_id, peer_ws in dead:
            self.leave_signal_room(invite_id, peer_id, peer_ws)


realtime = RealtimeManager()
