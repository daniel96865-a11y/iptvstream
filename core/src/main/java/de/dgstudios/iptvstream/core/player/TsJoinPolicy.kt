package de.dgstudios.iptvstream.core.player

import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.PTS_HZ
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.ptsMs

/**
 * Regeln für den Live-TS-Anschluss: Schon geschriebene PTS dürfen nie erneut durchgereicht
 * werden, und eine neue Zeitachse wird nur angeglichen, wenn der Inhalt erkennbar neu ist.
 *
 * Anbieter schicken bei einer neuen Verbindung oft langen Vorlauf, der zeitlich vor dem
 * schon im Puffer stehenden Stand liegt. Ein festes kurzes Zeitfenster reicht nicht: Die
 * Grenze je Spur ist die letzte bereits abgegebene PTS, unabhängig von der Vorlauflänge.
 * Ein sehr weiter Sprung (deutlich länger als jeder realistische Vorlauf) gilt als neue Uhr.
 */
object TsJoinPolicy {
    /**
     * Nur zur Erkennung einer neuen Zeitachse: weiter als jeder realistische Live-Vorlauf
     * (90 s und mehr bleiben Überlappung). Kein Filter-Limit fürs Verwerfen.
     */
    const val MAX_OVERLAP_MS = 180_000L
    val MAX_OVERLAP_PTS = MAX_OVERLAP_MS * PTS_HZ / 1000

    /** Erst ab diesem Puffer darf ein Vorlauf-Schub einer neuen Zeitachse verworfen werden. */
    const val MIN_BUFFER_TO_SKIP_MS = 3_000L

    /** So viel Sendung braucht es, bevor ein Schub (deutlich schneller als Echtzeit) gilt. */
    const val BURST_EVIDENCE_MS = 1_000L

    /** Nach einem Schub: Pause in der Wandzeit, ab der der Schub als beendet gilt. */
    const val BURST_END_WALL_MS = 200L

    /** Nach einem Anschluss darf der Puffer höchstens Ziel plus diese Spanne wachsen. */
    const val OVERFLOW_MARGIN_MS = 4_000L

    /** Diese PTS liegt nicht hinter dem schon in den Puffer geschriebenen Stand. */
    fun isNotNewerThanLast(aheadPts: Long): Boolean = aheadPts <= 0

    fun isSameClockOverlap(aheadPts: Long): Boolean =
        aheadPts <= 0 && -aheadPts <= MAX_OVERLAP_PTS

    fun isSameClockContinue(aheadPts: Long): Boolean =
        aheadPts > 0 && aheadPts <= MAX_OVERLAP_PTS

    /** Sprung größer als jeder realistische Vorlauf: neue Zeitachse, nicht der 33-Bit-Umschlag. */
    fun isDiscontinuity(aheadPts: Long): Boolean =
        (aheadPts < 0 && -aheadPts > MAX_OVERLAP_PTS) || aheadPts > MAX_OVERLAP_PTS

    /** Der Zulauf ist ein Schub (viel Sendung in kurzer Wandzeit), kein Echtzeit-Strom. */
    fun isBurst(mediaMs: Long, wallMs: Long): Boolean {
        if (mediaMs < BURST_EVIDENCE_MS) return false
        val wall = wallMs.coerceAtLeast(1L)
        return mediaMs >= wall * 2 + 500
    }

    /**
     * Beim Angleichen: Vorlauf weiter verwerfen, solange noch Puffer da ist und der
     * Schub nicht vorbei ist (und höchstens [maxSkipMs]).
     */
    fun skipRemapPreroll(
        skippedMediaMs: Long,
        wallDeltaMs: Long,
        intervalMediaMs: Long,
        bufferedMs: Long,
        burstConfirmed: Boolean,
        maxSkipMs: Long = MAX_OVERLAP_MS,
    ): Boolean {
        if (skippedMediaMs >= maxSkipMs) return false
        if (bufferedMs < MIN_BUFFER_TO_SKIP_MS) return false
        if (!burstConfirmed) return false
        // Schub vorbei: seit dem letzten Paket ist echte Zeit vergangen, die Sendung aber kaum.
        if (wallDeltaMs >= BURST_END_WALL_MS && intervalMediaMs < wallDeltaMs * 2) return false
        return true
    }

    /**
     * Nach einem Anschluss: neue Daten verwerfen, sobald der Puffer (Stand beim Anschluss
     * plus seither durchgereichte Sendung) über Ziel plus Spanne liegt.
     */
    fun shouldDiscardOverflow(
        bufferedMs: Long,
        deliveredMs: Long,
        targetMs: Long,
        marginMs: Long = OVERFLOW_MARGIN_MS,
    ): Boolean {
        if (targetMs <= 0L) return false
        return bufferedMs.coerceAtLeast(0L) + deliveredMs.coerceAtLeast(0L) > targetMs + marginMs
    }

    fun mediaMsSince(firstRawPts: Long, rawPts: Long): Long =
        ptsMs(LiveTsJoin.ptsAhead(rawPts, firstRawPts).coerceAtLeast(0L))
}
