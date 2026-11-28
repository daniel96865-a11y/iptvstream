package de.dgstudios.iptvstream.core.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Die Cursor- und Seiten-Skripte bleiben eigenständig und enthalten die vereinbarte Kette. */
class BrowserJsCursorTest {
    @Test
    fun scrollPrefersWheelThenElementThenWindow() {
        val js = BrowserJs.scrollAt(10f, 20f, 3, 40)
        assertTrue(js.contains("WheelEvent"))
        assertTrue(js.contains("__dgScrollChain"))
        assertTrue(js.contains("window.scrollBy"))
        assertTrue(js.contains("10.0") || js.contains("10"))
    }

    @Test
    fun clickUsesPointerMouseThenClickAndFocus() {
        val js = BrowserJs.clickAt(40f, 80f)
        assertTrue(js.contains("pointerdown"))
        assertTrue(js.contains("PointerEvent") || js.contains("__dgFire"))
        assertTrue(js.contains("target.click()"))
        assertTrue(js.contains("shadowRoot"))
        assertTrue(js.contains("IFRAME"))
        assertTrue(js.contains("__dgEdit"))
    }

    @Test
    fun hoverMovesPointer() {
        val js = BrowserJs.hoverAt(1f, 2f)
        assertTrue(js.contains("pointermove"))
    }

    @Test
    fun cursorScriptsAreSelfContained() {
        val js = BrowserJs.clickAt(0f, 0f) + BrowserJs.scrollAt(0f, 0f, 1)
        assertFalse(js.contains("dezor"))
        assertFalse(js.contains("mhub"))
        assertFalse(js.contains("jblapp"))
    }

    @Test
    fun pageAgentCoversHistoryBlankThemeAndVideo() {
        val js = BrowserJs.PAGE_AGENT
        assertTrue(js.contains("pushState"))
        assertTrue(js.contains("replaceState"))
        assertTrue(js.contains("popstate"))
        assertTrue(js.contains("_blank"))
        assertTrue(js.contains("window.open"))
        assertTrue(js.contains("theme-color"))
        assertTrue(js.contains("playsinline"))
        assertTrue(js.contains("pageTheme"))
        assertTrue(js.contains("pageDpad"))
        assertTrue(js.contains("pageEvent"))
        assertTrue(js.contains("openTab"))
        assertFalse(js.contains("dezor"))
        assertFalse(js.contains("jblapp"))
        // Der vereinbarte Meta-Name zur D-Pad-Erkennung darf vorkommen.
        assertTrue(js.contains("mhub"))
    }

    @Test
    fun probeInspectAndPageKeyAreSelfWritten() {
        val js = BrowserJs.probe() + BrowserJs.inspectAt(10, 20) + BrowserJs.pageKey("PageUp") + BrowserJs.restoreScroll(80)
        assertTrue(js.contains("scrollTop"))
        assertTrue(js.contains("__dgPoint"))
        assertTrue(js.contains("PageUp"))
        assertTrue(js.contains("80"))
        assertFalse(js.contains("dezor"))
        assertFalse(js.contains("jblapp"))
    }
}
