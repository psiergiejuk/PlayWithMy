package com.playwithmy.app.online

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playwithmy.app.R
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.ui.PlayWithMyGame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineFamilyScreen(
    language: HubLanguage,
    viewModel: OnlineViewModel,
    onBack: () -> Unit
) {
    val isPl = language == HubLanguage.PL
    val context = LocalContext.current

    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val incomingInvites by viewModel.incomingInvites.collectAsStateWithLifecycle()
    val outgoingInvite by viewModel.outgoingInvite.collectAsStateWithLifecycle()
    val peerName by viewModel.peerName.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val acceptingInviteId by viewModel.acceptingInviteId.collectAsStateWithLifecycle()
    val p2pState by viewModel.p2pManager.connectionState.collectAsStateWithLifecycle()
    val micEnabled by viewModel.p2pManager.micEnabled.collectAsStateWithLifecycle()
    val cameraEnabled by viewModel.p2pManager.cameraEnabled.collectAsStateWithLifecycle()
    val avatarPaths by viewModel.avatarPaths.collectAsStateWithLifecycle()
    val chatSummaries by viewModel.chatSummaries.collectAsStateWithLifecycle()
    val activeChatPeerId by viewModel.activeChatPeerId.collectAsStateWithLifecycle()
    val activeChatMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val activePeerStats by viewModel.activePeerStats.collectAsStateWithLifecycle()
    val chatConnectedPeerId by viewModel.chatSyncManager.connectedPeerId.collectAsStateWithLifecycle()
    val activeBgSyncEnabled by viewModel.activeBgSyncEnabled.collectAsStateWithLifecycle()

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadMyAvatar(uri)
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(profile.authToken, profile.isApproved) {
        if (profile.isRegistered) {
            viewModel.ensureConnected()
        }
        if (profile.isApproved && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.p2pManager.setMicEnabled(true)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.p2pManager.setCameraEnabled(true)
    }

    fun toggleMic() {
        if (micEnabled) {
            viewModel.p2pManager.setMicEnabled(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) viewModel.p2pManager.setMicEnabled(true)
            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleCamera() {
        if (cameraEnabled) {
            viewModel.p2pManager.setCameraEnabled(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) viewModel.p2pManager.setCameraEnabled(true)
            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // If viewing a 1-on-1 friend chat (and not in an active P2P game session), show the WhatsApp-style chat screen
    val openPeerId = activeChatPeerId
    if (openPeerId != null && p2pState != P2pConnectionState.CONNECTED && p2pState != P2pConnectionState.CONNECTING) {
        val friend = friends.firstOrNull { it.userId.equals(openPeerId, ignoreCase = true) }
            ?: FriendDto(userId = openPeerId, displayName = openPeerId, online = false)
        OnlineChatScreen(
            isPl = isPl,
            friend = friend,
            avatarPath = avatarPaths[friend.userId.uppercase()],
            messages = activeChatMessages,
            peerStats = activePeerStats,
            isP2pConnected = chatConnectedPeerId == friend.userId.uppercase(),
            onBack = { viewModel.closeChat() },
            onSendText = { text -> viewModel.sendChatText(friend.userId, text) },
            onSendMedia = { uri -> viewModel.sendChatMedia(friend.userId, uri) },
            onInviteToPlay = {
                viewModel.closeChat()
                viewModel.sendInvite(friend)
            }
        )
        return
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
                    Text(
                        text = if (isPl) "Rodzina Online (P2P)" else "Family Online (P2P)",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (profile.isRegistered && p2pState != P2pConnectionState.CONNECTED) {
                        IconButton(onClick = { viewModel.refreshAll() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.clearStatusMessage() }) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }
                    }
                }

                when {
                    // 1) Connected P2P Shared Lobby -> Choose game & mode together!
                    p2pState == P2pConnectionState.CONNECTED -> {
                        SharedP2pLobbySection(
                            isPl = isPl,
                            peerName = peerName,
                            micEnabled = micEnabled,
                            cameraEnabled = cameraEnabled,
                            onToggleMic = ::toggleMic,
                            onToggleCamera = ::toggleCamera,
                            onDisconnect = { viewModel.disconnectP2p() },
                            onLaunchGame = { game, mode, diff -> viewModel.launchOnlineGame(game, mode, diff) }
                        )
                    }

                    p2pState == P2pConnectionState.CONNECTING -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = if (isPl) "Zestawianie połączenia P2P z $peerName…" else "Establishing P2P with $peerName…",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(onClick = { viewModel.disconnectP2p() }) {
                                    Text(if (isPl) "Anuluj" else "Cancel")
                                }
                            }
                        }
                    }

                    // 2) Not registered yet -> optional registration
                    !profile.isRegistered -> {
                        RegistrationCard(
                            isPl = isPl,
                            isBusy = isBusy,
                            onRegister = { name -> viewModel.register(name) }
                        )
                    }

                    // 3) Registered, waiting for Admin approval
                    !profile.isApproved -> {
                        PendingApprovalCard(
                            isPl = isPl,
                            profile = profile,
                            isBusy = isBusy,
                            onRefresh = { viewModel.refreshAll() }
                        )
                    }

                    // 4) Approved -> WhatsApp-style Friends & Chats list + 2-min Invites!
                    else -> {
                        ApprovedFriendsSection(
                            isPl = isPl,
                            profile = profile,
                            friends = friends,
                            avatarPaths = avatarPaths,
                            chatSummaries = chatSummaries,
                            incomingInvites = incomingInvites,
                            outgoingInvite = outgoingInvite,
                            peerName = peerName,
                            isBusy = isBusy,
                            acceptingInviteId = acceptingInviteId,
                            activeBgSyncEnabled = activeBgSyncEnabled,
                            onPickMyAvatar = { avatarPicker.launch("image/*") },
                            onToggleActiveBgSync = { viewModel.setActiveBgSyncEnabled(it) },
                            onOpenChat = { viewModel.openChat(it.userId) },
                            onAddFriend = { viewModel.addFriend(it) },
                            onRemoveFriend = { viewModel.removeFriend(it) },
                            onSendInvite = { viewModel.sendInvite(it) },
                            onAcceptInvite = { viewModel.acceptInvite(it) },
                            onDeclineInvite = { viewModel.declineInvite(it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegistrationCard(
    isPl: Boolean,
    isBusy: Boolean,
    onRegister: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isPl) "Rejestracja do gry rodzinnej" else "Register for Family Online",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isPl) {
                    "Wpisz swoją nazwę (np. „Babcia Zosia” lub „Antek”). Po rejestracji otrzymasz 6-znakowe ID i poczekasz na zatwierdzenie przez Admina."
                } else {
                    "Enter your display name (e.g. \"Grandma\" or \"Alex\"). You'll get a 6-character ID and wait for Admin approval."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 32) name = it },
                label = { Text(if (isPl) "Twoja nazwa" else "Your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onRegister(name) },
                enabled = !isBusy && name.trim().length >= 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isPl) "Zarejestruj" else "Register", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PendingApprovalCard(
    isPl: Boolean,
    profile: OnlineProfile,
    isBusy: Boolean,
    onRefresh: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isPl) "Oczekiwanie na akceptację Admina" else "Waiting for Admin approval",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isPl) {
                    "Konto „${profile.displayName}” zostało utworzone (status: ${profile.status}). Poproś Admina o zatwierdzenie na playwithmy.alwaysdata.net/admin."
                } else {
                    "Account \"${profile.displayName}\" created (status: ${profile.status}). Ask Admin to approve you at playwithmy.alwaysdata.net/admin."
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "${if (isPl) "Twoje ID:" else "Your ID:"}  ${profile.userId}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            Button(
                onClick = onRefresh,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isPl) "Sprawdź status" else "Check status")
            }
        }
    }
}

@Composable
private fun ApprovedFriendsSection(
    isPl: Boolean,
    profile: OnlineProfile,
    friends: List<FriendDto>,
    avatarPaths: Map<String, String>,
    chatSummaries: Map<String, ChatPeerSummary>,
    incomingInvites: List<InviteDto>,
    outgoingInvite: InviteDto?,
    peerName: String,
    isBusy: Boolean,
    acceptingInviteId: String?,
    activeBgSyncEnabled: Boolean,
    onPickMyAvatar: () -> Unit,
    onToggleActiveBgSync: (Boolean) -> Unit,
    onOpenChat: (FriendDto) -> Unit,
    onAddFriend: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onSendInvite: (FriendDto) -> Unit,
    onAcceptInvite: (InviteDto) -> Unit,
    onDeclineInvite: (InviteDto) -> Unit
) {
    var friendIdInput by rememberSaveable { mutableStateOf("") }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // My ID & Avatar card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                UserAvatar(
                    displayName = profile.displayName,
                    avatarPath = avatarPaths[profile.userId.uppercase()],
                    size = 48.dp,
                    onClick = onPickMyAvatar
                )
                Column {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (isPl) "Kliknij awatar, aby zmienić zdjęcie" else "Tap avatar to change photo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = profile.userId,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    // Incoming invites (valid 2 min)
    for (invite in incomingInvites) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isPl) {
                        "${invite.fromDisplayName} zaprasza do wspólnej gry!"
                    } else {
                        "${invite.fromDisplayName} invites you to play!"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                val isAcceptingThis = acceptingInviteId == invite.inviteId
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onAcceptInvite(invite) },
                        enabled = acceptingInviteId == null,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isAcceptingThis) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPl) "Odbierz" else "Accept")
                        }
                    }
                    OutlinedButton(
                        onClick = { onDeclineInvite(invite) },
                        enabled = !isAcceptingThis,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPl) "Odrzuć" else "Decline")
                    }
                }
            }
        }
    }

    // Outgoing invite countdown (2 min)
    outgoingInvite?.let { out ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isPl) "Czekam aż $peerName odbierze…" else "Waiting for $peerName to accept…",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isPl) "Ważne jeszcze: ${out.remainingSeconds} s" else "Expires in: ${out.remainingSeconds}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Add friend by exact ID (no public search)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = friendIdInput,
            onValueChange = { if (it.length <= 12) friendIdInput = it.uppercase() },
            label = { Text(if (isPl) "Wpisz dokładne ID znajomego" else "Enter exact friend ID") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = {
                onAddFriend(friendIdInput)
                friendIdInput = ""
            },
            enabled = !isBusy && friendIdInput.trim().length >= 4,
            modifier = Modifier.height(54.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null)
        }
    }

    // WhatsApp-style Chats & Friends list
    Text(
        text = if (isPl) "Czaty i rodzina (${friends.size})" else "Chats & Family (${friends.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )

    if (friends.isEmpty()) {
        Text(
            text = if (isPl) {
                "Lista jest pusta. Wpisz powyżej 6-znakowe ID członka rodziny, żeby go dodać."
            } else {
                "Your list is empty. Enter a family member's 6-character ID above to add them."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        val sortedFriends = remember(friends, chatSummaries) {
            friends.sortedWith(
                compareByDescending<FriendDto> { chatSummaries[it.userId.uppercase()]?.lastTimestamp ?: 0L }
                    .thenBy { it.displayName.lowercase() }
            )
        }
        for (friend in sortedFriends) {
            val summary = chatSummaries[friend.userId.uppercase()]
            // Avoid double-counting messages that arrived via P2P before the server flag cleared
            val unreadTotal = maxOf(summary?.unreadCount ?: 0, friend.pendingMessages)
            val subtitleText = when {
                summary == null -> "ID: ${friend.userId}"
                summary.lastType == ChatMessageType.IMAGE -> if (isPl) "📷 Zdjęcie" else "📷 Photo"
                summary.lastType == ChatMessageType.VIDEO -> if (isPl) "🎬 Wideo" else "🎬 Video"
                summary.lastType == ChatMessageType.FILE -> if (isPl) "📎 Plik" else "📎 File"
                else -> summary.lastText
            }

            Card(
                onClick = { onOpenChat(friend) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        UserAvatar(
                            displayName = friend.displayName,
                            avatarPath = avatarPaths[friend.userId.uppercase()],
                            size = 46.dp,
                            online = friend.online
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = friend.displayName,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (summary != null) {
                                    Text(
                                        text = timeFmt.format(Date(summary.lastTimestamp)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (unreadTotal > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = unreadTotal.coerceAtMost(99).toString(),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { onSendInvite(friend) },
                            enabled = outgoingInvite == null && !isBusy,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPl) "Graj" else "Play")
                        }
                        IconButton(onClick = { onRemoveFriend(friend.userId) }) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    // Hybrid background sync toggle (WorkManager 15 min vs optional 1-min Foreground Service)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = if (isPl) "Tryb aktywny w tle (co 1 min)" else "Active background check (1 min)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isPl) {
                        "Lekki serwis w tle sprawdza co 1 min nowe wiadomości i zaproszenia (wyświetla cichą ikonę na pasku). Gdy wyłączony, działa oszczędny WorkManager (co 15 min)."
                    } else {
                        "Lightweight background service checks for messages & invites every 1 min (shows a silent icon). When off, battery-saving WorkManager runs every 15 min."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = activeBgSyncEnabled,
                onCheckedChange = onToggleActiveBgSync
            )
        }
    }
}

@Composable
private fun SharedP2pLobbySection(
    isPl: Boolean,
    peerName: String,
    micEnabled: Boolean,
    cameraEnabled: Boolean,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onDisconnect: () -> Unit,
    onLaunchGame: (PlayWithMyGame, OnlinePlayMode, OnlineDifficulty) -> Unit
) {
    var selectedDifficulty by rememberSaveable { mutableStateOf(OnlineDifficulty.MEDIUM) }
    var pendingLaunch by remember { mutableStateOf<Pair<PlayWithMyGame, OnlinePlayMode>?>(null) }

    fun requestLaunch(game: PlayWithMyGame, mode: OnlinePlayMode) {
        val needsDifficulty = game != PlayWithMyGame.DRAW &&
            game != PlayWithMyGame.JUMP &&
            mode != OnlinePlayMode.VS_FRIEND
        if (needsDifficulty) {
            pendingLaunch = game to mode
        } else {
            onLaunchGame(game, mode, selectedDifficulty)
        }
    }

    pendingLaunch?.let { (game, mode) ->
        AlertDialog(
            onDismissRequest = { pendingLaunch = null },
            title = {
                Text(
                    text = if (isPl) "Wybierz poziom trudności" else "Choose difficulty",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (diff in OnlineDifficulty.entries) {
                        val label = when (diff) {
                            OnlineDifficulty.EASY -> if (isPl) "Łatwy" else "Easy"
                            OnlineDifficulty.MEDIUM -> if (isPl) "Średni" else "Medium"
                            OnlineDifficulty.HARD -> if (isPl) "Trudny" else "Hard"
                            OnlineDifficulty.EXPERT -> if (isPl) "Ekspert" else "Expert"
                        }
                        FilledTonalButton(
                            onClick = {
                                selectedDifficulty = diff
                                pendingLaunch = null
                                onLaunchGame(game, mode, diff)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                OutlinedButton(onClick = { pendingLaunch = null }) {
                    Text(if (isPl) "Anuluj" else "Cancel")
                }
            }
        )
    }
    // Connected P2P banner + Mic / Camera / Disconnect controls
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF22C55E))
                )
                Text(
                    text = if (isPl) "Połączono P2P z: $peerName" else "Connected P2P with: $peerName",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = if (isPl) {
                    "Możecie teraz włączyć mikrofon lub kamerkę (bez udziału serwera), dogadać się i wybrać grę poniżej:"
                } else {
                    "You can turn on mic or camera (direct P2P) and pick a game together below:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onToggleMic, modifier = Modifier.weight(1f)) {
                    Icon(if (micEnabled) Icons.Default.Mic else Icons.Default.MicOff, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPl) "Mikrofon" else "Mic", maxLines = 1)
                }
                FilledTonalButton(onClick = onToggleCamera, modifier = Modifier.weight(1f)) {
                    Icon(if (cameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPl) "Kamerka" else "Camera", maxLines = 1)
                }
                OutlinedButton(onClick = onDisconnect) {
                    Icon(Icons.Default.CallEnd, contentDescription = null, tint = Color(0xFFDC2626))
                }
            }
        }
    }

    Text(
        text = if (isPl) "Poziom trudności:" else "Difficulty level:",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (diff in OnlineDifficulty.entries) {
            val label = when (diff) {
                OnlineDifficulty.EASY -> if (isPl) "Łatwy" else "Easy"
                OnlineDifficulty.MEDIUM -> if (isPl) "Średni" else "Medium"
                OnlineDifficulty.HARD -> if (isPl) "Trudny" else "Hard"
                OnlineDifficulty.EXPERT -> if (isPl) "Ekspert" else "Expert"
            }
            FilterChip(
                selected = selectedDifficulty == diff,
                onClick = { selectedDifficulty = diff },
                label = { Text(label, maxLines = 1) }
            )
        }
    }

    Text(
        text = if (isPl) "Wybierzcie wspólnie grę i tryb:" else "Pick a game & mode together:",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )

    // 2x2 grid of game tiles (matching the main Hub)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OnlineGameTileCard(
                title = "Sudoku",
                iconRes = R.drawable.ic_game_sudoku,
                primaryLabel = if (isPl) "Wspólnie" else "Co-op",
                onPrimary = { requestLaunch(PlayWithMyGame.SUDOKU, OnlinePlayMode.COOP) },
                modifier = Modifier.weight(1f)
            )
            OnlineGameTileCard(
                title = if (isPl) "Wykreślanki" else "Word Search",
                iconRes = R.drawable.ic_game_words,
                primaryLabel = if (isPl) "Wspólnie" else "Co-op",
                onPrimary = { requestLaunch(PlayWithMyGame.WORDS, OnlinePlayMode.COOP) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OnlineGameTileCard(
                title = if (isPl) "Czwórki" else "Connect Four",
                iconRes = R.drawable.ic_game_four,
                primaryLabel = "1 vs 1",
                onPrimary = { requestLaunch(PlayWithMyGame.FOUR, OnlinePlayMode.VS_FRIEND) },
                secondaryLabel = if (isPl) "Razem vs CPU" else "Team vs CPU",
                onSecondary = { requestLaunch(PlayWithMyGame.FOUR, OnlinePlayMode.USERS_VS_CPU) },
                modifier = Modifier.weight(1f)
            )
            OnlineGameTileCard(
                title = if (isPl) "Warcaby" else "Checkers",
                iconRes = R.drawable.ic_game_checkers,
                primaryLabel = "1 vs 1",
                onPrimary = { requestLaunch(PlayWithMyGame.CHECKERS, OnlinePlayMode.VS_FRIEND) },
                secondaryLabel = if (isPl) "Razem vs CPU" else "Team vs CPU",
                onSecondary = { requestLaunch(PlayWithMyGame.CHECKERS, OnlinePlayMode.USERS_VS_CPU) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OnlineGameTileCard(
                title = if (isPl) "Rysowanie" else "Drawing",
                iconRes = R.drawable.ic_game_draw,
                primaryLabel = if (isPl) "Wspólna tablica" else "Shared board",
                onPrimary = { requestLaunch(PlayWithMyGame.DRAW, OnlinePlayMode.COOP) },
                modifier = Modifier.weight(1f)
            )
            OnlineGameTileCard(
                title = if (isPl) "Słowa ze Słów" else "Words of Wonders",
                iconRes = R.drawable.ic_game_wow,
                primaryLabel = if (isPl) "Wspólnie" else "Co-op",
                onPrimary = { requestLaunch(PlayWithMyGame.WOW, OnlinePlayMode.COOP) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OnlineGameTileCard(
                title = if (isPl) "Kółko i Krzyżyk" else "Tic-Tac-Toe",
                iconRes = R.drawable.ic_game_tictactoe,
                primaryLabel = "1 vs 1",
                onPrimary = { requestLaunch(PlayWithMyGame.TICTACTOE, OnlinePlayMode.VS_FRIEND) },
                secondaryLabel = if (isPl) "Razem vs CPU" else "Team vs CPU",
                onSecondary = { requestLaunch(PlayWithMyGame.TICTACTOE, OnlinePlayMode.USERS_VS_CPU) },
                modifier = Modifier.weight(1f)
            )
            OnlineGameTileCard(
                title = if (isPl) "Statki" else "Battleship",
                iconRes = R.drawable.ic_game_battleship,
                primaryLabel = "1 vs 1",
                onPrimary = { requestLaunch(PlayWithMyGame.BATTLESHIP, OnlinePlayMode.VS_FRIEND) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OnlineGameTileCard(
                title = if (isPl) "Szachy" else "Chess",
                iconRes = R.drawable.ic_game_chess,
                primaryLabel = "1 vs 1",
                onPrimary = { requestLaunch(PlayWithMyGame.CHESS, OnlinePlayMode.VS_FRIEND) },
                secondaryLabel = if (isPl) "Razem vs CPU" else "Team vs CPU",
                onSecondary = { requestLaunch(PlayWithMyGame.CHESS, OnlinePlayMode.USERS_VS_CPU) },
                modifier = Modifier.weight(1f)
            )
            OnlineGameTileCard(
                title = if (isPl) "Skoczki" else "Jump Bros",
                iconRes = R.drawable.ic_game_jump,
                primaryLabel = if (isPl) "Co-op (2 graczy)" else "Co-op (2 players)",
                onPrimary = { requestLaunch(PlayWithMyGame.JUMP, OnlinePlayMode.COOP) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun OnlineGameTileCard(
    title: String,
    iconRes: Int,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = title,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            HorizontalDivider()
            Button(
                onClick = onPrimary,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(primaryLabel, maxLines = 1)
            }
            if (secondaryLabel != null && onSecondary != null) {
                FilledTonalButton(
                    onClick = onSecondary,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(secondaryLabel, maxLines = 1)
                }
            }
        }
    }
}
