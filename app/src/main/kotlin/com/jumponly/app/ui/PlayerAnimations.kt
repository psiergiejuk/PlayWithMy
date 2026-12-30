package com.jumponly.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.jumponly.core.PlayerEntity
import com.jumponly.core.WeaponKind
import kotlin.math.abs
import kotlin.math.sin

/**
 * Hero movement animations (point #5: "motion" and state readability).
 *
 * All of this is pure functions/`DrawScope` extensions, so they can be tested
 * and compiled independently of the rest of the game screen.
 */

/** 1.0 = no distortion; < 1 = squash (landing), > 1 = stretch (jump). */
fun squashFactor(p: PlayerEntity): Float {
    if (p.bubbled) return 1f
    if (p.onGround) return 1f
    // landing dust and "thump" come from engine particles (spawnParticles in JumpEngine)
    return when {
        p.vy < -12f -> 1.14f   // mocny skok w górę — wydłużenie
        p.vy < -4f -> 1.07f
        p.vy > 12f -> 1.10f    // szybki spadek — też lekkie wydłużenie
        else -> 1f
    }
}

/** Width corrected by distortion (volume "roughly" preserved). */
fun stretchWidth(p: PlayerEntity, baseWidthPx: Float): Float {
    val factor = squashFactor(p)
    return baseWidthPx * (1f / factor).coerceIn(0.88f, 1.18f)
}

/** Height corrected by distortion. */
fun stretchHeight(p: PlayerEntity, baseHeightPx: Float): Float = baseHeightPx * squashFactor(p)

/** Walk phase 0..1 — for moving legs and arms. */
fun walkPhase(p: PlayerEntity): Float {
    val speed = abs(p.vx)
    if (p.onGround && speed > 0.3f) {
        val cadence = if (speed > 7f) 18f else 13f
        return (p.animTime * cadence) % 1f
    }
    return 0f
}

/** Lean of the silhouette while running (degrees; positive = toward the direction of motion). */
fun leanDegrees(p: PlayerEntity): Float {
    if (!p.onGround) return 0f
    val speed = abs(p.vx)
    if (speed < 6.5f) return 0f
    val lean = ((speed - 6.5f) / 3f).coerceIn(0f, 1f) * 6f
    return if (p.facingRight) lean else -lean
}

/** Landing dust — drawn locally, independent of engine particles. */
fun DrawScope.drawLandingPuff(cx: Float, feetY: Float, strength: Float, sizePx: Float) {
    if (strength <= 0f) return
    val alpha = (strength * 0.5f).coerceIn(0f, 0.5f)
    val spread = sizePx * (0.5f + strength)
    val color = Color(0xFFE2E8F0).copy(alpha = alpha)
    // Main puff
    drawOval(
        color = color,
        topLeft = Offset(cx - spread * 0.5f, feetY - sizePx * 0.09f),
        size = Size(spread, sizePx * 0.18f)
    )
    // Left puff
    drawOval(
        color = color.copy(alpha = alpha * 0.7f),
        topLeft = Offset(cx - spread * 0.8f, feetY - sizePx * 0.13f),
        size = Size(spread * 0.5f, sizePx * 0.12f)
    )
    // Right puff
    drawOval(
        color = color.copy(alpha = alpha * 0.7f),
        topLeft = Offset(cx + spread * 0.3f, feetY - sizePx * 0.13f),
        size = Size(spread * 0.5f, sizePx * 0.12f)
    )
    // Outer wisps
    drawOval(
        color = color.copy(alpha = alpha * 0.35f),
        topLeft = Offset(cx - spread * 0.9f, feetY - sizePx * 0.05f),
        size = Size(spread * 0.8f, sizePx * 0.10f)
    )
}

/** Small weapon marker above the head — the player immediately sees what they are shooting with. */
fun DrawScope.drawWeaponTag(weapon: WeaponKind, cx: Float, topY: Float, sizePx: Float, time: Float) {
    val (color, label) = when (weapon) {
        WeaponKind.FIRE -> Color(0xFFF97316) to "F"
        WeaponKind.SPREAD -> Color(0xFFA3E635) to "S"
        WeaponKind.LASER -> Color(0xFF67E8F9) to "L"
        WeaponKind.RAPID -> Color(0xFFF472B6) to "R"
        WeaponKind.MEGA -> Color(0xFFFBBF24) to "M"
    }
    val bob = sin(time * 4f) * sizePx * 0.04f
    val cy = topY - sizePx * 0.34f + bob
    val radius = sizePx * 0.155f
    // Glow
    glowDisc(Offset(cx, cy), radius * 1.3f, color, 0.25f)
    // Dark backing
    drawCircle(color = Color(0xFF0F172A).copy(alpha = 0.55f), radius = radius, center = Offset(cx, cy))
    // Outlined ring
    drawCircle(color = color, radius = radius, center = Offset(cx, cy), style = Stroke(width = sizePx * 0.045f))
    // Specular
    highlightDot(cx - radius * 0.3f, cy - radius * 0.3f, radius * 0.2f, radius * 0.15f, 0.5f)
    // Simple marker: a short bar under the letter
    drawLine(
        color = color,
        start = Offset(cx, cy + radius),
        end = Offset(cx, cy + radius + sizePx * 0.12f),
        strokeWidth = sizePx * 0.045f
    )
}
