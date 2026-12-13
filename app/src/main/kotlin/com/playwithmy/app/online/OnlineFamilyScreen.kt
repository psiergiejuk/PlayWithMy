package com.playwithmy.app.online

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playwithmy.app.R
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.ui.PlayWithMyGame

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
    val p2pState by viewModel.p2pManager.connectionState.collectAsStateWithLifecycle()
    val micEnabled by viewModel.p2pManager.micEnabled.collectAsStateWithLifecycle()
    val cameraEnabled by viewModel.p2pManager.cameraEnabled.collectAsStateWithLifecycle()

    LaunchedEffect(profile.authToken) {
        if (profile.isRegistered) {
            viewModel.ensureConnected()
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
                            onLaunchGame = { game, mode -> viewModel.launchOnlineGame(game, mode) }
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

                    // 4) Approved -> Friends list + 2-min Invites!
                    else -> {
                        ApprovedFriendsSection(
                            isPl = isPl,
                            profile = profile,
                            friends = friends,
                            incomingInvites = incomingInvites,
                            outgoingInvite = outgoingInvite,
                            peerName = peerName,
                            isBusy = isBusy,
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
    incomingInvites: List<InviteDto>,
    outgoingInvite: InviteDto?,
    peerName: String,
    isBusy: Boolean,
    onAddFriend: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onSendInvite: (FriendDto) -> Unit,
    onAcceptInvite: (InviteDto) -> Unit,
    onDeclineInvite: (InviteDto) -> Unit
) {
    var friendIdInput by rememberSaveable { mutableStateOf("") }

    // My ID card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = if (isPl) "Podaj to ID rodzinie, aby Cię dodała:" else "Share this ID with family:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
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
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onAcceptInvite(invite) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPl) "Odbierz" else "Accept")
                    }
                    OutlinedButton(
                        onClick = { onDeclineInvite(invite) },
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

    // Friends list
    Text(
        text = if (isPl) "Rodzina i znajomi (${friends.size})" else "Family & Friends (${friends.size})",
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
        for (friend in friends) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (friend.online) Color(0xFF22C55E) else Color(0xFF94A3B8))
                        )
                        Column {
                            Text(friend.displayName, fontWeight = FontWeight.Bold)
                            Text(
                                text = "ID: ${friend.userId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = { onSendInvite(friend) },
                            enabled = outgoingInvite == null && !isBusy,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPl) "Zaproś" else "Invite")
                        }
                        IconButton(onClick = { onRemoveFriend(friend.userId) }) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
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
    onLaunchGame: (PlayWithMyGame, OnlinePlayMode) -> Unit
) {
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
        text = if (isPl) "Wybierzcie wspólnie grę i tryb:" else "Pick a game & mode together:",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )

    // Four
    OnlineGameChoiceCard(
        title = if (isPl) "Czwórki (Connect Four)" else "Connect Four",
        iconRes = R.drawable.ic_game_four,
        primaryLabel = if (isPl) "1 vs 1" else "1 vs 1",
        onPrimary = { onLaunchGame(PlayWithMyGame.FOUR, OnlinePlayMode.VS_FRIEND) },
        secondaryLabel = if (isPl) "Wspólnie vs CPU" else "Team vs CPU",
        onSecondary = { onLaunchGame(PlayWithMyGame.FOUR, OnlinePlayMode.USERS_VS_CPU) }
    )

    // Checkers
    OnlineGameChoiceCard(
        title = if (isPl) "Warcaby (Checkers)" else "Checkers",
        iconRes = R.drawable.ic_game_checkers,
        primaryLabel = if (isPl) "1 vs 1" else "1 vs 1",
        onPrimary = { onLaunchGame(PlayWithMyGame.CHECKERS, OnlinePlayMode.VS_FRIEND) },
        secondaryLabel = if (isPl) "Wspólnie vs CPU" else "Team vs CPU",
        onSecondary = { onLaunchGame(PlayWithMyGame.CHECKERS, OnlinePlayMode.USERS_VS_CPU) }
    )

    // Sudoku Co-op
    OnlineGameChoiceCard(
        title = "Sudoku",
        iconRes = R.drawable.ic_game_sudoku,
        primaryLabel = if (isPl) "Wspólnie (Co-op)" else "Play Co-op",
        onPrimary = { onLaunchGame(PlayWithMyGame.SUDOKU, OnlinePlayMode.COOP) }
    )

    // Words Co-op
    OnlineGameChoiceCard(
        title = if (isPl) "Wykreślanki (Word Search)" else "Word Search",
        iconRes = R.drawable.ic_game_words,
        primaryLabel = if (isPl) "Wspólnie (Co-op)" else "Play Co-op",
        onPrimary = { onLaunchGame(PlayWithMyGame.WORDS, OnlinePlayMode.COOP) }
    )
}

@Composable
private fun OnlineGameChoiceCard(
    title: String,
    iconRes: Int,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPrimary,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(primaryLabel, maxLines = 1)
                }
                if (secondaryLabel != null && onSecondary != null) {
                    FilledTonalButton(
                        onClick = onSecondary,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(secondaryLabel, maxLines = 1)
                    }
                }
            }
        }
    }
}
