package com.playwithmy.app

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.drawonly.app.ui.DrawPoint
import com.drawonly.app.ui.DrawStroke
import com.drawonly.app.ui.DrawTool
import com.drawonly.app.ui.DrawingViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MainActivityRobolectricTest {

    @Test
    fun mainActivitySetsKeepScreenOnFlagAndHandlesOrientationConfigChanges() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            0
        )
        val requiredChanges = ActivityInfo.CONFIG_ORIENTATION or
            ActivityInfo.CONFIG_SCREEN_SIZE or
            ActivityInfo.CONFIG_SCREEN_LAYOUT or
            ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE
        assertEquals(requiredChanges, info.configChanges and requiredChanges)

        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val activity = controller.get()
        val flags = activity.window.attributes.flags
        assertTrue(
            "MainActivity should set FLAG_KEEP_SCREEN_ON",
            (flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        )
        controller.pause().stop().destroy()
    }

    @Test
    fun drawingViewModelRetainsStrokesAndPages() {
        val vm = DrawingViewModel()
        vm.controller.addStroke(
            DrawStroke(
                id = "line-a",
                tool = DrawTool.LINE,
                points = listOf(DrawPoint(0.1f, 0.2f), DrawPoint(0.8f, 0.2f))
            )
        )
        vm.controller.addNewPage()
        vm.controller.addStroke(
            DrawStroke(
                id = "pen-b",
                tool = DrawTool.PEN,
                points = listOf(DrawPoint(0.5f, 0.5f))
            )
        )

        assertEquals(2, vm.controller.pageCount)
        assertEquals(1, vm.controller.currentPageIndex)
        assertEquals(1, vm.controller.strokes.size)
        assertTrue(vm.controller.previousPage())
        assertEquals("line-a", vm.controller.strokes.first().id)
    }
}
