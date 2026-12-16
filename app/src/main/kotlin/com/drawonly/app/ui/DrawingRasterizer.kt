package com.drawonly.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders drawing strokes (including flood-fill [DrawTool.FILL]) onto a transparent ARGB_8888
 * bitmap so the notebook grid can be drawn underneath and both on-screen Canvas and PNG/PDF
 * exporters produce identical filled results.
 */
object DrawingRasterizer {

    const val DEFAULT_FILL_TOLERANCE = 48

    fun renderStrokesToBitmap(
        widthPx: Int,
        heightPx: Int,
        strokes: List<DrawStroke>
    ): Bitmap {
        val w = widthPx.coerceAtLeast(1)
        val h = heightPx.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val width = w.toFloat()
        val height = h.toFloat()
        val baseDim = min(width, height)

        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue

            if (stroke.tool == DrawTool.FILL) {
                val p = stroke.points[0]
                val sx = (p.x * (w - 1)).roundToInt().coerceIn(0, w - 1)
                val sy = (p.y * (h - 1)).roundToInt().coerceIn(0, h - 1)
                val fillColor = stroke.colorArgb.toInt()
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                if (floodFillPixels(pixels, w, h, sx, sy, fillColor, DEFAULT_FILL_TOLERANCE)) {
                    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
                }
                continue
            }

            drawVectorStroke(canvas, width, height, baseDim, stroke, eraserClearsAlpha = true)
        }
        return bitmap
    }

    internal fun drawVectorStroke(
        canvas: Canvas,
        width: Float,
        height: Float,
        baseDim: Float,
        stroke: DrawStroke,
        eraserClearsAlpha: Boolean,
        paperColorInt: Int = 0xFFFFFEFA.toInt()
    ) {
        if (stroke.points.isEmpty()) return
        val baseColor = stroke.colorArgb.toInt()

        if (stroke.tool == DrawTool.TEXT) {
            if (stroke.text.isBlank()) return
            val p = stroke.points[0]
            val textSizePx = (stroke.widthRatio * baseDim * 3.2f)
                .coerceIn(baseDim * 0.025f, baseDim * 0.14f)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = baseColor
                textSize = textSizePx
                style = Paint.Style.FILL
            }
            val startX = p.x * width
            var lineY = p.y * height
            val lineStep = textSizePx * 1.25f
            for (line in stroke.text.split("\n")) {
                canvas.drawText(line, startX, lineY, textPaint)
                lineY += lineStep
            }
            return
        }

        val strokePx = (stroke.widthRatio * baseDim).coerceAtLeast(2f)
        val isEraser = stroke.tool == DrawTool.ERASER
        val paintColor = when (stroke.tool) {
            DrawTool.ERASER -> if (eraserClearsAlpha) Color.TRANSPARENT else paperColorInt
            DrawTool.HIGHLIGHTER -> Color.argb(
                (255 * 0.34f).roundToInt(),
                Color.red(baseColor),
                Color.green(baseColor),
                Color.blue(baseColor)
            )
            DrawTool.PEN, DrawTool.LINE, DrawTool.TEXT, DrawTool.FILL -> baseColor
        }

        val clearMode = if (isEraser && eraserClearsAlpha) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null

        if (stroke.points.size == 1) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = paintColor
                style = Paint.Style.FILL
                xfermode = clearMode
            }
            val p = stroke.points[0]
            canvas.drawCircle(p.x * width, p.y * height, strokePx / 2f, dotPaint)
            return
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paintColor
            strokeWidth = strokePx
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            xfermode = clearMode
        }

        if (stroke.tool == DrawTool.LINE || stroke.points.size == 2) {
            val a = stroke.points.first()
            val b = stroke.points.last()
            canvas.drawLine(a.x * width, a.y * height, b.x * width, b.y * height, strokePaint)
            return
        }

        val path = Path().apply {
            val first = stroke.points[0]
            moveTo(first.x * width, first.y * height)
            for (i in 1 until stroke.points.size) {
                val prev = stroke.points[i - 1]
                val curr = stroke.points[i]
                val midX = (prev.x + curr.x) * 0.5f * width
                val midY = (prev.y + curr.y) * 0.5f * height
                quadTo(prev.x * width, prev.y * height, midX, midY)
            }
            val last = stroke.points.last()
            lineTo(last.x * width, last.y * height)
        }
        canvas.drawPath(path, strokePaint)
    }

    /**
     * Non-recursive scanline flood fill operating directly on an ARGB [pixels] buffer.
     * Returns true if at least one pixel was modified.
     */
    fun floodFillPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        startX: Int,
        startY: Int,
        fillColor: Int,
        tolerance: Int = DEFAULT_FILL_TOLERANCE
    ): Boolean {
        if (width <= 0 || height <= 0) return false
        if (startX !in 0 until width || startY !in 0 until height) return false

        val total = width * height
        if (pixels.size < total) return false

        val targetColor = pixels[startY * width + startX]
        if (targetColor == fillColor) return false

        val tA = (targetColor ushr 24) and 0xFF
        val tR = (targetColor ushr 16) and 0xFF
        val tG = (targetColor ushr 8) and 0xFF
        val tB = targetColor and 0xFF

        fun matches(c: Int): Boolean {
            if (c == targetColor) return true
            val a = (c ushr 24) and 0xFF
            if (tA == 0 && a == 0) return true
            if (abs(a - tA) > tolerance) return false
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            return abs(r - tR) <= tolerance &&
                abs(g - tG) <= tolerance &&
                abs(b - tB) <= tolerance
        }

        val visited = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        val startIdx = startY * width + startX
        visited[startIdx] = true
        queue[tail++] = startIdx

        while (head < tail) {
            val idx = queue[head++]
            val y = idx / width
            val x = idx - y * width

            var left = x
            while (left > 0) {
                val leftIdx = y * width + (left - 1)
                if (visited[leftIdx] || !matches(pixels[leftIdx])) break
                left--
                visited[leftIdx] = true
            }

            var right = x
            while (right < width - 1) {
                val rightIdx = y * width + (right + 1)
                if (visited[rightIdx] || !matches(pixels[rightIdx])) break
                right++
                visited[rightIdx] = true
            }

            val rowOffset = y * width
            for (px in left..right) {
                pixels[rowOffset + px] = fillColor
            }

            // Enqueue matching spans in the row above and below
            if (y > 0) {
                val upOffset = (y - 1) * width
                var inSpan = false
                for (px in left..right) {
                    val upIdx = upOffset + px
                    if (!visited[upIdx] && matches(pixels[upIdx])) {
                        if (!inSpan) {
                            visited[upIdx] = true
                            queue[tail++] = upIdx
                            inSpan = true
                        }
                    } else {
                        inSpan = false
                    }
                }
            }
            if (y < height - 1) {
                val downOffset = (y + 1) * width
                var inSpan = false
                for (px in left..right) {
                    val downIdx = downOffset + px
                    if (!visited[downIdx] && matches(pixels[downIdx])) {
                        if (!inSpan) {
                            visited[downIdx] = true
                            queue[tail++] = downIdx
                            inSpan = true
                        }
                    } else {
                        inSpan = false
                    }
                }
            }
        }
        return true
    }
}
