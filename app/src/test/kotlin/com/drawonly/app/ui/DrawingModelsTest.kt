package com.drawonly.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DrawingModelsTest {

    @Test
    fun strokeJsonRoundTripPreservesToolColorWidthAndPoints() {
        val original = DrawStroke(
            id = "s-1",
            tool = DrawTool.HIGHLIGHTER,
            colorArgb = 0xFFDC2626,
            widthRatio = 0.025f,
            points = listOf(DrawPoint(0.1f, 0.2f), DrawPoint(0.5f, 0.75f))
        )

        val parsed = DrawStroke.fromJson(original.toJson())
        assertNotNull(parsed)
        assertEquals("s-1", parsed!!.id)
        assertEquals(DrawTool.HIGHLIGHTER, parsed.tool)
        assertEquals(0xFFDC2626, parsed.colorArgb)
        assertEquals(0.025f, parsed.widthRatio, 0.0001f)
        assertEquals(2, parsed.points.size)
        assertEquals(0.5f, parsed.points[1].x, 0.0001f)
        assertEquals(0.75f, parsed.points[1].y, 0.0001f)
    }

    @Test
    fun controllerUndoRedoUndoByIdAndClearWorkCorrectly() {
        val ctrl = DrawingBoardController()
        assertFalse(ctrl.canUndo)
        assertFalse(ctrl.canRedo)

        val s1 = DrawStroke(id = "a", tool = DrawTool.PEN, points = listOf(DrawPoint(0.2f, 0.2f)))
        val s2 = DrawStroke(id = "b", tool = DrawTool.ERASER, points = listOf(DrawPoint(0.4f, 0.4f)))
        ctrl.addStroke(s1)
        ctrl.addStroke(s2)
        // Duplicate ID ignored
        ctrl.addStroke(s2)
        assertEquals(2, ctrl.strokes.size)
        assertTrue(ctrl.canUndo)

        val undone = ctrl.undo()
        assertEquals("b", undone?.id)
        assertEquals(1, ctrl.strokes.size)
        assertTrue(ctrl.canRedo)

        val redone = ctrl.redo()
        assertEquals("b", redone?.id)
        assertEquals(2, ctrl.strokes.size)
        assertFalse(ctrl.canRedo)

        assertTrue(ctrl.undoById("a"))
        assertEquals(1, ctrl.strokes.size)
        assertEquals("b", ctrl.strokes[0].id)

        ctrl.clear()
        assertTrue(ctrl.strokes.isEmpty())
        assertFalse(ctrl.canUndo)
        assertNull(ctrl.undo())
    }
}
