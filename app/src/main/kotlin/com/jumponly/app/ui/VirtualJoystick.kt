package com.jumponly.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/**
 * Virtual stick (like in PUBG): a round base + knob that you drag with a finger.
 *
 * - The output vector is normalized: `x`/`y` in the range -1..1, where 1 = maximum deflection.
 * - The base "follows" the finger when you drag beyond the radius (like in PUBG), and returns on release.
 * - A dead zone in the middle, so an accidental finger jitter does not move the player.
 * - Supports multi-touch independently of the action buttons (each has its own `pointerInput`).
 *
 * NOTE: the stick itself knows nothing about the game — [onVectorChange] gets the raw vector,
 * and mapping to `PlayerInput` (left/right/run/down) is done by `GameScreen`.
 */
@Composable
fun VirtualJoystick(
    modifier: Modifier = Modifier,
    sizeDp: Dp = 190.dp,
    knobDp: Dp = 78.dp,
    deadZone: Float = 0.12f,
    accent: Color = Color(0xFF38BDF8),
    onVectorChange: (x: Float, y: Float) -> Unit
) {
    val currentOnVector by rememberUpdatedState(onVectorChange)
    var baseOffset by remember { mutableStateOf(Offset.Zero) }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(sizeDp)
            .pointerInput(Unit) {
                val knobRadiusPx = knobDp.toPx() / 2f
                val travelPx = (size.width / 2f) - knobRadiusPx
                val maxBaseShift = size.width * 0.22f

                awaitPointerEventScope {
                    var tracked: androidx.compose.ui.input.pointer.PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) {
                            if (active) {
                                active = false
                                knobOffset = Offset.Zero
                                baseOffset = Offset.Zero
                                currentOnVector(0f, 0f)
                            }
                            tracked = null
                            continue
                        }

                        val change = pressedChanges.firstOrNull { it.id == tracked }
                            ?: pressedChanges.first().also { tracked = it.id }

                        val baseCenter = Offset(size.width / 2f, size.height / 2f) + baseOffset
                        var delta = change.position - baseCenter
                        val distance = hypot(delta.x, delta.y)
                        if (distance > travelPx && distance > 0f) {
                            // The base moves toward the finger — so the finger "does not escape" the knob.
                            val overflow = distance - travelPx
                            val shift = Offset(delta.x / distance * overflow, delta.y / distance * overflow)
                            baseOffset = (baseOffset + shift / 2f).let { next ->
                                val len = hypot(next.x, next.y)
                                if (len > maxBaseShift) Offset(next.x / len * maxBaseShift, next.y / len * maxBaseShift) else next
                            }
                            delta = change.position - (Offset(size.width / 2f, size.height / 2f) + baseOffset)
                        }

                        val normalized = if (travelPx > 0f) {
                            val nx = (delta.x / travelPx).coerceIn(-1f, 1f)
                            val ny = (delta.y / travelPx).coerceIn(-1f, 1f)
                            val magnitude = hypot(nx, ny)
                            if (magnitude > 1f) Offset(nx / magnitude, ny / magnitude) else Offset(nx, ny)
                        } else {
                            Offset.Zero
                        }

                        knobOffset = normalized * travelPx
                        active = true
                        change.consume()

                        val outX = if (kotlin.math.abs(normalized.x) < deadZone) 0f else normalized.x
                        val outY = if (kotlin.math.abs(normalized.y) < deadZone) 0f else normalized.y
                        currentOnVector(outX, outY)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = size.minDimension / 2f
            val knobRadius = knobDp.toPx() / 2f
            val center = Offset(size.width / 2f, size.height / 2f) + baseOffset

            drawCircle(color = Color.Black.copy(alpha = 0.30f), radius = baseRadius, center = center)
            drawCircle(
                color = Color.White.copy(alpha = if (active) 0.45f else 0.26f),
                radius = baseRadius - 1.5.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            // a subtle deflection-range ring
            drawCircle(
                color = accent.copy(alpha = if (active) 0.28f else 0.14f),
                radius = baseRadius - knobRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // direction markers
            val tick = baseRadius * 0.13f
            val tickColor = Color.White.copy(alpha = 0.22f)
            drawCircle(tickColor, radius = tick, center = center + Offset(0f, -(baseRadius - tick * 1.8f)))
            drawCircle(tickColor, radius = tick, center = center + Offset(0f, baseRadius - tick * 1.8f))
            drawCircle(tickColor, radius = tick, center = center + Offset(-(baseRadius - tick * 1.8f), 0f))
            drawCircle(tickColor, radius = tick, center = center + Offset(baseRadius - tick * 1.8f, 0f))

            val knobCenter = center + knobOffset
            drawCircle(color = Color(0xFF0F172A).copy(alpha = 0.55f), radius = knobRadius, center = knobCenter)
            drawCircle(
                color = Color.White.copy(alpha = if (active) 0.85f else 0.55f),
                radius = knobRadius,
                center = knobCenter,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = if (active) 0.55f else 0.3f),
                radius = knobRadius * 0.42f,
                center = knobCenter
            )
        }
    }
}
