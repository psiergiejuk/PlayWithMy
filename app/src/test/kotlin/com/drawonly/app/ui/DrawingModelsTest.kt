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

    @Test
    fun invalidJsonAndOutOfBoundsValuesAreHandledSafely() {
        assertNull(DrawStroke.fromJson(org.json.JSONObject()))
        assertNull(DrawStroke.fromJson(org.json.JSONObject().put("id", "x").put("points", org.json.JSONArray())))

        val clampedObj = org.json.JSONObject()
            .put("id", "clamped")
            .put("tool", "UNKNOWN_TOOL")
            .put("color", 0xFF000000)
            .put("width", 9.0)
            .put("points", org.json.JSONArray().put(org.json.JSONArray().put(-0.5).put(2.5)))

        val parsed = DrawStroke.fromJson(clampedObj)
        assertNotNull(parsed)
        assertEquals(DrawTool.PEN, parsed!!.tool)
        assertEquals(0.12f, parsed.widthRatio, 0.0001f)
        assertEquals(0f, parsed.points[0].x, 0.0001f)
        assertEquals(1f, parsed.points[0].y, 0.0001f)

        val ctrl = DrawingBoardController()
        ctrl.addStroke(DrawStroke(id = "empty", points = emptyList()))
        assertTrue(ctrl.strokes.isEmpty())
        assertFalse(ctrl.undoById("nonexistent"))

        ctrl.addStroke(DrawStroke(id = "s1", points = listOf(DrawPoint(0.1f, 0.1f))))
        ctrl.undo()
        assertTrue(ctrl.canRedo)
        // Adding a new stroke clears redo stack
        ctrl.addStroke(DrawStroke(id = "s2", points = listOf(DrawPoint(0.2f, 0.2f))))
        assertFalse(ctrl.canRedo)
    }

    @Test
    fun lineToolAndAngleSnapConstrainTo90_45_30Degrees() {
        val start = DrawPoint(0.5f, 0.5f)

        // 90° snap: slight tilt (~18°) snaps to horizontal 0°
        val snap90 = snapLineEndPoint(
            start = start,
            rawEnd = DrawPoint(0.8f, 0.4f),
            canvasWidth = 1000f,
            canvasHeight = 1000f,
            angleSnap = LineAngleSnap.DEG_90
        )
        assertEquals(0, snap90.angleDegrees)
        assertEquals(0.5f, snap90.end.y, 0.001f)
        assertTrue(snap90.end.x > 0.7f)

        // 45° snap on non-square canvas (2000 x 1000): visual 45° means dx_px == -dy_px
        val snap45 = snapLineEndPoint(
            start = start,
            rawEnd = DrawPoint(0.65f, 0.25f), // dx_px = 300, dy_px = -250 -> ~40° -> snaps to 45°
            canvasWidth = 2000f,
            canvasHeight = 1000f,
            angleSnap = LineAngleSnap.DEG_45
        )
        assertEquals(45, snap45.angleDegrees)
        val dxPx = (snap45.end.x - start.x) * 2000f
        val dyPx = (start.y - snap45.end.y) * 1000f
        assertEquals(dxPx, dyPx, 1.5f)

        // 30° snap: ~26° snaps to 30°
        val snap30 = snapLineEndPoint(
            start = start,
            rawEnd = DrawPoint(0.75f, 0.37f),
            canvasWidth = 1000f,
            canvasHeight = 1000f,
            angleSnap = LineAngleSnap.DEG_30
        )
        assertEquals(30, snap30.angleDegrees)

        // Line tool JSON round-trip
        val lineStroke = DrawStroke(
            id = "line-1",
            tool = DrawTool.LINE,
            colorArgb = 0xFF2563EB,
            widthRatio = 0.015f,
            points = listOf(start, snap30.end)
        )
        val parsed = DrawStroke.fromJson(lineStroke.toJson())
        assertNotNull(parsed)
        assertEquals(DrawTool.LINE, parsed!!.tool)
        assertEquals(2, parsed.points.size)
    }

    @Test
    fun multiPageControllerManagesIndependentPages() {
        val ctrl = DrawingBoardController()
        assertEquals(1, ctrl.pageCount)
        assertEquals(0, ctrl.currentPageIndex)

        ctrl.addStroke(DrawStroke(id = "p1-s1", tool = DrawTool.LINE, points = listOf(DrawPoint(0.1f, 0.1f), DrawPoint(0.9f, 0.1f))))
        assertEquals(1, ctrl.strokes.size)

        val page2 = ctrl.addNewPage()
        assertEquals(1, page2)
        assertEquals(2, ctrl.pageCount)
        assertTrue(ctrl.strokes.isEmpty())

        ctrl.addStroke(DrawStroke(id = "p2-s1", tool = DrawTool.PEN, points = listOf(DrawPoint(0.5f, 0.5f))))
        assertEquals(1, ctrl.strokes.size)

        // Clearing page 2 does not affect page 1
        ctrl.clear()
        assertTrue(ctrl.strokes.isEmpty())
        assertTrue(ctrl.previousPage())
        assertEquals(0, ctrl.currentPageIndex)
        assertEquals(1, ctrl.strokes.size)
        assertEquals("p1-s1", ctrl.strokes[0].id)

        assertTrue(ctrl.nextPage())
        assertEquals(1, ctrl.currentPageIndex)
        assertEquals(2, ctrl.allPagesStrokes.size)
    }

    @Test
    fun exporterGeneratesValidPngAndRendersAllStrokeTools() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val page1 = listOf(
            DrawStroke(
                id = "l1",
                tool = DrawTool.LINE,
                colorArgb = 0xFF0F172A,
                widthRatio = 0.015f,
                points = listOf(DrawPoint(0.1f, 0.1f), DrawPoint(0.9f, 0.9f))
            ),
            DrawStroke(
                id = "h1",
                tool = DrawTool.HIGHLIGHTER,
                colorArgb = 0xFFEA580C,
                widthRatio = 0.03f,
                points = listOf(DrawPoint(0.2f, 0.5f), DrawPoint(0.5f, 0.5f), DrawPoint(0.8f, 0.5f))
            ),
            DrawStroke(
                id = "e1",
                tool = DrawTool.ERASER,
                widthRatio = 0.02f,
                points = listOf(DrawPoint(0.5f, 0.5f))
            )
        )

        val png = DrawingExporter.exportCurrentPageToPng(context, page1, showGrid = true, aspectRatio = 0.75f)
        assertTrue(png.file.exists())
        assertTrue(png.file.length() > 100L)
        assertEquals("image/png", png.mimeType)
        val pngHeader = png.file.readBytes().take(4)
        assertEquals(listOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte()), pngHeader)
    }

    @Test
    fun vectorVertexSnapCollectsEndpointsAndSnapsMagnetically() {
        val strokes = listOf(
            DrawStroke(
                id = "l1",
                tool = DrawTool.LINE,
                points = listOf(DrawPoint(0.2f, 0.2f), DrawPoint(0.8f, 0.2f))
            ),
            DrawStroke(
                id = "l2",
                tool = DrawTool.LINE,
                points = listOf(DrawPoint(0.8f, 0.2f), DrawPoint(0.8f, 0.7f))
            ),
            DrawStroke(
                id = "freehand",
                tool = DrawTool.PEN,
                points = listOf(DrawPoint(0.1f, 0.9f), DrawPoint(0.3f, 0.9f))
            )
        )

        // Shared corner (0.8, 0.2) is deduplicated -> 3 unique vertices from straight lines
        val vertices = collectLineSnapVertices(strokes)
        assertEquals(3, vertices.size)

        // Touch near (0.8, 0.7) snaps cleanly to that vertex
        val nearEnd = findNearestSnapVertex(
            raw = DrawPoint(0.815f, 0.685f),
            candidates = vertices,
            canvasWidth = 1000f,
            canvasHeight = 1000f,
            snapRadiusPx = 40f
        )
        assertNotNull(nearEnd)
        assertEquals(0.8f, nearEnd!!.x, 0.0001f)
        assertEquals(0.7f, nearEnd.y, 0.0001f)

        // Free-angle line closing back to (0.2, 0.2) snaps directly to vertex
        val snappedFree = snapLineEndPoint(
            start = DrawPoint(0.8f, 0.7f),
            rawEnd = DrawPoint(0.21f, 0.21f),
            canvasWidth = 1000f,
            canvasHeight = 1000f,
            angleSnap = LineAngleSnap.FREE,
            snapVertices = vertices,
            snapRadiusPx = 40f
        )
        assertTrue(snappedFree.snappedToVertex)
        assertEquals(0.2f, snappedFree.end.x, 0.0001f)
        assertEquals(0.2f, snappedFree.end.y, 0.0001f)

        // 90° angle snap also snaps to vertex (0.2, 0.2) when starting from (0.2, 0.7) (aligned at 90°)
        val snapped90 = snapLineEndPoint(
            start = DrawPoint(0.2f, 0.7f),
            rawEnd = DrawPoint(0.21f, 0.21f),
            canvasWidth = 1000f,
            canvasHeight = 1000f,
            angleSnap = LineAngleSnap.DEG_90,
            snapVertices = vertices,
            snapRadiusPx = 40f
        )
        assertTrue(snapped90.snappedToVertex)
        assertEquals(90, snapped90.angleDegrees)
        assertEquals(0.2f, snapped90.end.x, 0.0001f)
        assertEquals(0.2f, snapped90.end.y, 0.0001f)
    }

    @Test
    fun textStrokeJsonRoundTripAndZoomTransformWorkAccurately() {
        val textStroke = DrawStroke(
            id = "txt-1",
            tool = DrawTool.TEXT,
            colorArgb = 0xFFDC2626,
            widthRatio = 0.02f,
            points = listOf(DrawPoint(0.25f, 0.4f)),
            text = "A = 45°\nB = 90°"
        )
        val parsed = DrawStroke.fromJson(textStroke.toJson())
        assertNotNull(parsed)
        assertEquals(DrawTool.TEXT, parsed!!.tool)
        assertEquals("A = 45°\nB = 90°", parsed.text)
        assertEquals(0.25f, parsed.points[0].x, 0.0001f)
        assertEquals(0.4f, parsed.points[0].y, 0.0001f)

        // At 1x zoom with 0 pan, screen center maps to (0.5, 0.5)
        val center1x = screenToNormalizedCanvas(500f, 500f, 1000f, 1000f, zoom = 1f, panX = 0f, panY = 0f)
        assertEquals(0.5f, center1x.x, 0.0001f)
        assertEquals(0.5f, center1x.y, 0.0001f)

        // At 2x zoom centered at (500, 500) with 0 pan, screen (750, 500) is +250px from center -> +125px in content -> x=0.625
        val zoomed = screenToNormalizedCanvas(750f, 500f, 1000f, 1000f, zoom = 2f, panX = 0f, panY = 0f)
        assertEquals(0.625f, zoomed.x, 0.0001f)
        assertEquals(0.5f, zoomed.y, 0.0001f)

        // Pan clamping keeps canvas inside bounds: at 2x zoom on 1000x800, max pan is (500, 400)
        val (clampedX, clampedY) = clampCanvasPan(900f, -700f, 1000f, 800f, zoom = 2f)
        assertEquals(500f, clampedX, 0.0001f)
        assertEquals(-400f, clampedY, 0.0001f)

        // PNG export renders text stroke without error
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val png = DrawingExporter.exportCurrentPageToPng(context, listOf(textStroke), showGrid = false)
        assertTrue(png.file.exists())
        assertTrue(png.file.length() > 100L)
    }
}
