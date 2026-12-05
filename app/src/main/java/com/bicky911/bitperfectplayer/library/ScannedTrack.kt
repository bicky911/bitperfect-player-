package com.bicky911.bitperfectplayer.library

import android.net.Uri

/**
 * Lossless containers the Phase 1 scan recognizes. Extensions and MIME types
 * are only a pre-filter for MediaStore rows worth opening — the container a
 * track ends up carrying is whatever its header itself says.
 */
enum class LosslessContainer {
    FLAC,
    WAV,
    AIFF;

    companion object {
        private val byExtension = mapOf(
            "flac" to FLAC,
            "wav" to WAV,
            "wave" to WAV,
            "aiff" to AIFF,
            "aif" to AIFF,
        )
        private val byMime = mapOf(
            "audio/flac" to FLAC,
            "audio/x-flac" to FLAC,
            "audio/wav" to WAV,
            "audio/x-wav" to WAV,
            "audio/wave" to WAV,
            "audio/vnd.wave" to WAV,
            "audio/aiff" to AIFF,
            "audio/x-aiff" to AIFF,
        )

        /** First match between the media scanner's MIME type and the file extension. */
        fun from(mime: String?, fileName: String): LosslessContainer? =
            byMime[mime?.lowercase()] ?: byExtension[extensionOf(fileName)]

        private fun extensionOf(fileName: String): String? {
            val dot = fileName.lastIndexOf('.')
            return if (dot >= 0) fileName.substring(dot + 1).lowercase() else null
        }
    }
}

/** Sample-format facts read straight out of the file header. */
data class SniffedFormat(
    val container: LosslessContainer,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val channels: Int,
    val isFloat: Boolean = false,
    /** Frames in the stream when the header says so; null if unknown. */
    val totalFrames: Long? = null,
)

/** One playable lossless track in the library. */
data class ScannedTrack(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val fileName: String,
    val container: LosslessContainer,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val channels: Int,
    val durationMs: Long,
    val sizeBytes: Long,
)
