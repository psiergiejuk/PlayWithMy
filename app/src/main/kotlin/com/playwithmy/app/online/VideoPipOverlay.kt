package com.playwithmy.app.online

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Hosts the active screen alongside a docked P2P call panel (top bar in portrait,
 * right-hand side panel in landscape) so the camera/mic panel never overlaps game UI.
 */
@Composable
fun DockedCallContainer(
    showCallPanel: Boolean,
    callPanel: @Composable (isSidePanel: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isSidePanel = maxWidth > maxHeight * 1.15f
        if (isSidePanel) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("docked_call_content")
                        .then(
                            if (showCallPanel) {
                                Modifier.consumeWindowInsets(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.End)
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    content()
                }
                if (showCallPanel) {
                    callPanel(true)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (showCallPanel) {
                    callPanel(false)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("docked_call_content")
                        .then(
                            if (showCallPanel) {
                                Modifier.consumeWindowInsets(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * Docked P2P Video/Audio panel embedded into the layout (top bar in portrait,
 * side panel in landscape) showing peer name, optional P2P video stream,
 * and quick toggles for Mic / Camera / Disconnect.
 */
@Composable
fun DockedCallPanel(
    peerName: String,
    eglBaseContext: EglBase.Context?,
    remoteVideoTrack: VideoTrack?,
    localVideoTrack: VideoTrack?,
    remoteCameraEnabled: Boolean = true,
    micEnabled: Boolean,
    cameraEnabled: Boolean,
    isSidePanel: Boolean = false,
    previewVideoPlaceholder: Boolean = false,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasRemoteVideo = remoteVideoTrack != null && remoteCameraEnabled
    val activeTrack = if (eglBaseContext == null) {
        null
    } else if (hasRemoteVideo) {
        remoteVideoTrack
    } else if (cameraEnabled) {
        localVideoTrack
    } else {
        null
    }
    val showVideoBox = (activeTrack != null && eglBaseContext != null) || (previewVideoPlaceholder && cameraEnabled)

    if (isSidePanel) {
        Surface(
            modifier = modifier
                .fillMaxHeight()
                .testTag("docked_call_panel"),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Row(modifier = Modifier.fillMaxHeight()) {
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
                            )
                        )
                        .width(if (showVideoBox) 120.dp else 72.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PeerStatusRow(peerName = peerName, modifier = Modifier.fillMaxWidth())

                    if (showVideoBox) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeTrack != null && eglBaseContext != null) {
                                WebRtcVideoView(
                                    videoTrack = activeTrack,
                                    eglBaseContext = eglBaseContext,
                                    mirror = activeTrack == localVideoTrack,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallControlButtons(
                                micEnabled = micEnabled,
                                cameraEnabled = cameraEnabled,
                                onToggleMic = onToggleMic,
                                onToggleCamera = onToggleCamera,
                                onDisconnect = onDisconnect,
                                buttonSizeDp = 32
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CallControlButtons(
                                micEnabled = micEnabled,
                                cameraEnabled = cameraEnabled,
                                onToggleMic = onToggleMic,
                                onToggleCamera = onToggleCamera,
                                onDisconnect = onDisconnect,
                                buttonSizeDp = 36
                            )
                        }
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("docked_call_panel"),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showVideoBox) {
                        Box(
                            modifier = Modifier
                                .width(96.dp)
                                .height(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeTrack != null && eglBaseContext != null) {
                                WebRtcVideoView(
                                    videoTrack = activeTrack,
                                    eglBaseContext = eglBaseContext,
                                    mirror = activeTrack == localVideoTrack,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    PeerStatusRow(
                        peerName = peerName,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallControlButtons(
                            micEnabled = micEnabled,
                            cameraEnabled = cameraEnabled,
                            onToggleMic = onToggleMic,
                            onToggleCamera = onToggleCamera,
                            onDisconnect = onDisconnect,
                            buttonSizeDp = 36
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun PeerStatusRow(
    peerName: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Color(0xFF22C55E))
        )
        Text(
            text = peerName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CallControlButtons(
    micEnabled: Boolean,
    cameraEnabled: Boolean,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onDisconnect: () -> Unit,
    buttonSizeDp: Int
) {
    val iconSize = (buttonSizeDp - 14).coerceAtLeast(16).dp
    IconButton(onClick = onToggleMic, modifier = Modifier.size(buttonSizeDp.dp)) {
        Icon(
            imageVector = if (micEnabled) Icons.Default.Mic else Icons.Default.MicOff,
            contentDescription = "Mic",
            modifier = Modifier.size(iconSize),
            tint = if (micEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    IconButton(onClick = onToggleCamera, modifier = Modifier.size(buttonSizeDp.dp)) {
        Icon(
            imageVector = if (cameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
            contentDescription = "Camera",
            modifier = Modifier.size(iconSize),
            tint = if (cameraEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    IconButton(onClick = onDisconnect, modifier = Modifier.size(buttonSizeDp.dp)) {
        Icon(
            imageVector = Icons.Default.CallEnd,
            contentDescription = "Disconnect",
            modifier = Modifier.size(iconSize),
            tint = Color(0xFFDC2626)
        )
    }
}

@Composable
private fun WebRtcVideoView(
    videoTrack: VideoTrack,
    eglBaseContext: EglBase.Context,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(renderer, videoTrack) {
        val currentRenderer = renderer
        if (currentRenderer != null) {
            runCatching { videoTrack.addSink(currentRenderer) }
        }
        onDispose {
            if (currentRenderer != null) {
                runCatching { videoTrack.removeSink(currentRenderer) }
                runCatching { currentRenderer.clearImage() }
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(mirror)
                setEnableHardwareScaler(true)
                setZOrderMediaOverlay(true)
                renderer = this
            }
        },
        update = { view ->
            view.setMirror(mirror)
            if (renderer !== view) {
                renderer = view
            }
        },
        onRelease = { view ->
            runCatching { videoTrack.removeSink(view) }
            runCatching { view.release() }
            if (renderer === view) {
                renderer = null
            }
        }
    )
}
