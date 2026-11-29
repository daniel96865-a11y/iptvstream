package de.dgstudios.iptvstream.core.player

/**
 * Stiller Neuversuch bei einem vorübergehenden Decoder-Fehler (z. B. ERROR_CODE_DECODING_FAILED
 * oder CodecException beim Start). Beim ersten Versuch bleibt der bisherige Decoder,
 * ab dem zweiten wird ein anderer bzw. der Software-Decoder bevorzugt.
 * Die Fehlermeldung soll erst kommen, wenn alle Versuche scheitern.
 */
object DecoderRetry {
    const val MAX_ATTEMPTS = 3

    /** Media3: [androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED]. */
    const val DECODER_INIT_FAILED = 4001

    /** Media3: [androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED]. */
    const val DECODER_QUERY_FAILED = 4002

    /** Media3: [androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED]. */
    const val DECODING_FAILED = 4003

    /** Media3: [androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES]. */
    const val DECODING_FORMAT_EXCEEDS_CAPABILITIES = 4004

    enum class Fallback {
        /** Denselben Decoder noch einmal starten. */
        NONE,

        /** Den gescheiterten Decoder überspringen, den nächsten nutzen. */
        NEXT_DECODER,

        /** Software- bzw. FFmpeg-Decoder bevorzugen. */
        SOFTWARE,
    }

    fun waitMs(attempt: Int): Long = when {
        attempt <= 1 -> 150L
        attempt == 2 -> 400L
        else -> 800L
    }

    fun fallback(attempt: Int): Fallback = when {
        attempt <= 1 -> Fallback.NONE
        attempt == 2 -> Fallback.NEXT_DECODER
        else -> Fallback.SOFTWARE
    }

    fun isRetryable(errorCode: Int, causeSimpleNames: Iterable<String>): Boolean {
        if (errorCode == DECODER_INIT_FAILED ||
            errorCode == DECODER_QUERY_FAILED ||
            errorCode == DECODING_FAILED ||
            errorCode == DECODING_FORMAT_EXCEEDS_CAPABILITIES
        ) {
            return true
        }
        return causeSimpleNames.any(::isCodecExceptionName)
    }

    fun isCodecExceptionName(simpleName: String): Boolean {
        val name = simpleName.trim()
        if (name.isEmpty()) return false
        return name.equals("CodecException", ignoreCase = true) ||
            name.endsWith("CodecException", ignoreCase = true) ||
            name.equals("MediaCodecDecoderException", ignoreCase = true)
    }

    fun causeSimpleNames(error: Throwable): List<String> {
        val names = ArrayList<String>()
        val seen = HashSet<Throwable>()
        var current: Throwable? = error
        while (current != null && seen.add(current)) {
            names.add(current.javaClass.simpleName)
            current = current.cause
        }
        return names
    }

    /**
     * Auf älteren Fire-TV-Sticks den Software-Videodecoder nicht erzwingen:
     * dort bleibt das Bild sonst leicht stehen. Einen einzelnen gescheiterten
     * Decoder überspringen bleibt erlaubt.
     */
    fun preferSoftwareVideo(conservativeDevice: Boolean): Boolean = !conservativeDevice
}
