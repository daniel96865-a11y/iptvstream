package de.dgstudios.iptvstream.core.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarAutoHideTest {
    @Test
    fun pageAtTopEvenWhenCanScrollUpIsWrong() {
        // Overscroll / kleines Zucken: scrollY ist 0, canScrollUp aber true – trotzdem oben.
        assertTrue(ToolbarAutoHide.isPageAtTop(0, canScrollUp = true))
        assertTrue(ToolbarAutoHide.isPageAtTop(-3, canScrollUp = true))
        assertTrue(ToolbarAutoHide.isPageAtTop(80, canScrollUp = false))
        assertFalse(ToolbarAutoHide.isPageAtTop(80, canScrollUp = true))
    }

    @Test
    fun cursorAtTopAndPageAtTopAlwaysOpensAddressBar() {
        assertTrue(ToolbarAutoHide.shouldEnterAddressBar(cursorAtTop = true, pageAtTop = true))
        assertFalse(ToolbarAutoHide.shouldEnterAddressBar(cursorAtTop = true, pageAtTop = false))
        assertFalse(ToolbarAutoHide.shouldEnterAddressBar(cursorAtTop = false, pageAtTop = true))
    }

    @Test
    fun hideOnlyWhenAllowed() {
        assertTrue(ToolbarAutoHide.canHide(enabled = true, startPageVisible = false, toolbarInteractive = false, cursorAtTop = false, fullscreen = false))
        assertFalse(ToolbarAutoHide.canHide(enabled = false, startPageVisible = false, toolbarInteractive = false, cursorAtTop = false, fullscreen = false))
        assertFalse(ToolbarAutoHide.canHide(enabled = true, startPageVisible = true, toolbarInteractive = false, cursorAtTop = false, fullscreen = false))
        assertFalse(ToolbarAutoHide.canHide(enabled = true, startPageVisible = false, toolbarInteractive = true, cursorAtTop = false, fullscreen = false))
        assertFalse(ToolbarAutoHide.canHide(enabled = true, startPageVisible = false, toolbarInteractive = false, cursorAtTop = true, fullscreen = false))
        assertFalse(ToolbarAutoHide.canHide(enabled = true, startPageVisible = false, toolbarInteractive = false, cursorAtTop = false, fullscreen = true))
        assertTrue(ToolbarAutoHide.hideOnScrollDown(canHide = true, dy = 10))
        assertFalse(ToolbarAutoHide.hideOnScrollDown(canHide = true, dy = 2))
        assertTrue(ToolbarAutoHide.showOnScrollUp(enabled = true, startPageVisible = false, fullscreen = false, dy = -10, atTop = false))
        assertTrue(ToolbarAutoHide.showOnScrollUp(enabled = true, startPageVisible = false, fullscreen = false, dy = 0, atTop = true))
    }
}
