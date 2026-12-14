package com.playwithmy.app.online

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
import java.util.Locale
import java.util.concurrent.TimeUnit

object BackgroundSyncCoordinator {
    private const val WORK_NAME = "playwithmy_periodic_online_sync"

    fun ensureDefaultWorkScheduled(context: Context) {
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

    fun applySyncMode(context: Context, active1MinEnabled: Boolean) {
        val appCtx = context.applicationContext
        ensureDefaultWorkScheduled(appCtx)
        val serviceIntent = Intent(appCtx, OnlineSyncForegroundService::class.java)
        if (active1MinEnabled) {
            runCatching { ContextCompat.startForegroundService(appCtx, serviceIntent) }
        } else {
            runCatching { appCtx.stopService(serviceIntent) }
        }
    }

    suspend fun pollOnce(context: Context) {
        val repo = OnlineRepository(context.applicationContext)
        val profile = runCatching { repo.getProfileOnce() }.getOrNull() ?: return
        if (!profile.isRegistered || !profile.isApproved) return

        val api = PlayWithMyApi()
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
        return Result.success()
    }
}

class OnlineSyncForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        InviteNotificationHelper.ensureChannel(this)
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

        val notification = NotificationCompat.Builder(this, InviteNotificationHelper.BG_SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("PlayWithMy")
            .setContentText(
                if (isPl) "Nasłuchiwanie zaproszeń i czatu P2P (co 1 min)"
                else "Checking for invites & P2P chat (every 1 min)"
            )
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (pollJob == null || pollJob?.isActive != true) {
            pollJob = serviceScope.launch {
                while (isActive) {
                    runCatching { BackgroundSyncCoordinator.pollOnce(applicationContext) }
                    delay(60_000L)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        pollJob?.cancel()
        serviceScope.cancel()
    }

    companion object {
        private const val NOTIFICATION_ID = 9001
    }
}
