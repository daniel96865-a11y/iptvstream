package de.dgstudios.iptvstream.core.player

import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.PTS_HZ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TsJoinPolicyTest {
    @Test fun sameClockTreats30sPrerollAsOverlap() {
        val back30s = -30L * PTS_HZ
        val back45s = -45L * PTS_HZ
        val back70s = -70L * PTS_HZ
        assertTrue(TsJoinPolicy.isSameClockOverlap(back30s))
        assertTrue(TsJoinPolicy.isSameClockOverlap(back45s))
        assertFalse(TsJoinPolicy.isSameClockOverlap(back70s))
        assertFalse(TsJoinPolicy.isSameClockContinue(back30s))
        assertTrue(TsJoinPolicy.isSameClockContinue(2L * PTS_HZ))
        assertFalse(TsJoinPolicy.isSameClockContinue(70L * PTS_HZ))
        assertEquals(60_000L, TsJoinPolicy.MAX_OVERLAP_MS)
    }

    @Test fun burstNeedsAboutOneSecondOfMediaFasterThanRealtime() {
        assertFalse(TsJoinPolicy.isBurst(500, 0))
        assertTrue(TsJoinPolicy.isBurst(2_000, 0))
        assertTrue(TsJoinPolicy.isBurst(30_000, 800))
        assertFalse(TsJoinPolicy.isBurst(1_000, 1_000))
        assertFalse(TsJoinPolicy.isBurst(2_000, 2_000))
    }

    @Test fun remapSkipNeedsHealthyBuffer() {
        assertFalse(
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 2_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,

                bufferedMs = 0,
                burstConfirmed = true,
            ),
        )
        assertFalse(
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 2_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,

                bufferedMs = 2_000,
                burstConfirmed = true,
            ),
        )
        assertTrue(
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 2_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,

                bufferedMs = 6_000,
                burstConfirmed = true,
            ),
        )
    }

    @Test fun remapSkipStopsWhenBurstEndsOrCapReached() {
        assertFalse(
            "nach einer Pause in Echtzeit nicht weiter verwerfen",
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 200,
                wallDeltaMs = 300,
                intervalMediaMs = 0,

                bufferedMs = 8_000,
                burstConfirmed = true,
            ),
        )
        assertFalse(
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 60_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,

                bufferedMs = 8_000,
                burstConfirmed = true,
            ),
        )
        assertTrue(
            "solange der Schub läuft, weiter verwerfen",
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 25_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,

                bufferedMs = 8_000,
                burstConfirmed = true,
            ),
        )
    }
}
