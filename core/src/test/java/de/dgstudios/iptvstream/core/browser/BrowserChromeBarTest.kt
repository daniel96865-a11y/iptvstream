package de.dgstudios.iptvstream.core.browser

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserChromeBarTest {
    @Test
    fun hidingOverlayBarDoesNotResizeThePage() {
        val ctx = RuntimeEnvironment.getApplication()
        val ui = BrowserChrome(ctx, tv = true)
        ui.attachWeb(View(ctx).apply { setBackgroundColor(0xFFCCCCCC.toInt()) })
        ui.startPage.visibility = View.GONE
        val w = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        ui.root.measure(w, h)
        ui.root.layout(0, 0, 1920, 1080)
        val pageH = ui.webFrame.height
        assertTrue(pageH > 800)
        ui.setBarVisible(false, animate = false)
        ui.root.measure(w, h)
        ui.root.layout(0, 0, 1920, 1080)
        assertEquals("Seite darf beim Ausblenden nicht springen", pageH, ui.webFrame.height)
        assertFalse(ui.barVisible)
        ui.setBarVisible(true, animate = false)
        ui.root.measure(w, h)
        ui.root.layout(0, 0, 1920, 1080)
        assertEquals(pageH, ui.webFrame.height)
        assertTrue(ui.barVisible)
    }

    @Test
    fun autoHidePrefDefaultsOn() {
        val p = BrowserPrefs(RuntimeEnvironment.getApplication())
        assertTrue(p.autoHideBar)
    }
}
