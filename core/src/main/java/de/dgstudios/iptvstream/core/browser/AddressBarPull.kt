package de.dgstudios.iptvstream.core.browser

/**
 * Handy: die Adressleiste bleibt auf Inhaltsseiten versteckt und erscheint nur
 * durch eine Überzieh-Geste am oberen Rand, nicht durch normales Hochscrollen
 * zur Spitze. Reine Logik, ohne Gerät testbar.
 *
 * Zwei Wege zur Einblendung:
 * 1. Die Seite steht bereits ganz oben und der Nutzer zieht noch einmal nach unten
 *    (Overscroll, nicht der normale Scroll zur Spitze).
 * 2. Fallback für Seiten mit eigenem Scroll-Container: die Geste beginnt am
 *    oberen Fensterrand.
 *
 * Ausblenden, sobald in die Seite gescrollt oder nach oben gewischt wird.
 * Es wird kein Neuladen ausgelöst (kein Pull-to-Refresh).
 */
object AddressBarPull {
    const val PULL_DP = 48f

    /** Fallback: Geste beginnt in diesem Streifen am oberen Fensterrand. */
    const val EDGE_DP = 40f

    fun shouldShow(
        atTopOnDown: Boolean,
        downY: Float,
        pullPx: Float,
        pullThresholdPx: Float,
        edgePx: Float,
        startPageVisible: Boolean,
        fullscreen: Boolean,
    ): Boolean {
        if (startPageVisible || fullscreen) return false
        if (pullPx < pullThresholdPx) return false
        return atTopOnDown || downY <= edgePx
    }

    fun shouldHideOnScroll(
        dy: Int,
        startPageVisible: Boolean,
        toolbarInteractive: Boolean,
        fullscreen: Boolean,
        min: Int = ToolbarAutoHide.SCROLL_MIN,
    ): Boolean = !startPageVisible && !toolbarInteractive && !fullscreen && dy >= min

    fun shouldHideOnSwipeIntoPage(
        startPageVisible: Boolean,
        toolbarInteractive: Boolean,
        fullscreen: Boolean,
        swipeUpPx: Float,
        thresholdPx: Float,
    ): Boolean = !startPageVisible && !toolbarInteractive && !fullscreen && swipeUpPx >= thresholdPx
}
