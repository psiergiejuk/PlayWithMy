package com.playwithmy.app.online

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun UserAvatar(
    displayName: String,
    avatarPath: String?,
    size: Dp = 44.dp,
    online: Boolean? = null,
    onClick: (() -> Unit)? = null
) {
    val bitmap = remember(avatarPath) {
        if (!avatarPath.isNullOrBlank() && File(avatarPath).exists()) {
            runCatching { BitmapFactory.decodeFile(avatarPath)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    val fallbackColor = remember(displayName) {
        val palette = listOf(
            Color(0xFF2563EB),
            Color(0xFF0D9488),
            Color(0xFF7C3AED),
            Color(0xFFD97706),
            Color(0xFFDC2626),
            Color(0xFF059669)
        )
        palette[abs(displayName.hashCode()) % palette.size]
    }

    val initials = remember(displayName) {
        displayName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "?" }
    }

    Box(
        modifier = Modifier
            .size(size)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(fallbackColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge
                )
            }
        }

        if (online != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (online) Color(0xFF22C55E) else Color(0xFF94A3B8))
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineChatScreen(
    isPl: Boolean,
    friend: FriendDto,
    avatarPath: String?,
    messages: List<ChatMessageEntity>,
    peerStats: PeerGameStatsSummary,
    isP2pConnected: Boolean,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onSendMedia: (android.net.Uri) -> Unit,
    onInviteToPlay: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var draft by rememberSaveable(friend.userId) { mutableStateOf("") }
    var showStats by rememberSaveable(friend.userId) { mutableStateOf(false) }
    val listState = rememberLazyListState()

    var hasScrolledInitially by rememberSaveable(friend.userId) { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSendMedia(uri)
        }
    }

    val lastMessageId = messages.lastOrNull()?.id
    LaunchedEffect(lastMessageId, messages.size) {
        if (messages.isNotEmpty()) {
            if (!hasScrolledInitially) {
                listState.scrollToItem(messages.lastIndex)
                hasScrolledInitially = true
            } else {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UserAvatar(
                            displayName = friend.displayName,
                            avatarPath = avatarPath,
                            size = 38.dp,
                            online = friend.online || isP2pConnected
                        )
                        Column {
                            Text(
                                text = friend.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isP2pConnected -> if (isPl) "Połączono P2P (na żywo)" else "Connected P2P (live)"
                                    friend.online -> "Online"
                                    else -> if (isPl) "Offline (kolejka P2P)" else "Offline (P2P queue)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isP2pConnected || friend.online) {
                                    Color(0xFF16A34A)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showStats = !showStats }) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = if (isPl) "Statystyki gier" else "Game stats",
                            tint = if (showStats) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onInviteToPlay) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = if (isPl) "Zaproś do gry" else "Invite to play",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (showStats) {
                PeerGameStatsCard(
                    isPl = isPl,
                    peerName = friend.displayName,
                    stats = peerStats,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isPl) {
                            "Napisz wiadomość lub wyślij zdjęcie/wideo/plik.\nWszystko leci bezpośrednio P2P między Waszymi telefonami."
                        } else {
                            "Send a message, photo, video or file.\nEverything transfers directly P2P between your devices."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubbleItem(
                            msg = msg,
                            friendName = friend.displayName,
                            friendAvatarPath = avatarPath,
                            isPl = isPl,
                            onOpenFile = { path, mime ->
                                openLocalChatFile(context, path, mime)
                            }
                        )
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = { mediaPicker.launch(arrayOf("*/*")) }) {
                    Icon(
                        imageVector = Icons.Default.AttachFile,
                        contentDescription = if (isPl) "Załącz plik" else "Attach file"
                    )
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(if (isPl) "Wiadomość P2P…" else "P2P message…")
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val toSend = draft.trim()
                        if (toSend.isNotEmpty()) {
                            onSendText(toSend)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = if (isPl) "Wyślij" else "Send",
                        tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    msg: ChatMessageEntity,
    friendName: String,
    friendAvatarPath: String?,
    isPl: Boolean,
    onOpenFile: (String, String) -> Unit
) {
    val isOut = msg.direction == ChatDirection.OUT
    val bubbleColor = if (isOut) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val textColor = if (isOut) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val bubbleBorder = if (isOut) {
        null
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
    }
    val timeStr = remember(msg.timestamp) {
        formatChatTimestamp(msg.timestamp)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isOut) 52.dp else 2.dp,
                end = if (isOut) 2.dp else 52.dp
            ),
        horizontalArrangement = if (isOut) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isOut) {
            UserAvatar(
                displayName = friendName,
                avatarPath = friendAvatarPath,
                size = 26.dp
            )
            Spacer(Modifier.width(6.dp))
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isOut) 18.dp else 4.dp,
                bottomEnd = if (isOut) 4.dp else 18.dp
            ),
            color = bubbleColor,
            border = bubbleBorder,
            shadowElevation = if (isOut) 2.dp else 1.dp,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (msg.type) {
                    ChatMessageType.IMAGE -> {
                        val path = msg.localPath
                        val imgBitmap = remember(path) {
                            if (!path.isNullOrBlank() && File(path).exists()) {
                                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
                            } else {
                                null
                            }
                        }
                        if (imgBitmap != null) {
                            Image(
                                bitmap = imgBitmap,
                                contentDescription = msg.fileName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (path != null) onOpenFile(path, msg.mimeType ?: "image/*")
                                    }
                            )
                        } else {
                            Text(
                                text = "📷 ${msg.fileName ?: if (isPl) "Zdjęcie" else "Photo"}",
                                color = textColor,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    ChatMessageType.VIDEO -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                .clickable {
                                    msg.localPath?.let { onOpenFile(it, msg.mimeType ?: "video/*") }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = msg.fileName ?: if (isPl) "Wideo" else "Video",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFileSize(msg.fileSize),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    ChatMessageType.FILE -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                .clickable {
                                    msg.localPath?.let { onOpenFile(it, msg.mimeType ?: "*/*") }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.InsertDriveFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = msg.fileName ?: if (isPl) "Plik" else "File",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFileSize(msg.fileSize),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    ChatMessageType.TEXT, ChatMessageType.GAME_RESULT -> {
                        Text(
                            text = msg.text,
                            color = textColor,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.7f)
                    )
                    if (isOut) {
                        Icon(
                            imageVector = if (msg.status == ChatDeliveryStatus.DELIVERED) {
                                Icons.Default.DoneAll
                            } else {
                                Icons.Default.Schedule
                            },
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (msg.status == ChatDeliveryStatus.DELIVERED) {
                                Color(0xFFBBF7D0)
                            } else {
                                textColor.copy(alpha = 0.7f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeerGameStatsCard(
    isPl: Boolean,
    peerName: String,
    stats: PeerGameStatsSummary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isPl) "Statystyki gier z: $peerName" else "Game stats with $peerName",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (stats.totalGames == 0) {
                Text(
                    text = if (isPl) "Brak jeszcze zakończonych gier online z tą osobą." else "No completed online games with this friend yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatMiniPill(if (isPl) "Wygrane" else "Wins", stats.wins.toString())
                    StatMiniPill(if (isPl) "Przegrane" else "Losses", stats.losses.toString())
                    StatMiniPill(if (isPl) "Remisy" else "Draws", stats.draws.toString())
                    StatMiniPill("Co-op", stats.coopCompleted.toString())
                }
                HorizontalDivider()
                val dateFmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }
                for (item in stats.recent.take(5)) {
                    val outcomeLabel = when (item.outcome) {
                        OnlineGameOutcome.WIN -> if (isPl) "Wygrana" else "Win"
                        OnlineGameOutcome.LOSS -> if (isPl) "Przegrana" else "Loss"
                        OnlineGameOutcome.DRAW -> if (isPl) "Remis" else "Draw"
                        OnlineGameOutcome.COMPLETED -> if (isPl) "Ukończono" else "Completed"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${item.game} • $outcomeLabel (${item.durationSeconds}s)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = dateFmt.format(Date(item.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatChatTimestamp(timestampMs: Long): String {
    val locale = Locale.getDefault()
    val nowDay = SimpleDateFormat("yyyyMMdd", locale).format(Date())
    val msgDate = Date(timestampMs)
    val msgDay = SimpleDateFormat("yyyyMMdd", locale).format(msgDate)
    val pattern = if (nowDay == msgDay) "HH:mm" else "dd.MM HH:mm"
    return SimpleDateFormat(pattern, locale).format(msgDate)
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)
    return String.format(Locale.getDefault(), "%.1f MB", kb / 1024.0)
}

private fun openLocalChatFile(context: Context, path: String, mimeType: String) {
    val file = File(path)
    if (!file.exists()) return
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}
