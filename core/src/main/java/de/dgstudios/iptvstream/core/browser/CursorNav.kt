package de.dgstudios.iptvstream.core.browser

/** Reine Logik für den Fernbedienungs-Zeiger (testbar ohne Gerät). */
object CursorNav {
    enum class Kind { MOVE, SCROLL, REVEAL_BAR }

    data class Step(
        val kind: Kind,
        val x: Float,
        val y: Float,
        val scrollDx: Int = 0,
        val scrollDy: Int = 0,
    )

    /** Schrittweite in Pixeln: wird beim Gedrückthalten schneller. */
    fun stepPx(basePx: Float, repeatCount: Int): Float = basePx * (1f + minOf(repeatCount, 12) * 0.45f)

    /** Seitenweiser Sprung (Kanal hoch/runter, Bild auf/ab). */
    fun pageDelta(sizePx: Float): Int = (sizePx * 0.85f).toInt().coerceAtLeast(1)

    /**
     * Ein Druck auf eine Pfeiltaste. Am Rand wird gescrollt (überschüssiger Weg);
     * der Zeiger bleibt am Rand. Ganz oben auf einer Seite, die nicht weiter nach
     * oben kann, wird die Leiste höchstens sichtbar, ohne den Fokus zu stehlen.
     * In die Adressleiste geht es nur über die Menü-Taste oder langes Halten von Pfeil hoch.
     */
    fun move(
        x: Float, y: Float, dx: Int, dy: Int, step: Float,
        width: Float, height: Float, edge: Float, pageAtTop: Boolean,
    ): Step {
        if (dx != 0) {
            val nx = x + dx * step
            return when {
                dx < 0 && nx < edge -> Step(Kind.SCROLL, nx.coerceAtLeast(edge), y, scrollDx = -(width * 0.35f).toInt())
                dx > 0 && nx > width - edge -> Step(Kind.SCROLL, nx.coerceAtMost(width - edge), y, scrollDx = (width * 0.35f).toInt())
                else -> Step(Kind.MOVE, nx.coerceIn(0f, width), y)
            }
        }
        val ny = y + dy * step
        return when {
            dy < 0 && ny < edge -> if (pageAtTop && y <= edge) {
                Step(Kind.REVEAL_BAR, x, y.coerceAtLeast(0f))
            } else if (pageAtTop) {
                Step(Kind.MOVE, x, ny.coerceAtLeast(0f))
            } else {
                Step(Kind.SCROLL, x, ny.coerceAtLeast(edge), scrollDy = -(height * 0.35f).toInt())
            }
            dy > 0 && ny > height - edge -> Step(Kind.SCROLL, x, ny.coerceAtMost(height - edge), scrollDy = (height * 0.35f).toInt())
            else -> Step(Kind.MOVE, x, ny)
        }
    }
}
