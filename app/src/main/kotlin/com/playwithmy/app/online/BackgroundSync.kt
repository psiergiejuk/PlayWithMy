package com.playwithmy.app.online

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.playwithmy.app.MainActivity
import com.playwithmy.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object BackgroundSyncCoordinator {
    private const val WORK_NAME = "playwithmy_periodic_online_sync"
    internal const val ACTION_REFRESH_MODE = "com.playwithmy.app.online.ACTION_REFRESH_MODE"
    internal const val ACTION_DELIVER_PENDING = "com.playwithmy.app.online.ACTION_DELIVER_PENDING"

    private val viewModelActive = AtomicBoolean(false)
    internal var apiFactory: () -> PlayWithMyApi = { PlayWithMyApi() }

    fun isViewModelActive(): Boolean = viewModelActive.get()

    fun setViewModelActive(context: Context, active: Boolean) {
        viewModelActive.set(active)
        val appCtx = context.applicationContext
        if (!active) {
            // App UI/ViewModel closed — if there are pending outgoing P2P messages, hand off to foreground service
            val pending = runCatching { LocalOnlineDb.getInstance(appCtx).getTotalPendingOutgoingCount() }.getOrDefault(0)
            if (pending > 0) {
                ensurePendingDeliveryService(appCtx)
            }
        }
    }

    fun ensureDefaultWorkScheduled(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<OnlinePollWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun ensurePendingDeliveryService(context: Context) {
        val appCtx = context.applicationContext
        ensureDefaultWorkScheduled(appCtx)
        val serviceIntent = Intent(appCtx, OnlineSyncForegroundService::class.java).apply {
            action = ACTION_DELIVER_PENDING
        }
        runCatching { ContextCompat.startForegroundService(appCtx, serviceIntent) }
    }

    fun onPendingQueueChanged(context: Context) {
        val appCtx = context.applicationContext
        val pending = runCatching { LocalOnlineDb.getInstance(appCtx).getTotalPendingOutgoingCount() }.getOrDefault(0)
        if (pending > 0) {
            ensurePendingDeliveryService(appCtx)
        } else {
            val serviceIntent = Intent(appCtx, OnlineSyncForegroundService::class.java).apply {
                action = ACTION_REFRESH_MODE
            }
            // Ask running service to refresh notification / stop itself if 1-min mode is off
            runCatching { appCtx.startService(serviceIntent) }
        }
    }

    fun applySyncMode(context: Context, active1MinEnabled: Boolean) {
        val appCtx = context.applicationContext
        ensureDefaultWorkScheduled(appCtx)
        val pending = runCatching { LocalOnlineDb.getInstance(appCtx).getTotalPendingOutgoingCount() }.getOrDefault(0)
        val serviceIntent = Intent(appCtx, OnlineSyncForegroundService::class.java).apply {
            action = ACTION_REFRESH_MODE
        }
        if (active1MinEnabled || pending > 0) {
            runCatching { ContextCompat.startForegroundService(appCtx, serviceIntent) }
        } else {
            runCatching { appCtx.stopService(serviceIntent) }
        }
    }

    suspend fun pollOnce(context: Context) {
        val repo = OnlineRepository(context.applicationContext)
        val profile = runCatching { repo.getProfileOnce() }.getOrNull() ?: return
        if (!profile.isRegistered || !profile.isApproved) return

        val api = apiFactory()
        val isPl = Locale.getDefault().language.equals("pl", ignoreCase = true)

        runCatching { api.listIncomingInvites(profile.authToken) }
            .onSuccess { invites ->
                invites.forEach { invite ->
                    InviteNotificationHelper.showInviteNotification(context, invite)
                }
            }

        runCatching { api.listPendingChats(profile.authToken) }
            .onSuccess { pendingList ->
                pendingList.forEach { item ->
                    val label = if (isPl) {
                        if (item.pendingCount > 1) {
                            "Masz ${item.pendingCount} nowe wiadomości (kliknij, aby pobrać P2P)"
                        } else {
                            "Nowa wiadomość (kliknij, aby pobrać P2P)"
                        }
                    } else {
                        "New P2P message (${item.pendingCount}) — tap to sync"
                    }
                    InviteNotificationHelper.showChatNotification(
                        context = context,
                        peerId = item.fromUserId,
                        peerName = item.fromDisplayName,
                        previewText = label
                    )
                }
            }
    }
}

class OnlinePollWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        BackgroundSyncCoordinator.pollOnce(applicationContext)
        val pending = runCatching { LocalOnlineDb.getInstance(applicationContext).getTotalPendingOutgoingCount() }.getOrDefault(0)
        if (pending > 0 && !BackgroundSyncCoordinator.isViewModelActive()) {
            BackgroundSyncCoordinator.ensurePendingDeliveryService(applicationContext)
        }
        return Result.success()
    }
}

class OnlineSyncForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null

    private lateinit var repo: OnlineRepository
    private lateinit var localDb: LocalOnlineDb
    private val api: PlayWithMyApi get() = BackgroundSyncCoordinator.apiFactory()

    private var bgUserSocket: WebSocket? = null
    private var bgChatSyncManager: P2pChatSyncManager? = null
    private var lastBgPollMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        repo = OnlineRepository(applicationContext)
        localDb = LocalOnlineDb.getInstance(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        InviteNotificationHelper.ensureChannel(this)
        val pendingCount = runCatching { localDb.getTotalPendingOutgoingCount() }.getOrDefault(0)
        val notification = buildNotification(pendingCount = pendingCount)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (syncJob == null || syncJob?.isActive != true) {
            syncJob = serviceScope.launch {
                runSyncLoop()
            }
        }
        return START_STICKY
    }

    private suspend fun runSyncLoop() {
        while (serviceScope.isActive) {
            val profile = runCatching { repo.getProfileOnce() }.getOrNull()
            val active1Min = runCatching { repo.getActiveBgSyncOnce() }.getOrDefault(false)
            val pendingByPeer = runCatching { localDb.getPeersWithPendingOutgoing() }.getOrDefault(emptyMap())
            val totalPending = pendingByPeer.values.sum()

            if (profile == null || !profile.isRegistered || !profile.isApproved) {
                releaseBackgroundP2p()
                if (!active1Min) {
                    stopSelf()
                    return
                }
                delay(60_000L)
                continue
            }

            if (totalPending == 0 && !active1Min) {
                releaseBackgroundP2p()
                stopSelf()
                return
            }

            updateNotification(totalPending)

            val vmActive = BackgroundSyncCoordinator.isViewModelActive()
            if (vmActive) {
                // Foreground ViewModel owns /ws/user and P2pChatSyncManager; avoid duplicate sockets
                releaseBackgroundP2p()
            } else if (totalPending > 0) {
                // App UI is closed: keep /ws/user open so sender appears online & receives chat_sync_request
                ensureBackgroundUserSocket(profile)
                bgUserSocket?.send("ping")

                // Actively check if any recipient with pending messages is online now
                for ((peerId, _) in pendingByPeer) {
                    if (!serviceScope.isActive || BackgroundSyncCoordinator.isViewModelActive()) break
                    if (localDb.getPendingOutgoing(peerId).isEmpty()) continue

                    val syncResult = runCatching { api.requestChatSync(profile.authToken, peerId) }
                    val err = syncResult.exceptionOrNull()
                    if (err is ApiException && err.code == 403) {
                        if (err.message?.contains("Not a friend", ignoreCase = true) == true) {
                            // Peer removed us from friends — stop retrying permanently
                            localDb.deletePendingOutgoingForPeer(peerId)
                        } else {
                            // Account blocked/revoked — stop background retries
                            releaseBackgroundP2p()
                            stopSelf()
                            return
                        }
                        continue
                    }
                    val sync = syncResult.getOrNull()
                    if (sync != null && sync.peerOnline) {
                        val mgr = ensureBackgroundChatManager(profile)
                        mgr.connectForPeer(
                            authToken = profile.authToken,
                            myUserId = profile.userId,
                            peerUserId = peerId,
                            roomId = sync.roomId
                        )
                        // Give WebRTC DataChannel up to 12 seconds to connect and flush pending messages/files
                        var waitedMs = 0L
                        while (waitedMs < 12_000L && serviceScope.isActive && !BackgroundSyncCoordinator.isViewModelActive()) {
                            delay(500L)
                            waitedMs += 500L
                            if (localDb.getPendingOutgoing(peerId).isEmpty()) break
                        }
                    }
                }

                // Re-check immediately after delivery attempts
                val remaining = runCatching { localDb.getTotalPendingOutgoingCount() }.getOrDefault(0)
                updateNotification(remaining)
                if (remaining == 0) {
                    releaseBackgroundP2p()
                    if (!active1Min) {
                        stopSelf()
                        return
                    }
                }
            } else {
                releaseBackgroundP2p()
            }

            // Periodic 1-min poll for incoming invites & pending chats when enabled
            val now = System.currentTimeMillis()
            if (active1Min && now - lastBgPollMs >= 60_000L) {
                lastBgPollMs = now
                runCatching { BackgroundSyncCoordinator.pollOnce(applicationContext) }
            }

            val nextDelayMs = if (totalPending > 0) 15_000L else 60_000L
            delay(nextDelayMs)
        }
    }

    private fun ensureBackgroundUserSocket(profile: OnlineProfile) {
        if (bgUserSocket != null) return
        bgUserSocket = api.connectUserSocket(
            token = profile.authToken,
            onEvent = { event -> handleBackgroundUserEvent(profile, event) },
            onClosed = { bgUserSocket = null }
        )
    }

    private fun handleBackgroundUserEvent(profile: OnlineProfile, event: JSONObject) {
        if (BackgroundSyncCoordinator.isViewModelActive()) return
        when (event.optString("type")) {
            "chat_sync_request" -> {
                val roomId = event.optString("room_id")
                val fromId = event.optString("from_user_id")
                if (roomId.isNotBlank() && fromId.isNotBlank()) {
                    val mgr = ensureBackgroundChatManager(profile)
                    mgr.connectForPeer(
                        authToken = profile.authToken,
                        myUserId = profile.userId,
                        peerUserId = fromId,
                        roomId = roomId
                    )
                }
            }
            "chat_pending" -> {
                val fromId = event.optString("from_user_id")
                val fromName = event.optString("from_display_name", fromId)
                if (fromId.isNotBlank()) {
                    InviteNotificationHelper.showChatNotification(
                        context = applicationContext,
                        peerId = fromId,
                        peerName = fromName,
                        previewText = if (Locale.getDefault().language.equals("pl", ignoreCase = true)) {
                            "Nowa wiadomość P2P"
                        } else {
                            "New P2P message"
                        }
                    )
                }
            }
        }
    }

    private fun ensureBackgroundChatManager(profile: OnlineProfile): P2pChatSyncManager {
        bgChatSyncManager?.let { return it }
        val created = P2pChatSyncManager(
            context = applicationContext,
            api = api,
            db = localDb,
            onIncomingMessage = { entity ->
                serviceScope.launch {
                    val preview = when (entity.type) {
                        ChatMessageType.TEXT, ChatMessageType.GAME_RESULT -> entity.text
                        ChatMessageType.IMAGE -> "📷 Zdjęcie / Photo"
                        ChatMessageType.VIDEO -> "🎬 Wideo / Video"
                        ChatMessageType.FILE -> "📎 ${entity.fileName ?: "Plik"}"
                    }
                    InviteNotificationHelper.showChatNotification(
                        context = applicationContext,
                        peerId = entity.peerId,
                        peerName = entity.peerId,
                        previewText = preview
                    )
                }
            },
            onMessageDelivered = { _, _ ->
                serviceScope.launch {
                    val remaining = runCatching { localDb.getTotalPendingOutgoingCount() }.getOrDefault(0)
                    updateNotification(remaining)
                    if (remaining == 0) {
                        val active1Min = runCatching { repo.getActiveBgSyncOnce() }.getOrDefault(false)
                        if (!active1Min) {
                            releaseBackgroundP2p()
                            stopSelf()
                        }
                    }
                }
            },
            onPeerSyncDone = { peerId ->
                serviceScope.launch {
                    runCatching { api.ackPendingChat(profile.authToken, peerId) }
                }
            }
        )
        bgChatSyncManager = created
        return created
    }

    private fun releaseBackgroundP2p() {
        runCatching { bgUserSocket?.close(1000, "idle") }
        bgUserSocket = null
        runCatching { bgChatSyncManager?.release() }
        bgChatSyncManager = null
    }

    private fun buildNotification(pendingCount: Int): Notification {
        val isPl = Locale.getDefault().language.equals("pl", ignoreCase = true)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(InviteNotificationHelper.EXTRA_OPEN_ONLINE_LOBBY, true)
        }
        val pi = PendingIntent.getActivity(
            this,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (pendingCount > 0) {
            if (isPl) "Oczekuje $pendingCount wiad. do wysłania P2P w tle"
            else "Waiting to deliver $pendingCount P2P message(s)"
        } else {
            if (isPl) "Nasłuchiwanie zaproszeń i czatu P2P (co 1 min)"
            else "Checking for invites & P2P chat (every 1 min)"
        }

        return NotificationCompat.Builder(this, InviteNotificationHelper.BG_SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("PlayWithMy")
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(pendingCount: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification(pendingCount)) }
    }

    override fun onDestroy() {
        super.onDestroy()
        syncJob?.cancel()
        releaseBackgroundP2p()
        serviceScope.cancel()
    }

    companion object {
        private const val NOTIFICATION_ID = 9001
    }
}
