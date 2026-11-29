package de.dgstudios.iptvstream.core.player

import androidx.media3.common.C
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import android.net.Uri
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.PTS_HZ
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.UNSET
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.ptsAhead
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.ptsMs
import de.dgstudios.iptvstream.core.player.TsOverlapSkipDataSource.Companion.TS_PACKET
import de.dgstudios.iptvstream.core.player.TsOverlapSkipDataSource.Companion.TS_SYNC
import de.dgstudios.iptvstream.core.player.TsOverlapSkipDataSource.Companion.readPesPts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TsOverlapSkipDataSourceTest {
    private val ts = javaClass.getResource("/live10s.ts")!!.readBytes()

    @Test fun ptsMatchesTheFile() {
        val first = ts.copyOfRange(3 * TS_PACKET, 4 * TS_PACKET)
        assertEquals(128090L, readPesPts(first))
    }

    @Test fun ptsAheadHandlesWrap() {
        val mask = LiveTsJoin.PTS_MASK
        assertEquals(100L, ptsAhead(100, 0))
        assertEquals(-100L, ptsAhead(0, 100))
        assertEquals(10L, ptsAhead(9, mask - 0)) // 9 is ahead of wrap-1? 9 - (2^33-1)
        // last PTS and first after wrap
        assertEquals(5L, ptsAhead(4, mask))
        assertEquals(-5L, ptsAhead(mask - 4, 0))
    }

    @Test fun withoutArmTheWholeFileIsPassedThrough() {
        val join = LiveTsJoin()
        val out = readAll(ts, join)
        assertEquals(ts.size, out.size)
        assertEquals(ts.toList(), out.toList())
        assertEquals(LiveTsJoin.NONE, visibleOutcome(join))
    }

    @Test fun overlappingStartIsDroppedUntilPreviousEnd() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        val last = join.lastPts()
        assertTrue("erste Hälfte hat PTS", last != UNSET)
        join.arm()
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(ts), join)
        src.open(DataSpec(Uri.EMPTY))
        val out = drain(src)
        src.close()
        assertTrue(join.joined())
        assertTrue("etwas übersprungen", src.skippedPackets > 10)
        assertTrue(
            "erster gelieferter Inhalt liegt am oder hinter dem alten Ende (first=${src.firstDeliveredPts}, last=$last, ${ptsMs(ptsAhead(src.firstDeliveredPts, last))} ms)",
            src.firstDeliveredPts != UNSET && ptsAhead(src.firstDeliveredPts, last) >= -90_000 / 10,
        )
        // Ausgabe kürzer als die ganze Datei, aber länger als ein kurzes Reststück
        assertTrue("Ausgabe ${out.size} nach Hälfte ${half}", out.size in (ts.size / 5)..(ts.size * 3 / 4))
        // Beginn der Ausgabe ist ein gültiges TS
        assertEquals(0x47, out[0].toInt() and 0xFF)
        assertTrue("PAT bleibt erhalten", (0 until out.size step TS_PACKET).any { pid(out, it) == 0 })
        assertNoPtsRewind(join)
    }

    @Test fun deliveredPtsMustNotGoBackwardsAcrossAChain() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        join.arm()
        readAll(ts, join)
        assertTrue(join.joined())
        assertNoPtsRewind(join)
    }

    @Test fun replayWithoutSkipWouldRewindPts() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        // absichtlich nicht arm(): die zweite Lieferung beginnt vorn – der Test muss das erkennen.
        readAll(ts, join)
        assertTrue("ohne Überspringen muss ein PTS-Rücksprung erkennbar sein", hasPtsRewind(join))
    }

    @Test fun newDecoderWaitsForKeyframeAndReportsGap() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        val last = join.lastPts()
        join.arm(sameStream = false)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(ts), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue(join.joined())
        val gap = join.keyframeGapMs()
        assertTrue(
            "neuer Decoder wartet aufs Schlüsselbild (Lücke $gap ms, typisch 0,2–1 s bei 1-s-GOP)",
            gap in 200L..1_100L,
        )
        assertTrue(src.firstDeliveredPts != UNSET && ptsAhead(src.firstDeliveredPts, last) >= 0)
        assertNoPtsRewind(join)
    }

    @Test fun sameStreamDoesNotWaitForNextKeyframe() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        val last = join.lastPts()
        join.arm(sameStream = true)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(ts), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue(join.joined())
        assertEquals(0L, join.keyframeGapMs())
        val gap = ptsMs(ptsAhead(src.firstDeliveredPts, last))
        assertTrue(
            "im selben Strom sofort nach der letzten PTS weiter (Lücke $gap ms, nicht bis zum nächsten Schlüsselbild)",
            src.firstDeliveredPts != UNSET && gap in 0L..200L,
        )
        assertNoPtsRewind(join)
    }


    @Test fun droppedOverlapDoesNotMoveLastPts() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        val last = join.lastPts()
        // Nur der frühe Vorlauf (deutlich vor dem alten Ende): darf lastPts nicht zurücksetzen.
        val head = ts.copyOf((ts.size / 10) / TS_PACKET * TS_PACKET)
        join.arm(sameStream = true)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(head), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertEquals("verworfener Vorlauf darf die gemerkte PTS nicht verschieben", last, join.lastPts())
        assertEquals(UNSET, src.firstDeliveredPts)
    }

    @Test fun sameStreamMismatchRemapsPtsContinuously() {
        val join = LiveTsJoin()
        readAll(ts, join)
        val lastBeforeArm = join.lastPts()
        join.arm(sameStream = true)
        val shifted = TsClockAlign.shiftAll(ts, 3L * 3600 * 90_000)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(shifted), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue("neue Zeitachse soll im selben Strom angeglichen werden", join.remapped())
        assertTrue(src.ptsOffset != 0L)
        assertTrue(src.firstDeliveredPts != UNSET)
        val gap = ptsMs(ptsAhead(src.firstDeliveredPts, lastBeforeArm))
        assertTrue(
            "erste angeglichene PTS liegt knapp hinter dem alten Ende (Lücke $gap ms)",
            gap in 0L..80L,
        )
        assertNoPtsRewind(join)
        val audio = setOf(257)
        assertTrue("Testdatei muss Ton-PTS (PID 257) liefern", join.delivered().any { it.first == 257 })
        assertTrue(
            "Ton-PTS darf über den Anschluss keine Lücke > ${AudioGapDetector.MAX_OK_MS} ms haben (war ${AudioGapDetector.largestGapMs(join.delivered(), audio)} ms)",
            !AudioGapDetector.hasGap(join.delivered(), audio),
        )
    }

    @Test fun longSameClockPrerollIsDroppedNotRemapped() {
        val step = measuredStepPts()
        val longTs = stitch(ts, step, 4) // etwa 40 s
        val join = LiveTsJoin()
        readAll(longTs, join)
        val last = join.lastPts()
        join.arm(sameStream = true)
        // Dieselbe 40-s-Datei noch einmal: Vorlauf länger als die alten 20 s.
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(longTs), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertFalse("30–40 s Vorlauf auf derselben Uhr darf nicht als neue Zeitachse gelten", join.remapped())
        assertEquals("schon gesehener Vorlauf darf nicht an den Player", UNSET, src.firstDeliveredPts)
        assertTrue(src.skippedPackets > 10)
        assertEquals(last, join.lastPts())
    }

    @Test fun longSameClockPrerollThenNewTailIsJoined() {
        val step = measuredStepPts()
        val oldTs = stitch(ts, step, 4)
        val newTs = stitch(ts, step, 4, start = 1) // 30 s Überlappung, 10 s neu
        val join = LiveTsJoin()
        readAll(oldTs, join)
        val last = join.lastPts()
        join.arm(sameStream = true)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(newTs), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue(join.joined())
        assertFalse(join.remapped())
        assertTrue(src.firstDeliveredPts != UNSET && ptsAhead(src.firstDeliveredPts, last) >= -PTS_HZ / 10)
        assertNoPtsRewind(join)
    }

    @Test fun newClockBurstPrerollIsNotReplayedWhenBufferHealthy() {
        var now = 0L
        val join = LiveTsJoin()
        readAll(ts, join)
        val last = join.lastPts()
        join.arm(sameStream = true, bufferedMs = 8_000)
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val shift = 3L * 3600 * 90_000
        val preroll = TsClockAlign.shiftAll(ts.copyOf(half), shift)
        val tail = TsClockAlign.shiftAll(ts.copyOfRange(half, ts.size), shift)
        val src = TsOverlapSkipDataSource(
            SwitchDataSource(preroll, tail) { now += 500 },
            join,
            clock = { now },
        )
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue("neue Zeitachse bleibt im selben Strom", join.remapped())
        assertTrue("Vorlauf-Schub muss verworfen werden", src.skippedPackets > 10)
        assertTrue(src.firstDeliveredPts != UNSET)
        val gap = ptsMs(ptsAhead(src.firstDeliveredPts, last))
        assertTrue("erste durchgereichte PTS liegt knapp hinter dem alten Ende (Lücke $gap ms)", gap in 0L..80L)
        assertNoPtsRewind(join)
    }

    @Test fun ac3PrivateStreamPtsIsRead() {
        val pts = 90_000L * 12 + 1234
        val pkt = pesPacket(streamId = 0xBD, pts = pts)
        assertEquals(pts, readPesPts(pkt))
    }

    @Test fun wrapPassesNonTsThroughUnchanged() {
        val mp4 = javaClass.getResource("/clip2s.mp4")!!.readBytes()
        val playlist = javaClass.getResource("/hls/index.m3u8")!!.readBytes()
        val mkv = javaClass.getResource("/clip2s.mkv")!!.readBytes()
        val join = LiveTsJoin()
        for ((name, bytes) in listOf("mp4" to mp4, "mkv" to mkv, "hls" to playlist)) {
            val pass = TsOverlapSkipDataSource.wrap(ByteArrayDataSource(bytes), join, liveTs = false)
            pass.open(DataSpec(Uri.EMPTY))
            val out = drainAny(pass)
            pass.close()
            assertEquals("$name muss unverändert durch den Filter-Schalter", bytes.toList(), out.toList())
        }
    }

    @Test fun skipperWouldDestroyNonTs() {
        val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n".toByteArray()
        val join = LiveTsJoin()
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(playlist), join)
        src.open(DataSpec(Uri.EMPTY))
        val out = drain(src)
        src.close()
        assertTrue("ohne Schalter würde der Filter die Playlist zerlegen", out.isEmpty() || !out.contentEquals(playlist))
    }

    @Test fun unrelatedPtsAreNotSkipped() {
        val join = LiveTsJoin()
        readAll(ts, join)
        // So tun, als käme die nächste Verbindung von einer ganz anderen Zeitachse
        val last = join.lastPts()
        join.shiftLastPts(3L * 3600 * 90_000)
        join.arm()
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(ts), join)
        src.open(DataSpec(Uri.EMPTY))
        val out = drain(src)
        src.close()
        assertTrue(join.mismatch())
        assertEquals(ts.size, out.size)
        assertEquals(0, src.skippedPackets)
    }

    private fun readAll(bytes: ByteArray, join: LiveTsJoin): ByteArray {
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(bytes), join)
        src.open(DataSpec(Uri.EMPTY))
        val out = drain(src)
        src.close()
        return out
    }

    private fun drain(src: TsOverlapSkipDataSource): ByteArray = drainAny(src)

    private fun drainAny(src: androidx.media3.datasource.DataSource): ByteArray {
        val buf = ByteArray(16 * 1024)
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val n = src.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            if (n > 0) out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun pesPacket(streamId: Int, pts: Long, pid: Int = 0x110): ByteArray {
        val pkt = ByteArray(TS_PACKET) { 0xFF.toByte() }
        pkt[0] = TS_SYNC
        pkt[1] = (0x40 or ((pid shr 8) and 0x1F)).toByte()
        pkt[2] = (pid and 0xFF).toByte()
        pkt[3] = 0x10
        pkt[4] = 0; pkt[5] = 0; pkt[6] = 1
        pkt[7] = streamId.toByte()
        pkt[8] = 0; pkt[9] = 8
        pkt[10] = 0x80.toByte()
        pkt[11] = 0x80.toByte()
        pkt[12] = 5
        fun u(v: Long) = (v and 0xFF).toByte()
        pkt[13] = u(((pts shr 30) and 0x07L) shl 1 or 1)
        pkt[14] = u(pts shr 22)
        pkt[15] = u(((pts shr 15) and 0x7FL) shl 1 or 1)
        pkt[16] = u(pts shr 7)
        pkt[17] = u((pts and 0x7FL) shl 1 or 1)
        return pkt
    }

    private fun measuredStepPts(): Long {
        val probe = LiveTsJoin()
        readAll(ts, probe)
        val first = firstPts(ts)
        val span = ptsAhead(probe.lastPts(), first)
        return span.coerceAtLeast(PTS_HZ) + PTS_HZ / 10
    }

    private fun firstPts(data: ByteArray): Long {
        var i = 0
        while (i + TS_PACKET <= data.size) {
            val pts = readPesPts(data.copyOfRange(i, i + TS_PACKET))
            if (pts != UNSET) return pts
            i += TS_PACKET
        }
        return UNSET
    }

    private fun stitch(unit: ByteArray, stepPts: Long, copies: Int, start: Int = 0): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for (i in start until start + copies) out.write(TsClockAlign.shiftAll(unit, i * stepPts))
        return out.toByteArray()
    }

    private class SwitchDataSource(
        private val first: ByteArray,
        private val second: ByteArray,
        private val onSwitch: () -> Unit,
    ) : androidx.media3.datasource.DataSource {
        private var data = first
        private var pos = 0
        private var switched = false
        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {}
        override fun open(dataSpec: DataSpec): Long {
            data = first
            pos = 0
            switched = false
            return first.size.toLong()
        }
        override fun getUri() = Uri.EMPTY
        override fun close() {}
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (pos >= data.size) {
                if (!switched) {
                    switched = true
                    onSwitch()
                    data = second
                    pos = 0
                }
            }
            if (pos >= data.size) return C.RESULT_END_OF_INPUT
            val n = minOf(length, data.size - pos)
            System.arraycopy(data, pos, buffer, offset, n)
            pos += n
            return n
        }
    }

    private fun pid(data: ByteArray, i: Int): Int =
        ((data[i + 1].toInt() and 0x1F) shl 8) or (data[i + 2].toInt() and 0xFF)

    private fun visibleOutcome(join: LiveTsJoin): Int = when {
        join.joined() -> LiveTsJoin.JOINED
        join.remapped() -> LiveTsJoin.REMAPPED
        join.mismatch() -> LiveTsJoin.MISMATCH
        join.shouldSeekToLiveEdge() -> LiveTsJoin.ARMED
        else -> LiveTsJoin.NONE
    }

    companion object {
        fun hasPtsRewind(join: LiveTsJoin): Boolean {
            val last = HashMap<Int, Long>()
            for ((pid, pts) in join.delivered()) {
                val prev = last[pid]
                if (prev != null && ptsAhead(pts, prev) < -LiveTsJoin.PTS_HZ / 10) return true
                last[pid] = pts
            }
            return false
        }

        fun assertNoPtsRewind(join: LiveTsJoin) {
            val last = HashMap<Int, Long>()
            for ((pid, pts) in join.delivered()) {
                val prev = last[pid]
                if (prev != null) {
                    val ahead = ptsAhead(pts, prev)
                    assertTrue(
                        "PTS springt zurück pid=$pid um ${ptsMs(-ahead)} ms (von $prev nach $pts)",
                        ahead >= -LiveTsJoin.PTS_HZ / 10,
                    )
                }
                last[pid] = pts
            }
            assertTrue("es müssen PTS angekommen sein", last.isNotEmpty())
        }
    }
}
