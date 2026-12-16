package com.drawonly.app.ui

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class DrawTool {
    PEN,
    LINE,
    FILL,
    TEXT,
    HIGHLIGHTER,
    ERASER
}

enum class LineAngleSnap(val stepDegrees: Int?) {
    FREE(null),
    DEG_90(90),
    DEG_45(45),
    DEG_30(30)
}

data class DrawPoint(
    val x: Float, // normalized 0f..1f
    val y: Float  // normalized 0f..1f
)

data class SnappedLineResult(
    val end: DrawPoint,
    val angleDegrees: Int,
    val snappedToVertex: Boolean = false
)

/**
 * Collects unique vertex points (start & end of every straight line, plus single-tap dots)
 * that can act as vector-editor magnetic snap targets.
 */
fun collectLineSnapVertices(strokes: List<DrawStroke>): List<DrawPoint> {
    val result = mutableListOf<DrawPoint>()
    fun addUnique(pt: DrawPoint) {
        if (result.none { abs(it.x - pt.x) < 1e-4f && abs(it.y - pt.y) < 1e-4f }) {
            result.add(pt)
        }
    }
    for (stroke in strokes) {
        if (stroke.points.isEmpty()) continue
        if (stroke.tool == DrawTool.LINE) {
            addUnique(stroke.points.first())
            addUnique(stroke.points.last())
        } else if (stroke.tool == DrawTool.PEN && stroke.points.size == 1) {
            addUnique(stroke.points.first())
        }
    }
    return result
}

/**
 * Finds the nearest candidate vertex within [snapRadiusPx] in pixel space.
 */
fun findNearestSnapVertex(
    raw: DrawPoint,
    candidates: List<DrawPoint>,
    canvasWidth: Float,
    canvasHeight: Float,
    snapRadiusPx: Float,
    exclude: DrawPoint? = null
): DrawPoint? {
    if (candidates.isEmpty() || snapRadiusPx <= 0f) return null
    val w = canvasWidth.coerceAtLeast(1f)
    val h = canvasHeight.coerceAtLeast(1f)
    val rx = raw.x * w
    val ry = raw.y * h
    var best: DrawPoint? = null
    var bestDist = snapRadiusPx.toDouble()
    for (c in candidates) {
        if (exclude != null && abs(c.x - exclude.x) < 1e-4f && abs(c.y - exclude.y) < 1e-4f) continue
        val dist = hypot(((c.x * w) - rx).toDouble(), ((c.y * h) - ry).toDouble())
        if (dist <= bestDist) {
            bestDist = dist
            best = c
        }
    }
    return best
}

/**
 * Computes the endpoint of a straight line from [start] toward [rawEnd] in normalized coordinates,
 * snapping to existing [snapVertices] when within [snapRadiusPx] (respecting [angleSnap] when active),
 * and otherwise snapping the visual angle in pixel space ([canvasWidth] x [canvasHeight]) to the nearest
 * multiple of [angleSnap.stepDegrees], while ray-clipping to canvas bounds so the angle is preserved.
 */
fun snapLineEndPoint(
    start: DrawPoint,
    rawEnd: DrawPoint,
    canvasWidth: Float,
    canvasHeight: Float,
    angleSnap: LineAngleSnap,
    snapVertices: List<DrawPoint> = emptyList(),
    snapRadiusPx: Float = 0f
): SnappedLineResult {
    val w = canvasWidth.coerceAtLeast(1f)
    val h = canvasHeight.coerceAtLeast(1f)

    // Check magnetic vertex snap first
    val candidate = findNearestSnapVertex(
        raw = rawEnd,
        candidates = snapVertices,
        canvasWidth = w,
        canvasHeight = h,
        snapRadiusPx = snapRadiusPx,
        exclude = start
    )
    if (candidate != null) {
        val cdx = (candidate.x - start.x) * w
        val cdy = (candidate.y - start.y) * h
        val cLen = hypot(cdx.toDouble(), cdy.toDouble())
        if (cLen >= 1e-4) {
            val candDeg = Math.toDegrees(atan2(-cdy.toDouble(), cdx.toDouble()))
            val normCandDeg = (((candDeg.roundToInt()) % 360) + 360) % 360
            val step = angleSnap.stepDegrees
            if (step == null) {
                return SnappedLineResult(end = candidate, angleDegrees = normCandDeg, snappedToVertex = true)
            }
            // When angle constraint is active, snap to the vertex if it aligns with an allowed angle multiple (within 4°)
            val nearestMultiple = (candDeg / step).roundToInt() * step.toDouble()
            if (abs(candDeg - nearestMultiple) <= 4.0) {
                val normStepDeg = (((nearestMultiple.roundToInt()) % 360) + 360) % 360
                return SnappedLineResult(end = candidate, angleDegrees = normStepDeg, snappedToVertex = true)
            }
        }
    }

    val sx = start.x.coerceIn(0f, 1f) * w
    val sy = start.y.coerceIn(0f, 1f) * h
    val rx = rawEnd.x.coerceIn(0f, 1f) * w
    val ry = rawEnd.y.coerceIn(0f, 1f) * h

    val dx = rx - sx
    val dy = ry - sy
    val len = hypot(dx.toDouble(), dy.toDouble())
    if (len < 1e-4) {
        return SnappedLineResult(end = start, angleDegrees = 0)
    }

    // Standard math angle in degrees: 0° = right, 90° = up (screen -y), 180° = left, 270° = down
    val rawMathDeg = Math.toDegrees(atan2(-dy.toDouble(), dx.toDouble()))
    val step = angleSnap.stepDegrees
    val finalMathDeg = if (step != null && step > 0) {
        (rawMathDeg / step).roundToInt() * step.toDouble()
    } else {
        rawMathDeg
    }

    val normalizedDeg = (((finalMathDeg.roundToInt()) % 360) + 360) % 360
    if (step == null) {
        return SnappedLineResult(
            end = DrawPoint((rx / w).coerceIn(0f, 1f), (ry / h).coerceIn(0f, 1f)),
            angleDegrees = normalizedDeg
        )
    }

    val rad = Math.toRadians(finalMathDeg)
    val ux = cos(rad)
    val uy = -sin(rad)

    // Clip length along the snapped ray to stay inside [0, w] x [0, h] without distorting the angle
    var maxT = len
    if (abs(ux) > 1e-9) {
        val tx = if (ux > 0) (w - sx) / ux else (0.0 - sx) / ux
        if (tx >= 0.0 && tx < maxT) maxT = tx
    }
    if (abs(uy) > 1e-9) {
        val ty = if (uy > 0) (h - sy) / uy else (0.0 - sy) / uy
        if (ty >= 0.0 && ty < maxT) maxT = ty
    }

    val ex = (sx + ux * maxT).toFloat().coerceIn(0f, w)
    val ey = (sy + uy * maxT).toFloat().coerceIn(0f, h)

    return SnappedLineResult(
        end = DrawPoint((ex / w).coerceIn(0f, 1f), (ey / h).coerceIn(0f, 1f)),
        angleDegrees = normalizedDeg
    )
}

/**
 * Converts a screen-space touch point ([screenX], [screenY]) inside a canvas of size
 * ([canvasWidth] x [canvasHeight]) under a centered [zoom] (>= 1f) and [panX]/[panY] translation
 * back into normalized canvas coordinates (0f..1f).
 */
fun screenToNormalizedCanvas(
    screenX: Float,
    screenY: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float,
    panX: Float,
    panY: Float
): DrawPoint {
    val w = canvasWidth.coerceAtLeast(1f)
    val h = canvasHeight.coerceAtLeast(1f)
    val z = zoom.coerceAtLeast(1f)
    val cx = w * 0.5f
    val cy = h * 0.5f
    val contentX = ((screenX - cx - panX) / z) + cx
    val contentY = ((screenY - cy - panY) / z) + cy
    return DrawPoint(
        x = (contentX / w).coerceIn(0f, 1f),
        y = (contentY / h).coerceIn(0f, 1f)
    )
}

/**
 * Clamps pan translation so the zoomed canvas stays within view bounds.
 */
fun clampCanvasPan(
    panX: Float,
    panY: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float
): Pair<Float, Float> {
    val z = zoom.coerceAtLeast(1f)
    val maxPanX = (canvasWidth.coerceAtLeast(0f) * (z - 1f)) * 0.5f
    val maxPanY = (canvasHeight.coerceAtLeast(0f) * (z - 1f)) * 0.5f
    return panX.coerceIn(-maxPanX, maxPanX) to panY.coerceIn(-maxPanY, maxPanY)
}

data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val tool: DrawTool = DrawTool.PEN,
    val colorArgb: Long = 0xFF0F172A,
    val widthRatio: Float = 0.012f, // relative to min(canvasW, canvasH)
    val points: List<DrawPoint> = emptyList(),
    val text: String = ""
) {
    fun toJson(): JSONObject {
        val pts = JSONArray()
        for (p in points) {
            pts.put(JSONArray().put(p.x.toDouble()).put(p.y.toDouble()))
        }
        return JSONObject()
            .put("id", id)
            .put("tool", tool.name)
            .put("color", colorArgb)
            .put("width", widthRatio.toDouble())
            .put("points", pts)
            .apply {
                if (text.isNotEmpty()) put("text", text)
            }
    }

    companion object {
        fun fromJson(obj: JSONObject): DrawStroke? {
            val id = obj.optString("id")
            if (id.isBlank()) return null
            val tool = runCatching { DrawTool.valueOf(obj.optString("tool", "PEN")) }
                .getOrDefault(DrawTool.PEN)
            val color = obj.optLong("color", 0xFF0F172A)
            val width = obj.optDouble("width", 0.012).toFloat().coerceIn(0.002f, 0.12f)
            val arr = obj.optJSONArray("points") ?: return null
            val points = ArrayList<DrawPoint>(arr.length())
            for (i in 0 until arr.length()) {
                val pair = arr.optJSONArray(i) ?: continue
                if (pair.length() >= 2) {
                    points.add(
                        DrawPoint(
                            x = pair.optDouble(0, 0.0).toFloat().coerceIn(0f, 1f),
                            y = pair.optDouble(1, 0.0).toFloat().coerceIn(0f, 1f)
                        )
                    )
                }
            }
            if (points.isEmpty()) return null
            val text = obj.optString("text", "")
            return DrawStroke(
                id = id,
                tool = tool,
                colorArgb = color,
                widthRatio = width,
                points = points,
                text = text
            )
        }
    }
}

private class DrawingPageState {
    val strokes = mutableListOf<DrawStroke>()
    val redoStack = mutableListOf<DrawStroke>()
}

class DrawingBoardController {
    private val _pages = mutableListOf(DrawingPageState())
    private var _currentPageIndex = 0

    private val currentPage: DrawingPageState
        get() = _pages[_currentPageIndex]

    val currentPageIndex: Int get() = _currentPageIndex
    val pageCount: Int get() = _pages.size

    val strokes: List<DrawStroke> get() = currentPage.strokes.toList()
    val allPagesStrokes: List<List<DrawStroke>> get() = _pages.map { it.strokes.toList() }
    val canUndo: Boolean get() = currentPage.strokes.isNotEmpty()
    val canRedo: Boolean get() = currentPage.redoStack.isNotEmpty()

    fun addStroke(stroke: DrawStroke) {
        if (stroke.points.isEmpty()) return
        if (currentPage.strokes.any { it.id == stroke.id }) return
        currentPage.strokes.add(stroke)
        currentPage.redoStack.clear()
    }

    fun undo(): DrawStroke? {
        if (currentPage.strokes.isEmpty()) return null
        val removed = currentPage.strokes.removeAt(currentPage.strokes.lastIndex)
        currentPage.redoStack.add(removed)
        return removed
    }

    fun undoById(strokeId: String): Boolean {
        val idx = currentPage.strokes.indexOfLast { it.id == strokeId }
        if (idx < 0) return false
        currentPage.strokes.removeAt(idx)
        return true
    }

    fun redo(): DrawStroke? {
        if (currentPage.redoStack.isEmpty()) return null
        val restored = currentPage.redoStack.removeAt(currentPage.redoStack.lastIndex)
        currentPage.strokes.add(restored)
        return restored
    }

    fun clear() {
        currentPage.strokes.clear()
        currentPage.redoStack.clear()
    }

    fun addNewPage(): Int {
        _pages.add(DrawingPageState())
        _currentPageIndex = _pages.lastIndex
        return _currentPageIndex
    }

    fun goToPage(index: Int): Boolean {
        if (index !in _pages.indices) return false
        _currentPageIndex = index
        return true
    }

    fun ensureAndGoToPage(index: Int) {
        if (index < 0) return
        while (_pages.size <= index) {
            _pages.add(DrawingPageState())
        }
        _currentPageIndex = index
    }

    fun previousPage(): Boolean = goToPage(_currentPageIndex - 1)

    fun nextPage(): Boolean = goToPage(_currentPageIndex + 1)
}

class DrawingViewModel : androidx.lifecycle.ViewModel() {
    val controller = DrawingBoardController()
}
