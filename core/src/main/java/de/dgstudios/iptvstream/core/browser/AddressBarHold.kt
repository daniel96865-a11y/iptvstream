package de.dgstudios.iptvstream.core.browser

/**
 * Bewusster Sprung in die Adressleiste: Pfeil hoch etwa [LONG_MS] halten,
 * aber nur wenn Zeiger und Seite schon oben sind. Sonst bleibt das Halten
 * normales Bewegen und Scrollen. Reine Logik, ohne Gerät testbar.
 */
object AddressBarHold {
    const val LONG_MS = 600L
    const val TICK_MS = 50L

    enum class Action { NONE, PROGRESS, OPEN, CANCEL }

    fun progress(heldMs: Long): Float = (heldMs.toFloat() / LONG_MS).coerceIn(0f, 1f)

    /**
     * @param down Taste ist noch gedrückt
     * @param heldMs wie lange Pfeil hoch schon gehalten wird
     * @param atEdge Zeiger (bzw. Seite ohne Zeiger) ist oben und die Seite kann nicht weiter nach oben
     * @param alreadyOpened bei diesem Halten wurde die Leiste schon geöffnet
     * @param canceled das Loslassen wurde vom System abgebrochen
     */
    fun decide(
        down: Boolean,
        heldMs: Long,
        atEdge: Boolean,
        alreadyOpened: Boolean,
        canceled: Boolean = false,
    ): Action = when {
        alreadyOpened -> Action.NONE
        canceled -> Action.CANCEL
        !atEdge -> if (down) Action.NONE else Action.CANCEL
        down && heldMs >= LONG_MS -> Action.OPEN
        down -> Action.PROGRESS
        else -> Action.CANCEL
    }
}
