package de.dgstudios.iptvstream.core.player

import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.PTS_HZ
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.ptsMs

/**
 * Regeln für den Live-TS-Anschluss: Wann Vorlauf noch dieselbe Zeitachse ist,
 * und wann beim Angleichen einer neuen Uhr ein Vorlauf-Schub verworfen wird.
 *
 * Anbieter schicken bei einer neuen Verbindung oft 20–40 s schon gesehenen Vorlauf.
 * Wird das als neue Zeitachse behandelt und vom ersten Paket an angeglichen,
 * spielt der Player den Vorlauf erneut und der Puffer wächst weit über das Ziel.
 */
object TsJoinPolicy {
    /** Gleicher Zeitstempel: Vorlauf bis zu einer Minute noch als Überlappung werten. */
    const val MAX_OVERLAP_MS = 60_000L
    val MAX_OVERLAP_PTS = MAX_OVERLAP_MS * PTS_HZ / 1000

    /** Erst ab diesem Puffer darf ein Vorlauf-Schub einer neuen Zeitachse verworfen werden. */
    const val MIN_BUFFER_TO_SKIP_MS = 3_000L

    /** So viel Sendung braucht es, bevor ein Schub (deutlich schneller als Echtzeit) gilt. */
    const val BURST_EVIDENCE_MS = 1_000L

    /** Nach einem Schub: Pause in der Wandzeit, ab der der Schub als beendet gilt. */
    const val BURST_END_WALL_MS = 200L

    fun isSameClockOverlap(aheadPts: Long): Boolean =
        aheadPts <= 0 && -aheadPts <= MAX_OVERLAP_PTS

    fun isSameClockContinue(aheadPts: Long): Boolean =
        aheadPts > 0 && aheadPts <= MAX_OVERLAP_PTS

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

    fun mediaMsSince(firstRawPts: Long, rawPts: Long): Long =
        ptsMs(LiveTsJoin.ptsAhead(rawPts, firstRawPts).coerceAtLeast(0L))
}
