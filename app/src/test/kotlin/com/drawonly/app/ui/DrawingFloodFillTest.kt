package com.drawonly.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DrawingFloodFillTest {

    @Test
    fun floodFillFillsEnclosedRegionWithoutLeakingOutside() {
        val w = 10
        val h = 10
        val pixels = IntArray(w * h) { 0x00000000 }
        val border = 0xFF000000.toInt()
        val fill = 0xFFFF0000.toInt()

        // Draw a closed square border at rows 2..7, cols 2..7
        for (i in 2..7) {
            pixels[2 * w + i] = border
            pixels[7 * w + i] = border
            pixels[i * w + 2] = border
            pixels[i * w + 7] = border
        }

        val changed = DrawingRasterizer.floodFillPixels(
            pixels = pixels,
            width = w,
            height = h,
            startX = 4,
            startY = 4,
            fillColor = fill
        )

        assertTrue(changed)
        // Interior pixels (3..6, 3..6) must be filled
        for (y in 3..6) {
            for (x in 3..6) {
                assertEquals("Interior ($x,$y) should be filled", fill, pixels[y * w + x])
            }
        }
        // Border pixels must remain border color
        assertEquals(border, pixels[2 * w + 4])
        assertEquals(border, pixels[7 * w + 4])
        // Exterior pixels must remain transparent
        assertEquals(0x00000000, pixels[0])
        assertEquals(0x00000000, pixels[9 * w + 9])
    }

    @Test
    fun floodFillReplacesExistingFilledRegionAndSkipsSameColor() {
        val w = 6
        val h = 6
        val red = 0xFFDC2626.toInt()
        val blue = 0xFF2563EB.toInt()
        val pixels = IntArray(w * h) { red }

        // Filling red with red is a no-op
        assertFalse(DrawingRasterizer.floodFillPixels(pixels, w, h, 2, 2, red))

        // Filling red with blue replaces the entire region
        assertTrue(DrawingRasterizer.floodFillPixels(pixels, w, h, 2, 2, blue))
        assertTrue(pixels.all { it == blue })
    }

    @Test
    fun fillStrokeSerializesAndDeserializesForP2pSync() {
        val original = DrawStroke(
            id = "fill-1",
            tool = DrawTool.FILL,
            colorArgb = 0xFF16A34A,
            widthRatio = 0.012f,
            points = listOf(DrawPoint(0.5f, 0.4f))
        )
        val restored = DrawStroke.fromJson(original.toJson())
        assertNotNull(restored)
        assertEquals(DrawTool.FILL, restored!!.tool)
        assertEquals(0xFF16A34A, restored.colorArgb)
        assertEquals(1, restored.points.size)
        assertEquals(0.5f, restored.points[0].x, 1e-4f)
        assertEquals(0.4f, restored.points[0].y, 1e-4f)
    }
}
