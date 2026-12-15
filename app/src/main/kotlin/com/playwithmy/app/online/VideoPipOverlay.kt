package com.playwithmy.app.online

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Compact, fixed PiP overlay anchored in the top-right corner showing peer name,
 * optional P2P video stream, and quick toggles for Mic / Camera / Disconnect.
 */
@Composable
fun VideoPipOverlay(
    peerName: String,
    eglBaseContext: EglBase.Context,
    remoteVideoTrack: VideoTrack?,
    localVideoTrack: VideoTrack?,
    remoteCameraEnabled: Boolean = true,
    micEnabled: Boolean,
    cameraEnabled: Boolean,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasRemoteVideo = remoteVideoTrack != null && remoteCameraEnabled
    val activeTrack = if (hasRemoteVideo) remoteVideoTrack else if (cameraEnabled) localVideoTrack else null

    Surface(
        modifier = modifier
            .width(if (activeTrack != null) 108.dp else 130.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
        shadowElevation = 5.dp
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF22C55E))
                )
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeTrack != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                ) {
                    WebRtcVideoView(
                        videoTrack = activeTrack,
                        eglBaseContext = eglBaseContext,
                        mirror = activeTrack == localVideoTrack,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = onToggleMic, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (micEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Mic",
                        modifier = Modifier.size(16.dp),
                        tint = if (micEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggleCamera, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (cameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        contentDescription = "Camera",
                        modifier = Modifier.size(16.dp),
                        tint = if (cameraEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDisconnect, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "Disconnect",
                        modifier = Modifier.size(16.dp),
                        tint = Color(0xFFDC2626)
                    )
                }
            }
        }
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
