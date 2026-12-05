package com.bicky911.bitperfectplayer.player

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** The reader's honest refusals; the engine surfaces these verbatim. */
class WavFormatException(message: String) : IOException(message)

/**
 * Sequential integer-PCM reader for the WAV playback path.
 *
 * The scan already read this file's header truth (FormatSniffer); playback
 * re-reads it at open time and then hands out frames in the wire layout the
 * DAC stream negotiated: little-endian, interleaved, each sample
 * left-justified in its subslot. Two layouts are written:
 *
 *  - pass-through when the file's bytes-per-sample equals the wire subslot;
 *  - widening of packed 24-bit (3-byte) samples into 4-byte slots.
 *
 * Anything else is refused up front rather than truncated or guessed at.
 */
class WavPcmReader private constructor(
    private val context: Context,
    private val uri: Uri,
    val channels: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val totalFrames: Long,
    private val fileBytesPerSample: Int,
    private val wireBytesPerSample: Int,
    private val dataStartOffset: Long,
    source: InputStream,
) {
    private var input: InputStream = source
    private var framesRead = 0L

    /** Frames delivered since open: the reader's own position, not the DAC's. */
    val positionFrames: Long get() = framesRead

    private val widening: Boolean get() = fileBytesPerSample != wireBytesPerSample

    /**
     * Reads whole frames in the wire layout into [into] (its position .. limit).
     * Returns false when no frames remain. A short read near end of file is
     * fine: whatever fit is delivered.
     */
    fun readWire(into: ByteBuffer): Boolean {
        val fileFrameBytes = fileBytesPerSample * channels
        val wireFrameBytes = wireBytesPerSample * channels
        val framesWanted = into.remaining() / wireFrameBytes
        if (framesWanted == 0) return false
        val raw = ByteArray(framesWanted * fileFrameBytes)
        var off = 0
        while (off < raw.size) {
            val n = input.read(raw, off, raw.size - off)
            if (n < 0) break
            off += n
        }
        val frames = off / fileFrameBytes
        if (frames == 0) return false
        if (widening) {
            // Packed 24-bit into a 4-byte slot is left-justified: a zero byte
            // goes in front of each little-endian three-byte sample.
            for (frame in 0 until frames) {
                for (channel in 0 until channels) {
                    val base = frame * fileFrameBytes + channel * 3
                    into.put(ZERO)
                    into.put(raw[base])
                    into.put(raw[base + 1])
                    into.put(raw[base + 2])
                }
            }
        } else {
            into.put(raw, 0, frames * fileFrameBytes)
        }
        framesRead += frames
        return true
    }

    /** Repositions to [frame]; the next [readWire] continues from there. */
    fun seekToFrame(frame: Long) {
        val target = frame.coerceIn(0L, totalFrames)
        runCatching { input.close() }
        val fresh = context.contentResolver.openInputStream(uri)
            ?: throw WavFormatException("the file could not be reopened")
        val fileFrameBytes = fileBytesPerSample * channels
        if (!skipFully(fresh, dataStartOffset + target * fileFrameBytes)) {
            runCatching { fresh.close() }
            throw WavFormatException("seeking in the file failed")
        }
        input = fresh
        framesRead = target
    }

    fun close() {
        runCatching { input.close() }
    }

    companion object {
        private val ZERO: Byte = 0
        private const val MAX_WALK_BYTES = 256L * 1024

        /** Opens and parses [uri] now; the returned reader owns the stream. */
        fun open(context: Context, uri: Uri, wireBytesPerSample: Int): WavPcmReader {
            val raw = context.contentResolver.openInputStream(uri)
                ?: throw WavFormatException("the file could not be opened")
            val stream = BufferedInputStream(raw, 64 * 1024)
            return try {
                parse(stream, context.applicationContext, uri, wireBytesPerSample)
            } catch (error: WavFormatException) {
                runCatching { stream.close() }
                throw error
            } catch (error: IOException) {
                runCatching { stream.close() }
                throw WavFormatException(error.message ?: "the file could not be read")
            }
        }

        private fun parse(
            stream: InputStream,
            context: Context,
            uri: Uri,
            wireBytesPerSample: Int,
        ): WavPcmReader {
            var consumed = 0L
            fun readFully(target: ByteArray): Boolean {
                var off = 0
                while (off < target.size) {
                    val n = stream.read(target, off, target.size - off)
                    if (n < 0) return false
                    off += n
                }
                return true
            }

            val magic = ByteArray(4)
            if (!readFully(magic)) throw WavFormatException("the file is too short to be a WAV")
            consumed += 4
            if (String(magic, Charsets.US_ASCII) != "RIFF") throw WavFormatException("not a RIFF file")
            val riff = ByteArray(8)
            if (!readFully(riff)) throw WavFormatException("the WAV header is truncated")
            consumed += 8
            if (String(riff, 4, 4, Charsets.US_ASCII) != "WAVE") throw WavFormatException("not a WAV file")

            var channels = -1
            var sampleRateHz = -1
            var blockAlign = -1
            var bits = -1
            var effectiveTag = -1
            var dataBytes = -1L
            var dataStartOffset = -1L

            while (consumed < MAX_WALK_BYTES) {
                val chunk = ByteArray(8)
                if (!readFully(chunk)) throw WavFormatException("chunks end before any data chunk")
                consumed += 8
                val id = String(chunk, 0, 4, Charsets.US_ASCII)
                val size = le32(chunk, 4)
                when (id) {
                    "fmt " -> {
                        if (size < 16 || size > 4096) {
                            throw WavFormatException("fmt chunk has an impossible size ($size)")
                        }
                        val fmt = ByteArray(size.toInt())
                        if (!readFully(fmt)) throw WavFormatException("the fmt chunk is truncated")
                        consumed += size
                        if ((size and 1L) != 0L) {
                            if (!skipFully(stream, 1L)) {
                                throw WavFormatException("fmt padding could not be skipped")
                            }
                            consumed += 1
                        }
                        effectiveTag = le16(fmt, 0)
                        bits = le16(fmt, 14)
                        if (effectiveTag == 0xFFFE && size >= 40 && fmt.size >= 40) {
                            // WAVE_FORMAT_EXTENSIBLE: the sub-format GUID's first
                            // two little-endian bytes are the real tag; validBits
                            // beats the container size when present.
                            effectiveTag = le16(fmt, 24)
                            val validBits = le16(fmt, 18)
                            if (validBits in 1..64) bits = validBits
                        }
                        channels = le16(fmt, 2)
                        sampleRateHz = le32(fmt, 4).toInt()
                        blockAlign = le16(fmt, 12)
                    }
                    "data" -> {
                        dataBytes = size
                        dataStartOffset = consumed
                        return build(
                            context, uri, channels, sampleRateHz, blockAlign, bits, effectiveTag,
                            dataBytes, dataStartOffset, wireBytesPerSample, stream,
                        )
                    }
                    else -> {
                        if (!skipFully(stream, size + (size and 1L))) {
                            throw WavFormatException("a chunk could not be skipped")
                        }
                        consumed += size + (size and 1L)
                    }
                }
            }
            throw WavFormatException("no data chunk within the first 256 KiB")
        }

        private fun build(
            context: Context,
            uri: Uri,
            channels: Int,
            sampleRateHz: Int,
            blockAlign: Int,
            bits: Int,
            effectiveTag: Int,
            dataBytes: Long,
            dataStartOffset: Long,
            wireBytesPerSample: Int,
            stream: InputStream,
        ): WavPcmReader {
            if (effectiveTag == 0x0003) {
                throw WavFormatException("the file is float PCM — the scan skips those; rescan the library")
            }
            if (effectiveTag != 0x0001) {
                throw WavFormatException("codec tag $effectiveTag is not integer PCM")
            }
            if (channels !in 1..8) throw WavFormatException("implausible channel count $channels")
            if (sampleRateHz <= 0) throw WavFormatException("implausible sample rate $sampleRateHz")
            if (bits !in 16..32) throw WavFormatException("unsupported bit depth $bits")
            val fileBytesPerSample = blockAlign / channels
            if (fileBytesPerSample * channels != blockAlign || fileBytesPerSample != (bits + 7) / 8) {
                throw WavFormatException("blockAlign $blockAlign does not match $channels × $bits-bit samples")
            }
            if (dataBytes <= 0L) throw WavFormatException("the data chunk is empty")
            if (fileBytesPerSample != wireBytesPerSample &&
                !(fileBytesPerSample == 3 && wireBytesPerSample == 4 && bits == 24)
            ) {
                throw WavFormatException(
                    "the DAC runs $bits-bit audio in $wireBytesPerSample-byte slots; this build writes " +
                        "pass-through or 24-bit widening only",
                )
            }
            return WavPcmReader(
                context = context,
                uri = uri,
                channels = channels,
                sampleRateHz = sampleRateHz,
                bitDepth = bits,
                totalFrames = dataBytes / blockAlign,
                fileBytesPerSample = fileBytesPerSample,
                wireBytesPerSample = wireBytesPerSample,
                dataStartOffset = dataStartOffset,
                source = stream,
            )
        }

        private fun skipFully(stream: InputStream, count: Long): Boolean {
            var remaining = count
            while (remaining > 0) {
                val n = stream.skip(remaining)
                if (n > 0) {
                    remaining -= n
                    continue
                }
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
    }
}
