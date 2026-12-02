package de.dgstudios.iptvstream.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTsJoinTest {
    @Test
    fun productionJoinKeepsOnlyLastPtsAndNoHistory() {
        val join = LiveTsJoin()
        join.onDelivered(256, 90_000L)
        join.onDelivered(256, 180_000L)
        join.onDelivered(257, 91_000L)
        assertTrue("Wiedergabe speichert keinen PTS-Verlauf", join.delivered().isEmpty())
        assertEquals(180_000L, join.lastPts(256))
        assertEquals(91_000L, join.lastPts(257))
        assertEquals(180_000L, join.lastPts())
    }

    @Test
    fun testJoinRingBufferIsBounded() {
        val join = LiveTsJoin.forTests(deliveredLimit = 3)
        join.onDelivered(256, 1L)
        join.onDelivered(256, 2L)
        join.onDelivered(256, 3L)
        join.onDelivered(256, 4L)
        assertEquals(listOf(256 to 2L, 256 to 3L, 256 to 4L), join.delivered())
        assertEquals(4L, join.lastPts(256))
    }
}
