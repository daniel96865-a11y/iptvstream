package de.dgstudios.iptvstream.core.browser

/**
 * Automatisches Ausblenden der Browser-Leiste und der sichere Sprung in die Adressleiste.
 * Reine Logik, ohne Gerät testbar.
 */
object ToolbarAutoHide {
    const val IDLE_MS = 3_000L
    const val ANIM_MS = 220L
    const val SCROLL_MIN = 4

    /**
     * Die Seite gilt als oben, wenn das Fenster oben steht (auch bei Overscroll, der
     * [canScrollUp] fälschlich wahr liefert) oder gar nicht nach oben gescrollt werden kann.
     */
    fun isPageAtTop(scrollY: Int, canScrollUp: Boolean): Boolean = scrollY <= 0 || !canScrollUp

    /**
     * Zeiger am oberen Rand und Seite oben: immer in die Adressleiste,
     * ohne 120-ms-Prüfung und unabhängig von kleinen Scrollzuckern.
     */
    fun shouldEnterAddressBar(cursorAtTop: Boolean, pageAtTop: Boolean): Boolean =
        cursorAtTop && pageAtTop

    fun canHide(
        enabled: Boolean,
        startPageVisible: Boolean,
        toolbarInteractive: Boolean,
        cursorAtTop: Boolean,
        fullscreen: Boolean,
    ): Boolean = enabled && !startPageVisible && !toolbarInteractive && !cursorAtTop && !fullscreen

    fun hideOnScrollDown(canHide: Boolean, dy: Int): Boolean = canHide && dy >= SCROLL_MIN

    fun showOnScrollUp(enabled: Boolean, startPageVisible: Boolean, fullscreen: Boolean, dy: Int, atTop: Boolean): Boolean {
        if (!enabled || startPageVisible || fullscreen) return false
        return atTop || dy <= -SCROLL_MIN
    }
}
