package com.drawonly.app.ui

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class DrawTool {
    PEN,
    HIGHLIGHTER,
    ERASER
}

data class DrawPoint(
    val x: Float, // normalized 0f..1f
    val y: Float  // normalized 0f..1f
)

data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val tool: DrawTool = DrawTool.PEN,
    val colorArgb: Long = 0xFF0F172A,
    val widthRatio: Float = 0.012f, // relative to min(canvasW, canvasH)
    val points: List<DrawPoint> = emptyList()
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
            return DrawStroke(id = id, tool = tool, colorArgb = color, widthRatio = width, points = points)
        }
    }
}

class DrawingBoardController {
    private val _strokes = mutableListOf<DrawStroke>()
    private val _redoStack = mutableListOf<DrawStroke>()

    val strokes: List<DrawStroke> get() = _strokes.toList()
    val canUndo: Boolean get() = _strokes.isNotEmpty()
    val canRedo: Boolean get() = _redoStack.isNotEmpty()

    fun addStroke(stroke: DrawStroke) {
        if (stroke.points.isEmpty()) return
        if (_strokes.any { it.id == stroke.id }) return
        _strokes.add(stroke)
        _redoStack.clear()
    }

    fun undo(): DrawStroke? {
        if (_strokes.isEmpty()) return null
        val removed = _strokes.removeAt(_strokes.lastIndex)
        _redoStack.add(removed)
        return removed
    }

    fun undoById(strokeId: String): Boolean {
        val idx = _strokes.indexOfLast { it.id == strokeId }
        if (idx < 0) return false
        _strokes.removeAt(idx)
        return true
    }

    fun redo(): DrawStroke? {
        if (_redoStack.isEmpty()) return null
        val restored = _redoStack.removeAt(_redoStack.lastIndex)
        _strokes.add(restored)
        return restored
    }

    fun clear() {
        _strokes.clear()
        _redoStack.clear()
    }
}
