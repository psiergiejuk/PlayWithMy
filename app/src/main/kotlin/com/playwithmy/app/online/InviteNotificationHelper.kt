package com.playwithmy.app.online

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.playwithmy.app.MainActivity
import com.playwithmy.app.R
import java.util.Locale

object InviteNotificationHelper {
    const val CHANNEL_ID = "playwithmy_invites"
    const val BG_SERVICE_CHANNEL_ID = "playwithmy_bg_sync"
    const val EXTRA_OPEN_ONLINE_LOBBY = "open_online_lobby"
    const val EXTRA_INVITE_ID = "invite_id"
    const val EXTRA_CHAT_PEER_ID = "chat_peer_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val isPl = Locale.getDefault().language.equals("pl", ignoreCase = true)
            val name = if (isPl) "Zaproszenia do gry" else "Game invites"
            val desc = if (isPl) {
                "Powiadomienia gdy znajomy zaprasza do wspólnej gry P2P"
            } else {
                "Notifications when a friend invites you to play P2P"
            }
            val channel = NotificationChannel(
                CHANNEL_ID,
                name,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = desc
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)

            val bgName = if (isPl) "Synchronizacja w tle" else "Background sync"
            val bgDesc = if (isPl) {
                "Cichy serwis sprawdzający zaproszenia i nowe wiadomości P2P co 1 min"
            } else {
                "Silent service checking for game invites and P2P messages every 1 min"
            }
            val bgChannel = NotificationChannel(
                BG_SERVICE_CHANNEL_ID,
                bgName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = bgDesc
                setShowBadge(false)
            }
            manager?.createNotificationChannel(bgChannel)
        }
    }

    fun showInviteNotification(context: Context, invite: InviteDto) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)

        val isPl = Locale.getDefault().language.equals("pl", ignoreCase = true)
        val sender = invite.fromDisplayName.ifBlank { invite.fromUserId }
        val title = if (isPl) "$sender chce z Tobą zagrać!" else "$sender wants to play with you!"
        val body = if (isPl) {
            "Kliknij, aby przejść do gry i odebrać zaproszenie."
        } else {
            "Tap to open the game and accept the invite."
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ONLINE_LOBBY, true)
            putExtra(EXTRA_INVITE_ID, invite.inviteId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            invite.inviteId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(invite.inviteId.hashCode(), notification)
        }
    }

    fun cancelInviteNotification(context: Context, inviteId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(inviteId.hashCode())
        }
    }

    fun showChatNotification(
        context: Context,
        peerId: String,
        peerName: String,
        previewText: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ONLINE_LOBBY, true)
            putExtra(EXTRA_CHAT_PEER_ID, peerId.uppercase())
        }

        val notifId = ("chat_" + peerId.uppercase()).hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(peerName.ifBlank { peerId })
            .setContentText(previewText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun cancelChatNotification(context: Context, peerId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(("chat_" + peerId.uppercase()).hashCode())
        }
    }
}
