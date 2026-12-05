package com.bicky911.bitperfectplayer.library

import java.io.BufferedInputStream
import java.io.InputStream
import java.math.BigInteger
import kotlin.math.roundToInt

/**
 * Reads the sample format out of the file header itself:
 *
 *  - FLAC: STREAMINFO block — 20-bit sample rate, channels-1, bits-1
 *  - WAV: RIFF `fmt ` chunk, including WAVE_FORMAT_EXTENSIBLE sub-format GUID
 *  - AIFF: FORM/COMM chunk — 80-bit IEEE 754 extended sample rate
 *
 * Deliberately no MediaMetadataRetriever: its output for lossless files is
 * patchy and can misreport bit depth, and a bit-perfect player must never
 * show the user a lie. Anything this parser cannot read is surfaced as
 * unreadable rather than guessed at.
 */
object FormatSniffer {

    /** Header chunks sit near the front of real files; this is a broken-file brake. */
    private const val MAX_WALK_BYTES = 256L * 1024

    /** Best-effort parse; null means "not a supported container / unreadable". */
    fun sniff(input: InputStream): SniffedFormat? {
        try {
            val stream =
                if (input is BufferedInputStream) input else BufferedInputStream(input, 64 * 1024)
            val magic = ByteArray(4)
            if (!readFully(stream, magic)) return null
            return when (String(magic, Charsets.US_ASCII)) {
                "fLaC" -> sniffFlac(stream)
                "RIFF" -> sniffWav(stream)
                "FORM" -> sniffAiff(stream)
                else -> null
            }
        } catch (_: Exception) {
            return null
        }
    }

    // --- FLAC -----------------------------------------------------------------

    private fun sniffFlac(stream: InputStream): SniffedFormat? {
        // Metadata blocks follow the magic. STREAMINFO (type 0) is required to
        // be the first block, but walk the block chain defensively anyway.
        var walked = 4L
        while (walked < MAX_WALK_BYTES) {
            val header = ByteArray(4)
            if (!readFully(stream, header)) return null
            walked += 4
            val lastBlock = (header[0].toInt() and 0x80) != 0
            val type = header[0].toInt() and 0x7F
            val length = (header[1].toInt() and 0xFF shl 16) or
                (header[2].toInt() and 0xFF shl 8) or
                (header[3].toInt() and 0xFF)
            if (type == 0) {
                if (length < 18) return null
                val info = ByteArray(length)
                if (!readFully(stream, info)) return null
                // STREAMINFO bytes 10..17 pack, MSB first:
                //   rate(20) | channels-1(3) | bits-1(5) | total frames(36)
                var acc = 0L
                for (i in 10 until 18) acc = acc shl 8 or (info[i].toLong() and 0xFF)
                val rate = (acc ushr 44).toInt()
                val channels = (acc ushr 41 and 0x7).toInt() + 1
                val bitDepth = (acc ushr 36 and 0x1F).toInt() + 1
                val frames = acc and 0xFFFFFFFFFL
                if (rate <= 0) return null
                return SniffedFormat(
                    container = LosslessContainer.FLAC,
                    sampleRateHz = rate,
                    bitDepth = bitDepth,
                    channels = channels,
                    totalFrames = if (frames > 0) frames else null,
                )
            }
            if (lastBlock) return null
            if (!skipFully(stream, length.toLong())) return null
            walked += length
        }
        return null
    }

    // --- WAV ------------------------------------------------------------------

    private fun sniffWav(stream: InputStream): SniffedFormat? {
        // Magic consumed. Next: RIFF size (ignored) + "WAVE", then chunk chain.
        val riffHeader = ByteArray(8)
        if (!readFully(stream, riffHeader)) return null
        if (String(riffHeader, 4, 4, Charsets.US_ASCII) != "WAVE") return null

        var walked = 12L
        var fmt: FmtFacts? = null
        while (walked < MAX_WALK_BYTES) {
            val chunk = ByteArray(8)
            if (!readFully(stream, chunk)) return null
            walked += 8
            val id = String(chunk, 0, 4, Charsets.US_ASCII)
            val size = le32(chunk, 4)
            when (id) {
                "fmt " -> {
                    if (size < 16 || size > 4096) return null
                    val read = size.toInt()
                    val fmtBytes = ByteArray(read)
                    if (!readFully(stream, fmtBytes)) return null
                    fmt = parseFmt(fmtBytes, size)
                }
                "data" -> {
                    // Duration: frames = data size / blockAlign. fmt must precede
                    // data in any spec-compliant file; anything else is not worth
                    // guessing at.
                    if (fmt == null) return null
                    return fmt.toSniffed(
                        totalFrames = if (fmt.blockAlign > 0) size / fmt.blockAlign else null,
                    )
                }
                else -> if (!skipChunk(stream, size)) return null
            }
            walked += size
        }
        return null
    }

    private data class FmtFacts(
        val channels: Int,
        val sampleRateHz: Int,
        val blockAlign: Int,
        val bitDepth: Int,
        val isFloat: Boolean,
    ) {
        fun toSniffed(totalFrames: Long?): SniffedFormat = SniffedFormat(
            container = LosslessContainer.WAV,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            channels = channels,
            isFloat = isFloat,
            totalFrames = totalFrames,
        )
    }

    private fun parseFmt(b: ByteArray, size: Long): FmtFacts {
        val formatTag = le16(b, 0)
        var effectiveTag = formatTag
        var bitDepth = le16(b, 14)
        if (formatTag == 0xFFFE && size >= 40 && b.size >= 40) {
            // WAVE_FORMAT_EXTENSIBLE: cbSize(2) validBits(2) channelMask(4),
            // then the sub-format GUID whose first two LE bytes are the real tag.
            effectiveTag = le16(b, 24)
            val validBits = le16(b, 18)
            if (validBits in 1..64) bitDepth = validBits
        }
        return FmtFacts(
            channels = le16(b, 2),
            sampleRateHz = le32(b, 4).toInt(),
            blockAlign = le16(b, 12),
            bitDepth = bitDepth,
            isFloat = effectiveTag == 0x0003, // IEEE float
        )
    }

    // --- AIFF -----------------------------------------------------------------

    private fun sniffAiff(stream: InputStream): SniffedFormat? {
        // Magic consumed. Next: FORM size (ignored) + form type, then chunks.
        val formHeader = ByteArray(8)
        if (!readFully(stream, formHeader)) return null
        val formType = String(formHeader, 4, 4, Charsets.US_ASCII)
        if (formType != "AIFF" && formType != "AIFC") return null

        var walked = 12L
        while (walked < MAX_WALK_BYTES) {
            val chunk = ByteArray(8)
            if (!readFully(stream, chunk)) return null
            walked += 8
            val id = String(chunk, 0, 4, Charsets.US_ASCII)
            val size = be32(chunk, 4)
            if (id == "COMM" && size >= 18 && size <= 4096) {
                val comm = ByteArray(size.toInt())
                if (!readFully(stream, comm)) return null
                if (formType == "AIFC" && size >= 22) {
                    // AIFC carries a 4-char compression type after the base
                    // fields; anything but 'NONE' is not the integer PCM that
                    // Phase 1 lists.
                    val compression = String(comm, 18, 4, Charsets.US_ASCII)
                    if (compression != "NONE") return null
                }
                val rate = extendedToSampleRate(comm, 8)
                if (rate <= 0 || rate > 1_000_000) return null
                val frames = be32(comm, 2)
                return SniffedFormat(
                    container = LosslessContainer.AIFF,
                    sampleRateHz = rate,
                    bitDepth = be16(comm, 6),
                    channels = be16(comm, 0),
                    totalFrames = if (frames > 0) frames else null,
                )
            }
            if (!skipChunk(stream, size)) return null
            walked += size
        }
        return null
    }

    /** Decodes the 80-bit IEEE 754 extended sample rate in a COMM chunk. */
    private fun extendedToSampleRate(b: ByteArray, off: Int): Int {
        if (off + 10 > b.size) return -1
        val exponent = (((b[off].toInt() and 0x7F) shl 8) or (b[off + 1].toInt() and 0xFF)) - 16383
        val mantissa = BigInteger(1, b.copyOfRange(off + 2, off + 10))
        return (mantissa.toDouble() * Math.pow(2.0, (exponent - 63).toDouble())).roundToInt()
    }

    // --- I/O + byte order ------------------------------------------------------

    private fun readFully(input: InputStream, target: ByteArray): Boolean {
        var off = 0
        while (off < target.size) {
            val n = input.read(target, off, target.size - off)
            if (n < 0) return false
            off += n
        }
        return true
    }

    private fun skipChunk(stream: InputStream, size: Long): Boolean {
        // RIFF/AIFF chunks are word-aligned: odd sizes carry one pad byte.
        return skipFully(stream, size + (size and 1L))
    }

    private fun skipFully(stream: InputStream, count: Long): Boolean {
        var remaining = count
        while (remaining > 0) {
            val n = stream.skip(remaining)
            if (n > 0) {
                remaining -= n
                continue
            }
            // skip() refusing to move: burn the byte instead.
            if (stream.read() < 0) return false
            remaining -= 1
        }
        return true
    }

    private fun le16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or (b[off + 1].toInt() and 0xFF shl 8)

    private fun le32(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or (b[off + 1].toLong() and 0xFF shl 8) or
            (b[off + 2].toLong() and 0xFF shl 16) or (b[off + 3].toLong() and 0xFF shl 24)

    private fun be16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun be32(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF shl 24) or (b[off + 1].toLong() and 0xFF shl 16) or
            (b[off + 2].toLong() and 0xFF shl 8) or (b[off + 3].toLong() and 0xFF)
}
