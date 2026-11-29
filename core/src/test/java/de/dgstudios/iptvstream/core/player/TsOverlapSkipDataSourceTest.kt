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
        assertTrue("erstes Videopaket der Testdatei ist ein Schlüsselbild", TsOverlapSkipDataSource.isVideoKeyframe(first))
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

    @Test fun sameStreamResumesAtKeyframeAndCutsAudio() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        val before = join.delivered().size
        readAll(ts.copyOf(half), join)
        val seeded = join.delivered().size
        val last = join.lastPts()
        join.arm(sameStream = true)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(ts), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue(join.joined())
        val gap = ptsMs(ptsAhead(src.firstDeliveredPts, last))
        assertTrue(
            "im selben Strom am nächsten Schlüsselbild nach der letzten PTS weiter (Lücke $gap ms)",
            src.firstDeliveredPts != UNSET && gap in 0L..1_100L,
        )
        val fresh = join.delivered().drop(seeded)
        val firstVideo = fresh.firstOrNull { it.first == 256 }?.second
        assertTrue("Anschluss beginnt mit Video", firstVideo != null)
        assertEquals("erster durchgereichter PTS ist das Videoschlüsselbild", firstVideo, src.firstDeliveredPts)
        assertTrue(
            "Ton vor dem Schlüsselbild darf nicht durch",
            fresh.none { it.first == 257 && ptsAhead(it.second, firstVideo!!) < -PTS_HZ / 10 },
        )
        assertNoPtsRewind(join)
        assertEquals("vor dem Anschluss nichts anfassen", before, 0)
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
        assertTrue("erste durchgereichte PTS liegt am Schlüsselbild hinter dem alten Ende (Lücke $gap ms)", gap in 0L..1_100L)
        assertNoPtsRewind(join)
    }

    @Test fun onePidAheadDoesNotReleaseOtherPidPreroll() {
        val video = 256
        val audio = 257
        val join = LiveTsJoin()
        join.onDelivered(video, 90_000L)
        join.onDelivered(audio, 90_000L)
        join.arm(sameStream = true)
        val packets = arrayOf(
            pesPacket(streamId = 0xC0, pts = 91_000L, pid = audio),
            pesPacket(streamId = 0xE0, pts = 10_000L, pid = video),
            pesPacket(streamId = 0xE0, pts = 20_000L, pid = video),
            pesPacket(streamId = 0xC0, pts = 99_000L, pid = audio),
            pesPacket(streamId = 0xE0, pts = 100_000L, pid = video, rai = true),
            pesPacket(streamId = 0xC0, pts = 101_000L, pid = audio),
        )
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(concat(*packets)), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue(join.joined())
        assertFalse(join.remapped())
        val videoPts = join.delivered().filter { it.first == video }.map { it.second }.filter { it != 90_000L }
        val audioPts = join.delivered().filter { it.first == audio }.map { it.second }.filter { it != 90_000L }
        assertEquals("Videovorlauf darf nicht durch, erst das Schlüsselbild nach der letzten PTS", listOf(100_000L), videoPts)
        assertEquals("Ton deutlich vor dem Schlüsselbild muss weg, knapp davor und danach weiter", listOf(99_000L, 101_000L), audioPts)
        assertTrue(src.skippedPackets >= 2)
    }

    @Test fun packetsWithoutPtsAreHeldUntilPidIsPastLastPts() {
        val video = 256
        val join = LiveTsJoin()
        join.onDelivered(video, 90_000L)
        join.arm(sameStream = true)
        val noPts = pesPacket(streamId = 0xE0, pts = 10_000L, pid = video)
        // PUSI-Bit löschen, damit keine PTS gelesen wird.
        noPts[1] = (noPts[1].toInt() and 0xBF).toByte()
        val late = pesPacket(streamId = 0xE0, pts = 10_000L, pid = video)
        val after = pesPacket(streamId = 0xE0, pts = 100_000L, pid = video, rai = true)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(concat(noPts, late, after)), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        val videoPts = join.delivered().filter { it.first == video }.map { it.second }.filter { it != 90_000L }
        assertEquals(listOf(100_000L), videoPts)
        assertTrue(src.skippedPackets >= 2)
    }

    @Test fun prerollLengthsOnSameAndNewClock() {
        val step = measuredStepPts()
        for (seconds in listOf(10, 30, 60, 90)) {
            val copies = (seconds + 9) / 10
            val oldTs = stitch(ts, step, copies)
            val newTs = stitch(ts, step, copies, start = 1)
            val same = LiveTsJoin()
            readAll(oldTs, same)
            val last = same.lastPts()
            same.arm(sameStream = true)
            val sameSrc = TsOverlapSkipDataSource(ByteArrayDataSource(stitch(ts, step, copies)), same)
            sameSrc.open(DataSpec(Uri.EMPTY))
            drain(sameSrc)
            sameSrc.close()
            assertFalse("$seconds s gleicher Vorlauf darf nicht angeglichen werden", same.remapped())
            assertEquals("$seconds s schon gesehen: nichts durchreichen", UNSET, sameSrc.firstDeliveredPts)

            val join = LiveTsJoin()
            readAll(oldTs, join)
            join.arm(sameStream = true)
            val tailSrc = TsOverlapSkipDataSource(ByteArrayDataSource(newTs), join)
            tailSrc.open(DataSpec(Uri.EMPTY))
            drain(tailSrc)
            tailSrc.close()
            assertTrue("$seconds s Überlappung plus neuer Rest muss anschließen", join.joined())
            assertFalse(join.remapped())
            assertTrue(tailSrc.firstDeliveredPts != UNSET && ptsAhead(tailSrc.firstDeliveredPts, last) >= -PTS_HZ / 10)
            assertNoPtsRewind(join)
            assertTrue("$seconds s Vorlauf muss verworfen werden (war ${join.discardedMs()} ms)", join.discardedMs() >= (seconds - 15) * 1000L)

            var now = 0L
            val clockJoin = LiveTsJoin()
            readAll(ts, clockJoin)
            val clockLast = clockJoin.lastPts()
            clockJoin.arm(sameStream = true, bufferedMs = 8_000)
            val shift = 3L * 3600 * 90_000
            val shifted = TsClockAlign.shiftAll(stitch(ts, step, copies), shift)
            val cut = (shifted.size - ts.size / 2) / TS_PACKET * TS_PACKET
            val preroll = shifted.copyOf(cut.coerceAtLeast(ts.size / 2 / TS_PACKET * TS_PACKET))
            val tail = shifted.copyOfRange(preroll.size, shifted.size)
            val src = TsOverlapSkipDataSource(
                SwitchDataSource(preroll, tail) { now += 500 },
                clockJoin,
                clock = { now },
            )
            src.open(DataSpec(Uri.EMPTY))
            drain(src)
            src.close()
            assertTrue("$seconds s neue Uhr bleibt im selben Strom", clockJoin.remapped())
            assertTrue("$seconds s Schub einer neuen Uhr muss verworfen werden", src.skippedPackets > 10)
            assertTrue(src.firstDeliveredPts != UNSET)
            val gap = ptsMs(ptsAhead(src.firstDeliveredPts, clockLast))
            assertTrue("$seconds s neue Uhr: erste PTS am Schlüsselbild hinter dem alten Ende (Lücke $gap ms)", gap in 0L..1_100L)
            assertNoPtsRewind(clockJoin)
        }
    }

    @Test fun overflowAfterJoinIsNotPunchedMidGop() {
        val half = ts.size / 2 / TS_PACKET * TS_PACKET
        val join = LiveTsJoin()
        readAll(ts.copyOf(half), join)
        val seeded = join.delivered().size
        join.arm(sameStream = true, bufferedMs = 12_000, targetMs = 10_000)
        val src = TsOverlapSkipDataSource(ByteArrayDataSource(ts), join)
        src.open(DataSpec(Uri.EMPTY))
        drain(src)
        src.close()
        assertTrue(join.joined() || join.remapped())
        assertTrue(src.firstDeliveredPts != UNSET)
        val fresh = ptsMs(ptsAhead(join.lastPts(), src.firstDeliveredPts).coerceAtLeast(0L))
        assertTrue(
            "nach dem Schlüsselbild den Rest der Bildgruppe durchreichen, nicht mitten drin verwerfen (durchgereicht $fresh ms)",
            fresh >= 2_000L,
        )
        assertTrue("es muss nach dem Anschluss noch etwas angekommen sein", join.delivered().size > seeded)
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


    private fun concat(vararg packets: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for (p in packets) out.write(p)
        return out.toByteArray()
    }

    private fun pesPacket(streamId: Int, pts: Long, pid: Int = 0x110, rai: Boolean = false): ByteArray {
        val pkt = ByteArray(TS_PACKET) { 0xFF.toByte() }
        pkt[0] = TS_SYNC
        pkt[1] = (0x40 or ((pid shr 8) and 0x1F)).toByte()
        pkt[2] = (pid and 0xFF).toByte()
        val pes: Int
        if (rai) {
            pkt[3] = 0x30
            pkt[4] = 1
            pkt[5] = 0x40
            pes = 6
        } else {
            pkt[3] = 0x10
            pes = 4
        }
        pkt[pes] = 0; pkt[pes + 1] = 0; pkt[pes + 2] = 1
        pkt[pes + 3] = streamId.toByte()
        pkt[pes + 4] = 0; pkt[pes + 5] = 8
        pkt[pes + 6] = 0x80.toByte()
        pkt[pes + 7] = 0x80.toByte()
        pkt[pes + 8] = 5
        fun u(v: Long) = (v and 0xFF).toByte()
        pkt[pes + 9] = u(((pts shr 30) and 0x07L) shl 1 or 1)
        pkt[pes + 10] = u(pts shr 22)
        pkt[pes + 11] = u(((pts shr 15) and 0x7FL) shl 1 or 1)
        pkt[pes + 12] = u(pts shr 7)
        pkt[pes + 13] = u((pts and 0x7FL) shl 1 or 1)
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
