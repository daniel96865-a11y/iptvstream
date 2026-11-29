package de.dgstudios.iptvstream.core.player

import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.PTS_HZ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TsJoinPolicyTest {
    @Test fun sameClockTreats90sPrerollAsOverlap() {
        val back30s = -30L * PTS_HZ
        val back90s = -90L * PTS_HZ
        val back200s = -200L * PTS_HZ
        assertTrue(TsJoinPolicy.isSameClockOverlap(back30s))
        assertTrue(TsJoinPolicy.isSameClockOverlap(back90s))
        assertTrue(TsJoinPolicy.isNotNewerThanLast(back90s))
        assertFalse(TsJoinPolicy.isSameClockOverlap(back200s))
        assertTrue(TsJoinPolicy.isDiscontinuity(back200s))
        assertFalse(TsJoinPolicy.isSameClockContinue(back30s))
        assertTrue(TsJoinPolicy.isSameClockContinue(2L * PTS_HZ))
        assertFalse(TsJoinPolicy.isSameClockContinue(200L * PTS_HZ))
        assertTrue(TsJoinPolicy.isDiscontinuity(200L * PTS_HZ))
        assertEquals(180_000L, TsJoinPolicy.MAX_OVERLAP_MS)
    }

    @Test fun anythingAtOrBehindLastPtsIsNotNewer() {
        assertTrue(TsJoinPolicy.isNotNewerThanLast(0))
        assertTrue(TsJoinPolicy.isNotNewerThanLast(-1))
        assertFalse(TsJoinPolicy.isNotNewerThanLast(1))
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
                skippedMediaMs = 180_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,
                bufferedMs = 8_000,
                burstConfirmed = true,
            ),
        )
        assertTrue(
            "solange der Schub läuft, weiter verwerfen",
            TsJoinPolicy.skipRemapPreroll(
                skippedMediaMs = 90_000,
                wallDeltaMs = 0,
                intervalMediaMs = 0,
                bufferedMs = 8_000,
                burstConfirmed = true,
            ),
        )
    }

    @Test fun overflowIsDiscardedPastTargetPlusMargin() {
        assertFalse(TsJoinPolicy.shouldDiscardOverflow(10_000, 0, 10_000))
        assertFalse(TsJoinPolicy.shouldDiscardOverflow(8_000, 5_000, 10_000))
        assertTrue(TsJoinPolicy.shouldDiscardOverflow(12_000, 3_000, 10_000))
        assertTrue(TsJoinPolicy.shouldDiscardOverflow(26_400, 0, 10_000))
        assertFalse("ohne Ziel nicht kappen", TsJoinPolicy.shouldDiscardOverflow(26_400, 0, 0))
    }
}
