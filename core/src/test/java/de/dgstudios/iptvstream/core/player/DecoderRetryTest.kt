package de.dgstudios.iptvstream.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecoderRetryTest {
    @Test
    fun retriesDecoderInitQueryAndFailed() {
        assertTrue(DecoderRetry.isRetryable(4001, emptyList()))
        assertTrue(DecoderRetry.isRetryable(4002, emptyList()))
        assertTrue(DecoderRetry.isRetryable(4003, emptyList()))
        assertTrue(DecoderRetry.isRetryable(4004, emptyList()))
    }

    @Test
    fun retriesCodecExceptionEvenWithoutDecoderCode() {
        assertTrue(DecoderRetry.isRetryable(0, listOf("ExoPlaybackException", "CodecException")))
        assertTrue(DecoderRetry.isRetryable(2001, listOf("MediaCodecDecoderException")))
        assertTrue(DecoderRetry.isCodecExceptionName("CodecException"))
        assertTrue(DecoderRetry.isCodecExceptionName("MediaCodec\$CodecException"))
        assertTrue(DecoderRetry.isCodecExceptionName("mediaCodecDecoderException"))
    }

    @Test
    fun ignoresNetworkAndUnsupportedFormat() {
        assertFalse(DecoderRetry.isRetryable(2001, listOf("HttpDataSource\$InvalidResponseCodeException")))
        assertFalse(DecoderRetry.isRetryable(2003, emptyList()))
        assertFalse(DecoderRetry.isRetryable(1003, emptyList()))
        // Format wirklich nicht unterstützt: kein stiller Neuversuch.
        assertFalse(DecoderRetry.isRetryable(4005, emptyList()))
        assertFalse(DecoderRetry.isCodecExceptionName("IOException"))
        assertFalse(DecoderRetry.isCodecExceptionName(""))
    }

    @Test
    fun firstAttemptKeepsDecoderThenFallback() {
        assertEquals(DecoderRetry.Fallback.NONE, DecoderRetry.fallback(1))
        assertEquals(DecoderRetry.Fallback.NEXT_DECODER, DecoderRetry.fallback(2))
        assertEquals(DecoderRetry.Fallback.SOFTWARE, DecoderRetry.fallback(3))
        assertEquals(DecoderRetry.Fallback.SOFTWARE, DecoderRetry.fallback(4))
        assertEquals(3, DecoderRetry.MAX_ATTEMPTS)
    }

    @Test
    fun shortBackoffs() {
        assertEquals(listOf(150L, 400L, 800L), (1..3).map { DecoderRetry.waitMs(it) })
        assertEquals(150L, DecoderRetry.waitMs(0))
    }

    @Test
    fun softwareVideoNotForcedOnConservativeFireTv() {
        assertTrue(DecoderRetry.preferSoftwareVideo(conservativeDevice = false))
        assertFalse(DecoderRetry.preferSoftwareVideo(conservativeDevice = true))
    }

    @Test
    fun causeSimpleNamesWalksChain() {
        val root = IllegalStateException("codec")
        val mid = RuntimeException("wrap", root)
        val top = Exception("player", mid)
        assertEquals(
            listOf("Exception", "RuntimeException", "IllegalStateException"),
            DecoderRetry.causeSimpleNames(top),
        )
    }
}
