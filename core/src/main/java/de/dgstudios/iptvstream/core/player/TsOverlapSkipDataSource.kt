package de.dgstudios.iptvstream.core.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.KEYFRAME_WAIT_PTS
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.UNSET
import de.dgstudios.iptvstream.core.player.LiveTsJoin.Companion.ptsAhead

/**
 * Liest einen MPEG-TS-Strom und verwirft am Anfang einer neuen Verbindung schon gesehenen Vorlauf:
 * Je Spur (PID) werden PES-Pakete mit PTS ≤ der letzten schon geladenen PTS dieser Spur nicht
 * an den Player weitergegeben. PAT und PMT bleiben immer erhalten. Bilder und Ton der neuen
 * Verbindung beginnen erst ab dem Anschluss. Im selben Strom (nahtlose Neuöffnung) geht es sofort nach der letzten PTS weiter; ein neuer Decoder beginnt am nächsten Schlüsselbild.
 * So zählt der Puffer nur neues Material, und schon Gesehenes wird nicht noch einmal gespielt.
 *
 * Passen die Zeitstempel nicht zur alten Verbindung, wird im selben Strom die PTS-Basis
 * an die laufende Uhr angeglichen (PTS, DTS und PCR), sodass Decoder und AudioSink nicht neu starten.
 * Nur wenn das Angleichen nicht möglich ist, endet der Strom und der Player hängt ein neues Stück an.
 */
@UnstableApi
class TsOverlapSkipDataSource(
    private val upstream: DataSource,
    private val join: LiveTsJoin,
    private val clock: () -> Long = { android.os.SystemClock.elapsedRealtime() },
) : DataSource {
    private val packet = ByteArray(TS_PACKET)
    private val syncScratch = ByteArray(TS_PACKET)
    private var packetFill = 0
    private var unsynced = true
    private val out = ByteArray(TS_PACKET * 64)
    private var outBuf = out
    private var outStart = 0
    private var outEnd = 0
    private var skipUntil = emptyMap<Int, Long>()
    private val droppingPid = HashSet<Int>()
    private var skipMode = SkipMode.PASS
    private val psiPids = HashSet<Int>().apply { addAll(ALWAYS_PSI) }
    private val videoPids = HashSet<Int>()
    private val held = ArrayList<ByteArray>(32)
    private var heldFromPts = UNSET
    /** Erste an den Player abgegebene Medien-PTS dieser Öffnung (Tests). */
    var firstDeliveredPts: Long = UNSET
        private set
    var skippedPackets: Int = 0
        private set
    /** Offset, mit dem eine neue PTS-Basis an die laufende Zeitachse angeglichen wird. 0 = aus. */
    var ptsOffset: Long = 0L
        private set
    private var alignClock = false
    private var alignFirstRawPts = UNSET
    private var alignTargetPts = UNSET
    private var alignStartWall = 0L
    private var alignLastWall = 0L
    private var alignLastRawPts = UNSET
    private var alignBurstConfirmed = false
    private val alignHeld = ArrayList<ByteArray>(32)

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        packetFill = 0
        unsynced = true
        outBuf = out
        outStart = 0
        outEnd = 0
        held.clear()
        heldFromPts = UNSET
        firstDeliveredPts = UNSET
        skippedPackets = 0
        ptsOffset = 0L
        alignClock = false
        alignFirstRawPts = UNSET
        alignTargetPts = UNSET
        alignStartWall = 0L
        alignLastWall = 0L
        alignLastRawPts = UNSET
        alignBurstConfirmed = false
        alignHeld.clear()
        psiPids.clear()
        psiPids.addAll(ALWAYS_PSI)
        videoPids.clear()
        droppingPid.clear()
        skipUntil = join.takeSkipUntil()
        skipMode = if (skipUntil.isEmpty()) SkipMode.PASS else SkipMode.DECIDE
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (outEnd - outStart == 0) {
            val n = fillPacket()
            if (n == C.RESULT_END_OF_INPUT) {
                if (skipMode == SkipMode.ALIGN_HOLD || skipMode == SkipMode.ALIGN_SKIP) {
                    // Vorlauf einer neuen Zeitachse nicht nachträglich durchreichen.
                    alignHeld.clear()
                    held.clear()
                } else {
                    flushHeld(keepFromKeyframe = false)
                }
                if (outEnd - outStart == 0) return C.RESULT_END_OF_INPUT
                break
            }
            if (n == 0) return 0
            try {
                processPacket()
            } catch (_: Exception) {
                // Filter oder Zeitstempel-Umrechnung darf die Wiedergabe nie abbrechen:
                // das rohe Paket wie ohne Filter durchreichen (Verhalten wie vor sw5).
                alignClock = false
                skipMode = SkipMode.PASS
                emit(packet)
            }
        }
        val n = minOf(length, outEnd - outStart)
        System.arraycopy(outBuf, outStart, buffer, offset, n)
        outStart += n
        if (outStart == outEnd) {
            outStart = 0
            outEnd = 0
        }
        return n
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        packetFill = 0
        outStart = 0
        outEnd = 0
        held.clear()
        alignHeld.clear()
        upstream.close()
    }

    private fun fillPacket(): Int {
        // Nach einem Sync-Verlust Bytes verwerfen, bis 0x47 an einer Paketgrenze sitzt.
        // In Blöcken lesen, kein neues Byte-Array pro Byte.
        if (unsynced && packetFill == 0) {
            while (true) {
                val r = upstream.read(syncScratch, 0, syncScratch.size)
                if (r == C.RESULT_END_OF_INPUT) return C.RESULT_END_OF_INPUT
                if (r == 0) return 0
                var i = 0
                while (i < r && syncScratch[i] != TS_SYNC) i++
                if (i < r) {
                    val keep = r - i
                    System.arraycopy(syncScratch, i, packet, 0, keep)
                    packetFill = keep
                    unsynced = false
                    break
                }
            }
        }
        while (packetFill < TS_PACKET) {
            val r = upstream.read(packet, packetFill, TS_PACKET - packetFill)
            if (r == C.RESULT_END_OF_INPUT) {
                packetFill = 0
                unsynced = true
                return C.RESULT_END_OF_INPUT
            }
            if (r == 0) return 0
            packetFill += r
        }
        if (packet[0] != TS_SYNC) {
            packetFill = 0
            unsynced = true
            return fillPacket()
        }
        packetFill = 0
        return TS_PACKET
    }

    private fun processPacket() {
        val pid = ((packet[1].toInt() and 0x1F) shl 8) or (packet[2].toInt() and 0xFF)
        if (pid == 0) readPat(packet)
        var pts = readPesPts(packet)
        val streamId = readStreamId(packet)
        if (streamId in 0xE0..0xEF) videoPids.add(((packet[1].toInt() and 0x1F) shl 8) or (packet[2].toInt() and 0xFF))
        val rai = hasRai(packet)
        if (alignClock) {
            pts = TsClockAlign.rewritePacket(packet, ptsOffset)
        }

        when (skipMode) {
            SkipMode.PASS -> deliver(packet, pts)
            SkipMode.DECIDE -> decide(pid, pts)
            SkipMode.DROP -> dropOrHold(pid, pts, rai, streamId)
            SkipMode.KEYFRAME -> dropOrHold(pid, pts, rai, streamId)
            SkipMode.ALIGN_HOLD, SkipMode.ALIGN_SKIP -> holdOrSkipAlign(pid, pts)
        }
    }

    private fun decide(pid: Int, pts: Long) {
        if (pts == UNSET) {
            emit(packet)
            return
        }
        val target = skipUntil[pid]
        if (target == null) {
            // Spur ohne Vergleichswert: durchlassen, Entscheidung an einer bekannten Spur.
            emit(packet)
            return
        }
        val ahead = ptsAhead(pts, target)
        when {
            TsJoinPolicy.isSameClockContinue(ahead) -> {
                // Dieselbe Uhr, die Spur beginnt knapp hinter dem alten Ende.
                startAfterJoin(pid, pts, hasRai(packet), readStreamId(packet))
            }
            TsJoinPolicy.isSameClockOverlap(ahead) -> {
                skipMode = SkipMode.DROP
                if (isPsi(pid)) emit(packet) else { droppingPid.add(pid); skippedPackets++ }
            }
            else -> {
                // Sprung größer als der typische Vorlauf: neue Zeitachse, nicht der 33-Bit-Umschlag.
                if (join.sameStream()) {
                    startClockAlign(pid, pts, target)
                    return
                }
                skipMode = SkipMode.PASS
                join.markMismatch()
                deliver(packet, pts)
            }
        }
    }

    private fun dropOrHold(pid: Int, pts: Long, rai: Boolean, streamId: Int) {
        if (isPsi(pid)) {
            emit(packet)
            return
        }
        val target = skipUntil[pid]
        val pusi = (packet[1].toInt() and 0x40) != 0
        if (pts != UNSET && target != null && TsJoinPolicy.isSameClockOverlap(ptsAhead(pts, target))) {
            droppingPid.add(pid)
            skippedPackets++
            return
        }
        if (pusi && pts != UNSET && (target == null || ptsAhead(pts, target) > 0)) {
            droppingPid.remove(pid)
        }
        if (!pusi && pid in droppingPid) {
            skippedPackets++
            return
        }
        if (pts != UNSET && skipMode == SkipMode.DROP && (target == null || ptsAhead(pts, target) > 0)) {
            startAfterJoin(pid, pts, rai, streamId)
            return
        }
        if (skipMode == SkipMode.KEYFRAME) {
            val videoTarget = videoPids.firstOrNull()?.let { skipUntil[it] } ?: target
            val videoKey = rai && (pid in videoPids || streamId in 0xE0..0xEF) &&
                (pts == UNSET || videoTarget == null || ptsAhead(pts, videoTarget) >= 0)
            if (videoKey || (pts != UNSET && videoTarget != null && ptsAhead(pts, videoTarget) >= KEYFRAME_WAIT_PTS)) {
                held.clear()
                skipMode = SkipMode.PASS
                droppingPid.clear()
                val gap = if (pts != UNSET && videoTarget != null) ptsAhead(pts, videoTarget).coerceAtLeast(0L) else 0L
                join.markJoined(gap)
                deliver(packet, pts)
                return
            }
            held += packet.copyOf()
            if (pts != UNSET && ptsAhead(pts, heldFromPts) >= KEYFRAME_WAIT_PTS) {
                flushHeld(keepFromKeyframe = false)
                skipMode = SkipMode.PASS
                droppingPid.clear()
                join.markJoined(KEYFRAME_WAIT_PTS)
            }
            return
        }
        skippedPackets++
    }

    /**
     * Neue PTS-Basis im selben Strom. Wenn schon Puffer da ist, zuerst einen Vorlauf-Schub
     * verwerfen (sonst wird schon Gesehenes nach dem Angleichen erneut abgespielt).
     * Erst danach liegt die erste durchgereichte PTS knapp hinter der letzten ausgegebenen.
     */
    private fun startClockAlign(pid: Int, rawPts: Long, lastPts: Long) {
        if (join.bufferedMs() >= TsJoinPolicy.MIN_BUFFER_TO_SKIP_MS) {
            alignFirstRawPts = rawPts
            alignTargetPts = lastPts
            alignStartWall = clock()
            alignLastWall = alignStartWall
            alignLastRawPts = rawPts
            alignBurstConfirmed = false
            alignHeld.clear()
            skipMode = SkipMode.ALIGN_HOLD
            holdOrSkipAlign(pid, rawPts)
            return
        }
        beginRemap(rawPts, lastPts)
    }

    private fun holdOrSkipAlign(pid: Int, rawPts: Long) {
        if (isPsi(pid)) {
            emit(packet)
            return
        }
        val now = clock()
        val wall = now - alignStartWall
        val dtWall = now - alignLastWall
        if (rawPts != UNSET) {
            val media = TsJoinPolicy.mediaMsSince(alignFirstRawPts, rawPts)
            if (!alignBurstConfirmed && TsJoinPolicy.isBurst(media, wall)) {
                alignBurstConfirmed = true
                skippedPackets += alignHeld.size
                alignHeld.clear()
                skipMode = SkipMode.ALIGN_SKIP
            }
            if (alignBurstConfirmed) {
                val interval = if (alignLastRawPts == UNSET) 0L else TsJoinPolicy.mediaMsSince(alignLastRawPts, rawPts)
                val still = TsJoinPolicy.skipRemapPreroll(media, dtWall, interval, join.bufferedMs(), true)
                alignLastWall = now
                alignLastRawPts = rawPts
                if (still) {
                    skippedPackets++
                    return
                }
                beginRemap(rawPts, alignTargetPts)
                return
            }
            alignLastWall = now
            alignLastRawPts = rawPts
            if (wall >= TsJoinPolicy.BURST_EVIDENCE_MS || media >= TsJoinPolicy.BURST_EVIDENCE_MS) {
                flushAlignHoldThenRemap()
                return
            }
        }
        if (skipMode == SkipMode.ALIGN_HOLD) {
            alignHeld += packet.copyOf()
        } else {
            skippedPackets++
        }
    }

    private fun flushAlignHoldThenRemap() {
        val heldPkts = ArrayList(alignHeld)
        alignHeld.clear()
        if (heldPkts.isEmpty()) {
            beginRemap(alignLastRawPts, alignTargetPts)
            return
        }
        beginRemapFrom(heldPkts[0], alignTargetPts)
        for (i in 1 until heldPkts.size) {
            val pkt = heldPkts[i]
            val shifted = if (alignClock) TsClockAlign.rewritePacket(pkt, ptsOffset) else UNSET
            deliver(pkt, shifted)
        }
        skipMode = SkipMode.PASS
    }

    private fun beginRemap(rawPts: Long, lastPts: Long) {
        beginRemapFrom(packet, lastPts, rawPts)
    }

    private fun beginRemapFrom(src: ByteArray, lastPts: Long, rawPts: Long = UNSET) {
        val raw = if (rawPts != UNSET) rawPts else readPesPts(src).let { if (it == UNSET) alignLastRawPts else it }
        ptsOffset = TsClockAlign.offsetToContinue(lastPts, raw)
        alignClock = true
        join.markRemapped()
        // Umschreiben in [src] (kann [packet] sein).
        val shifted = TsClockAlign.rewritePacket(src, ptsOffset)
        skipMode = SkipMode.PASS
        droppingPid.clear()
        held.clear()
        alignHeld.clear()
        if (src !== packet) {
            System.arraycopy(src, 0, packet, 0, TS_PACKET)
        }
        deliver(src, shifted)
    }

    /**
     * Ziel erreicht: Im selben Strom sofort durchlassen (Decoder ist schon warm).
     * Neuer Decoder: bis zum nächsten Videoschlüsselbild halten, sonst fehlt die Referenz.
     */
    private fun startAfterJoin(pid: Int, pts: Long, rai: Boolean, streamId: Int) {
        if (join.sameStream()) {
            skipMode = SkipMode.PASS
            droppingPid.clear()
            held.clear()
            join.markJoined(0)
            deliver(packet, pts)
            return
        }
        skipMode = SkipMode.KEYFRAME
        if (heldFromPts == UNSET) heldFromPts = pts
        dropOrHold(pid, pts, rai, streamId)
    }

    private fun flushHeld(keepFromKeyframe: Boolean) {
        if (held.isEmpty()) return
        var start = 0
        if (keepFromKeyframe) {
            start = held.indexOfFirst { hasRai(it) }.coerceAtLeast(0)
        }
        for (i in start until held.size) deliver(held[i], UNSET)
        held.clear()
    }

    private fun deliver(src: ByteArray, pts: Long) {
        val mediaPts = if (pts != UNSET) pts else readPesPts(src)
        if (mediaPts != UNSET && !isPsi(packetPid(src))) {
            if (firstDeliveredPts == UNSET) firstDeliveredPts = mediaPts
            join.onDelivered(packetPid(src), mediaPts)
        }
        emit(src)
    }

    private fun emit(src: ByteArray) {
        if (outEnd + TS_PACKET > outBuf.size) {
            val n = outEnd - outStart
            val next = ByteArray(maxOf(outBuf.size * 2, n + TS_PACKET * 8))
            System.arraycopy(outBuf, outStart, next, 0, n)
            outBuf = next
            outEnd = n
            outStart = 0
        }
        System.arraycopy(src, 0, outBuf, outEnd, TS_PACKET)
        outEnd += TS_PACKET
    }

    private fun isPsi(pid: Int): Boolean = pid in psiPids

    private fun readPat(pkt: ByteArray) {
        val payload = payloadStart(pkt) ?: return
        var i = payload
        if (hasPusi(pkt) && i < TS_PACKET) i += 1 + (pkt[i].toInt() and 0xFF)
        if (i + 8 >= TS_PACKET) return
        if (pkt[i].toInt() and 0xFF != 0x00) return
        val sectionLen = ((pkt[i + 1].toInt() and 0x0F) shl 8) or (pkt[i + 2].toInt() and 0xFF)
        var p = i + 8
        val end = minOf(TS_PACKET, i + 3 + sectionLen - 4)
        while (p + 4 <= end) {
            val program = ((pkt[p].toInt() and 0xFF) shl 8) or (pkt[p + 1].toInt() and 0xFF)
            val pmtPid = ((pkt[p + 2].toInt() and 0x1F) shl 8) or (pkt[p + 3].toInt() and 0xFF)
            if (program != 0) psiPids.add(pmtPid)
            p += 4
        }
    }

    companion object {
        const val TS_PACKET = 188
        const val TS_SYNC: Byte = 0x47
        private val ALWAYS_PSI = setOf(0, 1, 0x11)

        /**
         * Der PTS-Filter zerlegt den Strom in 188-Byte-TS-Pakete. Deshalb nur für Live-TS
         * einschalten – HLS-Playlists, MP4, MKV und andere Formate müssen unverändert durch.
         */
        fun wrap(upstream: DataSource, join: LiveTsJoin, liveTs: Boolean): DataSource =
            if (liveTs) TsOverlapSkipDataSource(upstream, join) else upstream

        private enum class SkipMode { PASS, DECIDE, DROP, KEYFRAME, ALIGN_HOLD, ALIGN_SKIP }

        private fun hasPusi(pkt: ByteArray): Boolean = (pkt[1].toInt() and 0x40) != 0

        private fun packetPid(pkt: ByteArray): Int =
            ((pkt[1].toInt() and 0x1F) shl 8) or (pkt[2].toInt() and 0xFF)

        private fun payloadStart(pkt: ByteArray): Int? {
            val afc = (pkt[3].toInt() shr 4) and 0x03
            var off = 4
            if (afc == 2 || afc == 3) {
                val afl = pkt[4].toInt() and 0xFF
                off = 5 + afl
            }
            if (afc == 2) return null
            if (off >= TS_PACKET) return null
            return off
        }

        private fun hasRai(pkt: ByteArray): Boolean {
            val afc = (pkt[3].toInt() shr 4) and 0x03
            if (afc != 2 && afc != 3) return false
            val afl = pkt[4].toInt() and 0xFF
            if (afl < 1) return false
            return (pkt[5].toInt() and 0x40) != 0
        }

        /** PTS aus einem PES-Kopf am Paketanfang, sonst [UNSET]. */
        fun readStreamId(pkt: ByteArray): Int {
            if (!hasPusi(pkt)) return -1
            val off = payloadStart(pkt) ?: return -1
            if (off + 4 > TS_PACKET) return -1
            if (pkt[off] != 0.toByte() || pkt[off + 1] != 0.toByte() || pkt[off + 2] != 1.toByte()) return -1
            return pkt[off + 3].toInt() and 0xFF
        }

        fun readPesPts(pkt: ByteArray): Long {
            if (!hasPusi(pkt)) return UNSET
            val off = payloadStart(pkt) ?: return UNSET
            if (off + 14 > TS_PACKET) return UNSET
            if (pkt[off] != 0.toByte() || pkt[off + 1] != 0.toByte() || pkt[off + 2] != 1.toByte()) return UNSET
            val streamId = pkt[off + 3].toInt() and 0xFF
            // Video 0xE0–0xEF, MPEG-Audio 0xC0–0xDF, AC-3/E-AC-3 oft als private_stream_1 (0xBD).
            if (streamId != 0xBD && streamId !in 0xC0..0xEF) return UNSET
            val flags = pkt[off + 7].toInt() and 0xFF
            if (flags and 0x80 == 0) return UNSET
            val p = off + 9
            fun u(i: Int) = pkt[p + i].toLong() and 0xFFL
            return (((u(0) shr 1) and 0x07L) shl 30) or
                (u(1) shl 22) or
                (((u(2) shr 1) and 0x7FL) shl 15) or
                (u(3) shl 7) or
                ((u(4) shr 1) and 0x7FL)
        }
    }
}

/** Die neue Live-TS-Verbindung hat eine andere Zeitachse; sie darf nicht in denselben Extraktor. */
class TsJoinMismatchException : java.io.IOException("Live-TS: Zeitachse passt nicht zum laufenden Extraktor")
