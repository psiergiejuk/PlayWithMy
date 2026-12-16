package com.drawonly.app.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DrawingExporterTest {

    private fun sampleStrokes(): List<DrawStroke> = listOf(
        // Pen multi-point stroke
        DrawStroke(
            id = "s1",
            tool = DrawTool.PEN,
            colorArgb = 0xFF1E293B,
            widthRatio = 0.01f,
            points = listOf(DrawPoint(0.1f, 0.1f), DrawPoint(0.3f, 0.25f), DrawPoint(0.5f, 0.2f))
        ),
        // Single-point tap dot
        DrawStroke(
            id = "s2",
            tool = DrawTool.PEN,
            colorArgb = 0xFFEF4444,
            widthRatio = 0.015f,
            points = listOf(DrawPoint(0.4f, 0.4f))
        ),
        // Highlighter
        DrawStroke(
            id = "s3",
            tool = DrawTool.HIGHLIGHTER,
            colorArgb = 0xFFFACC15,
            widthRatio = 0.02f,
            points = listOf(DrawPoint(0.1f, 0.5f), DrawPoint(0.8f, 0.5f))
        ),
        // Eraser
        DrawStroke(
            id = "s4",
            tool = DrawTool.ERASER,
            colorArgb = 0xFFFFFFFF,
            widthRatio = 0.02f,
            points = listOf(DrawPoint(0.2f, 0.5f), DrawPoint(0.3f, 0.5f))
        ),
        // Straight line
        DrawStroke(
            id = "s5",
            tool = DrawTool.LINE,
            colorArgb = 0xFF2563EB,
            widthRatio = 0.01f,
            points = listOf(DrawPoint(0.1f, 0.8f), DrawPoint(0.9f, 0.8f))
        ),
        // Multiline Polish text
        DrawStroke(
            id = "s6",
            tool = DrawTool.TEXT,
            colorArgb = 0xFF16A34A,
            widthRatio = 0.02f,
            points = listOf(DrawPoint(0.2f, 0.7f)),
            text = "Zażółć gęślą\njaźń 123"
        ),
        // Blank text (must be skipped safely)
        DrawStroke(
            id = "s7",
            tool = DrawTool.TEXT,
            colorArgb = 0xFF000000,
            widthRatio = 0.02f,
            points = listOf(DrawPoint(0.5f, 0.5f)),
            text = "   "
        ),
        // Empty points (must be skipped safely)
        DrawStroke(
            id = "s8",
            tool = DrawTool.PEN,
            colorArgb = 0xFF000000,
            widthRatio = 0.01f,
            points = emptyList()
        )
    )

    @Test
    fun exportCurrentPageToPngHandlesEmptyAndAllStrokeTypesInPortraitAndLandscape() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val portrait = DrawingExporter.exportCurrentPageToPng(
            context = context,
            strokes = sampleStrokes(),
            showGrid = true,
            aspectRatio = 0.75f
        )
        assertTrue(portrait.file.exists())
        assertTrue(portrait.file.length() > 0L)
        assertEquals("image/png", portrait.mimeType)

        val landscapeEmpty = DrawingExporter.exportCurrentPageToPng(
            context = context,
            strokes = emptyList(),
            showGrid = false,
            aspectRatio = 1.6f
        )
        assertTrue(landscapeEmpty.file.exists())
        assertTrue(landscapeEmpty.file.length() > 0L)

        // Extreme aspect ratios are clamped safely without OOM
        val extreme = DrawingExporter.exportCurrentPageToPng(
            context = context,
            strokes = emptyList(),
            showGrid = false,
            aspectRatio = 100f
        )
        assertTrue(extreme.file.exists())
    }

    @Test
    fun renderPageToCanvasHandlesAllStrokeTypesInPortraitAndLandscape() {
        val portraitBmp = android.graphics.Bitmap.createBitmap(595, 842, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            DrawingExporter.renderPageToCanvas(
                canvas = android.graphics.Canvas(portraitBmp),
                width = 595f,
                height = 842f,
                strokes = sampleStrokes(),
                showGrid = true
            )
            assertEquals(595, portraitBmp.width)
            assertEquals(842, portraitBmp.height)
        } finally {
            portraitBmp.recycle()
        }

        val landscapeBmp = android.graphics.Bitmap.createBitmap(842, 595, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            DrawingExporter.renderPageToCanvas(
                canvas = android.graphics.Canvas(landscapeBmp),
                width = 842f,
                height = 595f,
                strokes = emptyList(),
                showGrid = false
            )
            assertEquals(842, landscapeBmp.width)
        } finally {
            landscapeBmp.recycle()
        }
    }
}
