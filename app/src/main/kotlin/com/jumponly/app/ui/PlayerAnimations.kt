package com.jumponly.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.jumponly.core.PlayerEntity
import com.jumponly.core.WeaponKind
import kotlin.math.abs
import kotlin.math.sin

/**
 * Animacje ruchu bohatera (punkt #5: „ruch" i czytelność stanu).
 *
 * Wszystko są to czyste funkcje/rozszerzenia `DrawScope`, żeby dało się je testować
 * i kompilować niezależnie od reszty ekranu gry.
 */

/** 1.0 = brak zniekształcenia; < 1 = ściśnięcie (lądowanie), > 1 = rozciągnięcie (skok). */
fun squashFactor(p: PlayerEntity): Float {
    if (p.bubbled) return 1f
    if (p.onGround) return 1f
    // kurz i „dobicie" po lądowaniu pochodzą z cząstek silnika (spawnParticles w JumpEngine)
    return when {
        p.vy < -12f -> 1.14f   // mocny skok w górę — wydłużenie
        p.vy < -4f -> 1.07f
        p.vy > 12f -> 1.10f    // szybki spadek — też lekkie wydłużenie
        else -> 1f
    }
}

/** Szerokość skorygowana o zniekształcenie (objętość „mniej więcej" zachowana). */
fun stretchWidth(p: PlayerEntity, baseWidthPx: Float): Float {
    val factor = squashFactor(p)
    return baseWidthPx * (1f / factor).coerceIn(0.88f, 1.18f)
}

/** Wysokość skorygowana o zniekształcenie. */
fun stretchHeight(p: PlayerEntity, baseHeightPx: Float): Float = baseHeightPx * squashFactor(p)

/** Faza kroku 0..1 — do przesuwania nóg i rąk. */
fun walkPhase(p: PlayerEntity): Float {
    val speed = abs(p.vx)
    if (p.onGround && speed > 0.3f) {
        val cadence = if (speed > 7f) 18f else 13f
        return (p.animTime * cadence) % 1f
    }
    return 0f
}

/** Pochylenie sylwetki przy biegu (stopnie; dodatnie = w stronę ruchu). */
fun leanDegrees(p: PlayerEntity): Float {
    if (!p.onGround) return 0f
    val speed = abs(p.vx)
    if (speed < 6.5f) return 0f
    val lean = ((speed - 6.5f) / 3f).coerceIn(0f, 1f) * 6f
    return if (p.facingRight) lean else -lean
}

/** Kurz przy lądowaniu — rysowany lokalnie, niezależnie od cząstek silnika. */
fun DrawScope.drawLandingPuff(cx: Float, feetY: Float, strength: Float, sizePx: Float) {
    if (strength <= 0f) return
    val alpha = (strength * 0.5f).coerceIn(0f, 0.5f)
    val spread = sizePx * (0.5f + strength)
    val color = Color(0xFFE2E8F0).copy(alpha = alpha)
    drawOval(
        color = color,
        topLeft = Offset(cx - spread * 0.5f, feetY - sizePx * 0.09f),
        size = Size(spread, sizePx * 0.18f)
    )
    drawOval(
        color = color.copy(alpha = alpha * 0.7f),
        topLeft = Offset(cx - spread * 0.8f, feetY - sizePx * 0.13f),
        size = Size(spread * 0.5f, sizePx * 0.12f)
    )
    drawOval(
        color = color.copy(alpha = alpha * 0.7f),
        topLeft = Offset(cx + spread * 0.3f, feetY - sizePx * 0.13f),
        size = Size(spread * 0.5f, sizePx * 0.12f)
    )
}

/** Mały znacznik broni nad głową — gracz od razu widzi, czym strzela. */
fun DrawScope.drawWeaponTag(weapon: WeaponKind, cx: Float, topY: Float, sizePx: Float, time: Float) {
    val (color, label) = when (weapon) {
        WeaponKind.FIRE -> Color(0xFFF97316) to "F"
        WeaponKind.SPREAD -> Color(0xFFA3E635) to "S"
        WeaponKind.LASER -> Color(0xFF67E8F9) to "L"
        WeaponKind.RAPID -> Color(0xFFF472B6) to "R"
    }
    val bob = sin(time * 4f) * sizePx * 0.04f
    val cy = topY - sizePx * 0.34f + bob
    val radius = sizePx * 0.155f
    drawCircle(color = Color(0xFF0F172A).copy(alpha = 0.55f), radius = radius, center = Offset(cx, cy))
    drawCircle(color = color, radius = radius, center = Offset(cx, cy), style = Stroke(width = sizePx * 0.045f))
    // prosty znacznik: krótki słupek pod literą
    drawLine(
        color = color,
        start = Offset(cx, cy + radius),
        end = Offset(cx, cy + radius + sizePx * 0.12f),
        strokeWidth = sizePx * 0.045f
    )
}

/** Strzałka „tu wejdziesz" nad gardzielą rury (tylko rury zdefiniowane w poziomie). */
fun DrawScope.drawPipeEntryHint(cx: Float, mouthY: Float, tile: Float, time: Float, bonus: Boolean) {
    val pulse = 0.55f + abs(sin(time * 3.2f)) * 0.45f
    val color = (if (bonus) Color(0xFF34D399) else Color(0xFFF87171)).copy(alpha = pulse)
    val w = tile * 0.34f
    val h = tile * 0.22f
    val top = mouthY - tile * (0.55f + pulse * 0.1f)
    val path = Path().apply {
        moveTo(cx - w, top)
        lineTo(cx + w, top)
        lineTo(cx, top + h)
        close()
    }
    drawPath(path, color)
}
