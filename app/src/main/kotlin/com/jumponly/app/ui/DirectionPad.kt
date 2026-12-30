package com.jumponly.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text

/**
 * Four FIXED direction buttons — an alternative to [VirtualJoystick] for people,
 * who prefer the classic layout: left, right, jump (up) and drop/pipe (down).
 *
 * The buttons do not move and have no dead zone — every touch is a single
 * unambiguous event, so control is predictable (and does not pollute the network in co-op).
 */
@Composable
fun DirectionPad(
    modifier: Modifier = Modifier,
    buttonSizeDp: Int = 62,
    onLeftChange: (Boolean) -> Unit,
    onRightChange: (Boolean) -> Unit,
    onUpChange: (Boolean) -> Unit,
    onDownChange: (Boolean) -> Unit,
    leftHeld: Boolean = false,
    rightHeld: Boolean = false,
    upHeld: Boolean = false,
    downHeld: Boolean = false
) {
    val size: Dp = buttonSizeDp.dp
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HoldButton(
            label = "▲",
            size = size,
            held = upHeld,
            accent = 0xFFEF4444,
            onHeldChange = onUpChange
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HoldButton(
                label = "◀",
                size = size,
                held = leftHeld,
                accent = 0xFF334155,
                onHeldChange = onLeftChange
            )
            HoldButton(
                label = "▶",
                size = size,
                held = rightHeld,
                accent = 0xFF334155,
                onHeldChange = onRightChange
            )
        }
        HoldButton(
            label = "▼",
            size = size,
            held = downHeld,
            accent = 0xFF334155,
            onHeldChange = onDownChange
        )
    }
}

/** A single button: holding the finger = pressed state (as in classic platformers). */
@Composable
private fun HoldButton(
    label: String,
    size: Dp,
    held: Boolean,
    accent: Long,
    onHeldChange: (Boolean) -> Unit
) {
    val base = Color(accent)
    val bg = if (held) base.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.38f)
    val borderColor = if (held) Color.White.copy(alpha = 0.9f) else base.copy(alpha = 0.85f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(2.dp, borderColor, RoundedCornerShape(14.dp))
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        onHeldChange(true)
                        try {
                            awaitRelease()
                        } finally {
                            onHeldChange(false)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
