package com.jumponly.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Shared drawing helpers that give the game a consistent, professional look:
 * outlines, gradient shading, highlights, glow and depth.
 *
 * All functions are pure `DrawScope` extensions so they stay testable and
 * independent of the rest of the game screen.
 */

/** Outline width scaled to a tile — keeps strokes proportional at any zoom. */
fun outlineW(s: Float): Float = (s * 0.055f).coerceIn(1.5f, 4f)

/** Outline color: a dark, slightly warm neutral that reads on every theme. */
val OUTLINE: Color = Color(0xFF1A1410)

/**
 * A rounded rectangle with a dark outline and a vertical shading gradient
 * (lighter at the top, darker at the bottom) for a sense of volume.
 */
fun DrawScope.shadedRoundRect(
    color: Color,
    topLeft: Offset,
    size: Size,
    cornerRadius: CornerRadius,
    topLight: Color,
    bottomDark: Color,
    outline: Color = OUTLINE,
    outlineWidth: Float = outlineW(size.width.coerceAtLeast(size.height))
) {
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(topLight, bottomDark)),
        topLeft = topLeft,
        size = size,
        cornerRadius = cornerRadius
    )
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = size,
        cornerRadius = cornerRadius,
        style = Stroke(width = outlineWidth, color = outline)
    )
}

/**
 * A plain (non-rounded) rectangle with outline and vertical shading.
 */
fun DrawScope.shadedRect(
    color: Color,
    topLeft: Offset,
    size: Size,
    topLight: Color,
    bottomDark: Color,
    outline: Color = OUTLINE,
    outlineWidth: Float = outlineW(size.width.coerceAtLeast(size.height))
) {
    drawRect(brush = Brush.verticalGradient(listOf(topLight, bottomDark)), topLeft = topLeft, size = size)
    drawRect(color = color, topLeft = topLeft, size = size, style = Stroke(width = outlineWidth, color = outline))
}

/**
 * A filled oval with a vertical shading gradient and an outline.
 */
fun DrawScope.shadedOval(
    color: Color,
    topLeft: Offset,
    size: Size,
    topLight: Color,
    bottomDark: Color,
    outline: Color = OUTLINE,
    outlineWidth: Float = outlineW(size.width.coerceAtLeast(size.height))
) {
    drawOval(brush = Brush.verticalGradient(listOf(topLight, bottomDark)), topLeft = topLeft, size = size)
    drawOval(color = color, topLeft = topLeft, size = size, style = Stroke(width = outlineWidth, color = outline))
}

/**
 * A filled circle with a radial-ish shading (top-left highlight) and outline.
 */
fun DrawScope.shadedCircle(
    color: Color,
    center: Offset,
    radius: Float,
    highlight: Color,
    shadow: Color,
    outline: Color = OUTLINE,
    outlineWidth: Float = outlineW(radius * 2f)
) {
    drawCircle(brush = Brush.verticalGradient(listOf(highlight, shadow)), color = color, radius = radius, center = center)
    drawCircle(color = color, radius = radius, center = center, style = Stroke(width = outlineWidth, color = outline))
}

/**
 * Draws a soft additive glow disc behind an object — used for magic, fire,
 * stars and other luminous effects. `alpha` controls intensity.
 */
fun DrawScope.glowDisc(
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float
) {
    if (alpha <= 0f) return
    drawCircle(color = color.copy(alpha = alpha * 0.25f), radius = radius * 1.5f, center = center)
    drawCircle(color = color.copy(alpha = alpha * 0.45f), radius = radius * 1.1f, center = center)
    drawCircle(color = color.copy(alpha = alpha * 0.7f), radius = radius * 0.7f, center = center)
}

/**
 * A small specular highlight dot — gives glossy surfaces a "wet" sheen.
 */
fun DrawScope.highlightDot(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    alpha: Float = 0.7f
) {
    drawOval(
        color = Color.White.copy(alpha = alpha),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f)
    )
}

/**
 * Builds a 5-point star path centered at [cx], [cy] with outer [outer] and
 * inner [inner] radii, rotated by [rotationDeg].
 */
fun starPath(cx: Float, cy: Float, outer: Float, inner: Float, rotationDeg: Float = -20f): Path {
    val p = Path()
    val step = Math.PI / 5.0
    val rot = Math.toRadians(rotationDeg.toDouble())
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outer.toDouble() else inner.toDouble()
        val angle = rot + i * step
        val px = cx + (r * Math.cos(angle)).toFloat()
        val py = cy + (r * Math.sin(angle)).toFloat()
        if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    p.close()
    return p
}

/** Linear interpolation between two colors (both must be opaque). */
fun lerpColor(a: Color, b: Color, t: Float): Color {
    val t2 = t.coerceIn(0f, 1f)
    return Color(
        red = (a.red + (b.red - a.red) * t2).toFloat().coerceIn(0f, 1f),
        green = (a.green + (b.green - a.green) * t2).toFloat().coerceIn(0f, 1f),
        blue = (a.blue + (b.blue - a.blue) * t2).toFloat().coerceIn(0f, 1f),
        alpha = 1f
    )
}

/** Returns a lighter version of [color] (mix toward white). */
fun lighten(color: Color, amount: Float = 0.3f): Color = lerpColor(color, Color.White, amount)

/** Returns a darker version of [color] (mix toward black). */
fun darken(color: Color, amount: Float = 0.3f): Color = lerpColor(color, Color.Black, amount)

/** Draws a soft shadow ellipse beneath an object — ground contact shadow. */
fun DrawScope.contactShadow(
    cx: Float,
    feetY: Float,
    width: Float,
    alpha: Float = 0.25f
) {
    drawOval(
        color = Color(0xFF000000).copy(alpha = alpha),
        topLeft = Offset(cx - width * 0.5f, feetY - width * 0.06f),
        size = Size(width, width * 0.12f)
    )
}
