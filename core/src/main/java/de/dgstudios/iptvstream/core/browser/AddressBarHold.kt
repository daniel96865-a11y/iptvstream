package de.dgstudios.iptvstream.core.browser

/**
 * Bewusster Sprung in die Adressleiste: Pfeil hoch durchgehend [LONG_MS] halten,
 * von überall auf der Seite. Kurzes Drücken und Tastenwiederholung bleiben
 * normales Bewegen und Scrollen — erst das durchgehende Halten öffnet die Leiste.
 * 800 ms, damit schnelles Hochscrollen per Wiederholung nicht sofort die Leiste öffnet.
 * Reine Logik, ohne Gerät testbar.
 */
object AddressBarHold {
    const val LONG_MS = 800L
    const val TICK_MS = 50L

    enum class Action { NONE, PROGRESS, OPEN, CANCEL }

    fun progress(heldMs: Long): Float = (heldMs.toFloat() / LONG_MS).coerceIn(0f, 1f)

    /**
     * @param down Taste ist noch gedrückt
     * @param heldMs wie lange Pfeil hoch schon gehalten wird (seit dem ersten Druck)
     * @param alreadyOpened bei diesem Halten wurde die Leiste schon geöffnet
     * @param canceled das Loslassen wurde vom System abgebrochen
     */
    fun decide(
        down: Boolean,
        heldMs: Long,
        alreadyOpened: Boolean,
        canceled: Boolean = false,
    ): Action = when {
        alreadyOpened -> Action.NONE
        canceled -> Action.CANCEL
        down && heldMs >= LONG_MS -> Action.OPEN
        down -> Action.PROGRESS
        else -> Action.CANCEL
    }
}
