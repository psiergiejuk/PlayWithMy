package com.playwithmy.app.online

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

enum class ChatDirection { OUT, IN }

enum class ChatMessageType { TEXT, IMAGE, VIDEO, FILE, GAME_RESULT }

enum class ChatDeliveryStatus { PENDING, DELIVERED }

data class ChatMessageEntity(
    val id: String,
    val peerId: String,
    val direction: ChatDirection,
    val type: ChatMessageType,
    val text: String,
    val localPath: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val status: ChatDeliveryStatus = ChatDeliveryStatus.PENDING,
    val isRead: Boolean = true
)

data class ChatPeerSummary(
    val peerId: String,
    val lastText: String,
    val lastType: ChatMessageType,
    val lastTimestamp: Long,
    val unreadCount: Int,
    val pendingOutgoingCount: Int
)

enum class OnlineGameOutcome { WIN, LOSS, DRAW, COMPLETED }

data class OnlineGameStatEntity(
    val id: String,
    val peerId: String,
    val peerName: String,
    val game: String,
    val mode: String,
    val outcome: OnlineGameOutcome,
    val durationSeconds: Long,
    val detailCount: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class PeerGameStatsSummary(
    val totalGames: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val coopCompleted: Int = 0,
    val recent: List<OnlineGameStatEntity> = emptyList()
)

class LocalOnlineDb(private val context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "playwithmy_online.db",
    null,
    1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS chat_messages (
                id TEXT PRIMARY KEY,
                peer_id TEXT NOT NULL,
                direction TEXT NOT NULL,
                msg_type TEXT NOT NULL,
                text_content TEXT NOT NULL,
                local_path TEXT,
                file_name TEXT,
                mime_type TEXT,
                file_size INTEGER NOT NULL DEFAULT 0,
                timestamp INTEGER NOT NULL,
                status TEXT NOT NULL,
                is_read INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_chat_peer_time ON chat_messages(peer_id, timestamp)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_chat_peer_status ON chat_messages(peer_id, direction, status)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS online_game_stats (
                id TEXT PRIMARY KEY,
                peer_id TEXT NOT NULL,
                peer_name TEXT NOT NULL,
                game TEXT NOT NULL,
                mode TEXT NOT NULL,
                outcome TEXT NOT NULL,
                duration_seconds INTEGER NOT NULL DEFAULT 0,
                detail_count INTEGER NOT NULL DEFAULT 0,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stats_peer_time ON online_game_stats(peer_id, timestamp)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS avatar_cache (
                user_id TEXT PRIMARY KEY,
                version INTEGER NOT NULL DEFAULT 0,
                local_path TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // --- Chat Messages ---

    @Synchronized
    fun insertOrIgnoreMessage(msg: ChatMessageEntity) {
        val values = ContentValues().apply {
            put("id", msg.id)
            put("peer_id", msg.peerId.uppercase())
            put("direction", msg.direction.name)
            put("msg_type", msg.type.name)
            put("text_content", msg.text)
            put("local_path", msg.localPath)
            put("file_name", msg.fileName)
            put("mime_type", msg.mimeType)
            put("file_size", msg.fileSize)
            put("timestamp", msg.timestamp)
            put("status", msg.status.name)
            put("is_read", if (msg.isRead) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("chat_messages", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    @Synchronized
    fun markMessageDelivered(messageId: String) {
        val values = ContentValues().apply { put("status", ChatDeliveryStatus.DELIVERED.name) }
        writableDatabase.update("chat_messages", values, "id = ?", arrayOf(messageId))
    }

    @Synchronized
    fun markPeerRead(peerId: String) {
        val values = ContentValues().apply { put("is_read", 1) }
        writableDatabase.update(
            "chat_messages",
            values,
            "peer_id = ? AND direction = ? AND is_read = 0",
            arrayOf(peerId.uppercase(), ChatDirection.IN.name)
        )
    }

    @Synchronized
    fun getMessagesForPeer(peerId: String, limit: Int = 200): List<ChatMessageEntity> {
        val list = mutableListOf<ChatMessageEntity>()
        readableDatabase.rawQuery(
            "SELECT id, peer_id, direction, msg_type, text_content, local_path, file_name, mime_type, file_size, timestamp, status, is_read " +
                "FROM chat_messages WHERE peer_id = ? ORDER BY timestamp ASC LIMIT ?",
            arrayOf(peerId.uppercase(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChatMessageEntity(
                        id = c.getString(0),
                        peerId = c.getString(1),
                        direction = ChatDirection.valueOf(c.getString(2)),
                        type = ChatMessageType.valueOf(c.getString(3)),
                        text = c.getString(4),
                        localPath = c.getString(5),
                        fileName = c.getString(6),
                        mimeType = c.getString(7),
                        fileSize = c.getLong(8),
                        timestamp = c.getLong(9),
                        status = ChatDeliveryStatus.valueOf(c.getString(10)),
                        isRead = c.getInt(11) != 0
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun getPendingOutgoing(peerId: String): List<ChatMessageEntity> {
        val list = mutableListOf<ChatMessageEntity>()
        readableDatabase.rawQuery(
            "SELECT id, peer_id, direction, msg_type, text_content, local_path, file_name, mime_type, file_size, timestamp, status, is_read " +
                "FROM chat_messages WHERE peer_id = ? AND direction = ? AND status = ? ORDER BY timestamp ASC",
            arrayOf(peerId.uppercase(), ChatDirection.OUT.name, ChatDeliveryStatus.PENDING.name)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChatMessageEntity(
                        id = c.getString(0),
                        peerId = c.getString(1),
                        direction = ChatDirection.valueOf(c.getString(2)),
                        type = ChatMessageType.valueOf(c.getString(3)),
                        text = c.getString(4),
                        localPath = c.getString(5),
                        fileName = c.getString(6),
                        mimeType = c.getString(7),
                        fileSize = c.getLong(8),
                        timestamp = c.getLong(9),
                        status = ChatDeliveryStatus.valueOf(c.getString(10)),
                        isRead = c.getInt(11) != 0
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun deletePendingOutgoingForPeer(peerId: String) {
        writableDatabase.delete(
            "chat_messages",
            "peer_id = ? AND direction = ? AND status = ?",
            arrayOf(peerId.uppercase(), ChatDirection.OUT.name, ChatDeliveryStatus.PENDING.name)
        )
    }

    @Synchronized
    fun getPeersWithPendingOutgoing(): Map<String, Int> {
        val result = linkedMapOf<String, Int>()
        readableDatabase.rawQuery(
            "SELECT peer_id, COUNT(*) FROM chat_messages " +
                "WHERE direction = ? AND status = ? GROUP BY peer_id ORDER BY MIN(timestamp) ASC",
            arrayOf(ChatDirection.OUT.name, ChatDeliveryStatus.PENDING.name)
        ).use { c ->
            while (c.moveToNext()) {
                val peerId = c.getString(0)
                val count = c.getInt(1)
                if (peerId.isNotBlank() && count > 0) {
                    result[peerId.uppercase()] = count
                }
            }
        }
        return result
    }

    @Synchronized
    fun getTotalPendingOutgoingCount(): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM chat_messages WHERE direction = ? AND status = ?",
            arrayOf(ChatDirection.OUT.name, ChatDeliveryStatus.PENDING.name)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    @Synchronized
    fun getChatSummaries(): Map<String, ChatPeerSummary> {
        val map = mutableMapOf<String, ChatPeerSummary>()
        val db = readableDatabase
        db.rawQuery(
            """
            SELECT m.peer_id, m.text_content, m.msg_type, m.timestamp,
                   (SELECT COUNT(*) FROM chat_messages u WHERE u.peer_id = m.peer_id AND u.direction = 'IN' AND u.is_read = 0) AS unread_cnt,
                   (SELECT COUNT(*) FROM chat_messages p WHERE p.peer_id = m.peer_id AND p.direction = 'OUT' AND p.status = 'PENDING') AS pend_cnt
            FROM chat_messages m
            INNER JOIN (
                SELECT peer_id, MAX(timestamp) AS max_ts FROM chat_messages GROUP BY peer_id
            ) latest ON m.peer_id = latest.peer_id AND m.timestamp = latest.max_ts
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val peerId = c.getString(0)
                map[peerId] = ChatPeerSummary(
                    peerId = peerId,
                    lastText = c.getString(1),
                    lastType = ChatMessageType.valueOf(c.getString(2)),
                    lastTimestamp = c.getLong(3),
                    unreadCount = c.getInt(4),
                    pendingOutgoingCount = c.getInt(5)
                )
            }
        }
        return map
    }

    // --- Online Game Statistics ---

    @Synchronized
    fun insertGameResult(stat: OnlineGameStatEntity) {
        val values = ContentValues().apply {
            put("id", stat.id)
            put("peer_id", stat.peerId.uppercase())
            put("peer_name", stat.peerName)
            put("game", stat.game)
            put("mode", stat.mode)
            put("outcome", stat.outcome.name)
            put("duration_seconds", stat.durationSeconds)
            put("detail_count", stat.detailCount)
            put("timestamp", stat.timestamp)
        }
        writableDatabase.insertWithOnConflict("online_game_stats", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun getPeerStatsSummary(peerId: String, recentLimit: Int = 20): PeerGameStatsSummary {
        val list = mutableListOf<OnlineGameStatEntity>()
        var wins = 0
        var losses = 0
        var draws = 0
        var coop = 0
        var total = 0

        readableDatabase.rawQuery(
            "SELECT id, peer_id, peer_name, game, mode, outcome, duration_seconds, detail_count, timestamp " +
                "FROM online_game_stats WHERE peer_id = ? ORDER BY timestamp DESC",
            arrayOf(peerId.uppercase())
        ).use { c ->
            while (c.moveToNext()) {
                val entity = OnlineGameStatEntity(
                    id = c.getString(0),
                    peerId = c.getString(1),
                    peerName = c.getString(2),
                    game = c.getString(3),
                    mode = c.getString(4),
                    outcome = OnlineGameOutcome.valueOf(c.getString(5)),
                    durationSeconds = c.getLong(6),
                    detailCount = c.getInt(7),
                    timestamp = c.getLong(8)
                )
                total++
                when (entity.outcome) {
                    OnlineGameOutcome.WIN -> wins++
                    OnlineGameOutcome.LOSS -> losses++
                    OnlineGameOutcome.DRAW -> draws++
                    OnlineGameOutcome.COMPLETED -> coop++
                }
                if (list.size < recentLimit) {
                    list.add(entity)
                }
            }
        }

        return PeerGameStatsSummary(
            totalGames = total,
            wins = wins,
            losses = losses,
            draws = draws,
            coopCompleted = coop,
            recent = list
        )
    }

    // --- Avatar Cache ---

    @Synchronized
    fun getCachedAvatar(userId: String): Pair<Int, String>? {
        readableDatabase.rawQuery(
            "SELECT version, local_path FROM avatar_cache WHERE user_id = ?",
            arrayOf(userId.uppercase())
        ).use { c ->
            if (c.moveToFirst()) {
                val version = c.getInt(0)
                val path = c.getString(1)
                if (File(path).exists()) return version to path
            }
        }
        return null
    }

    @Synchronized
    fun saveAvatarBytes(userId: String, version: Int, bytes: ByteArray): String {
        val uid = userId.uppercase()
        val dir = File(context.applicationContext.filesDir, "avatars").apply { mkdirs() }
        val file = File(dir, "$uid.jpg")
        file.writeBytes(bytes)
        val values = ContentValues().apply {
            put("user_id", uid)
            put("version", version)
            put("local_path", file.absolutePath)
        }
        writableDatabase.insertWithOnConflict("avatar_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return file.absolutePath
    }

    fun getChatMediaDir(): File =
        File(context.applicationContext.filesDir, "chat_media").apply { mkdirs() }

    companion object {
        @Volatile
        private var instance: LocalOnlineDb? = null

        fun getInstance(context: Context): LocalOnlineDb {
            return instance ?: synchronized(this) {
                instance ?: LocalOnlineDb(context.applicationContext).also { instance = it }
            }
        }
    }
}
