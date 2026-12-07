package com.bicky911.bitperfectplayer.player

import android.content.Context
import com.bicky911.bitperfectplayer.library.LosslessContainer
import com.bicky911.bitperfectplayer.library.ScannedTrack
import dev.usbdac.BitPerfectState
import dev.usbdac.DacConfig
import dev.usbdac.DacDeviceInfo
import dev.usbdac.DacException
import dev.usbdac.DacSession
import dev.usbdac.DacState
import dev.usbdac.DacStream
import dev.usbdac.StreamFormat
import dev.usbdac.StreamRequest
import dev.usbdac.StreamState
import dev.usbdac.UsbDac
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * PCM playback over the usbdac direct-USB path (Route B).
 *
 * One engine, one DAC session at a time: [play] releases whatever runs and
 * opens the granted DAC the track asks for. The request is always exact
 * (the library never re-rates on its own), so a DAC that cannot run the
 * file's format fails with the library's own reason — surfaced verbatim,
 * never masked by a fallback. The stream's bit-perfect state is carried to
 * the UI as-is: Verified means the library's payload/clock/loss checks all
 * hold right now; anything else names what stands in the way.
 *
 * Threading follows the usbdac sample: one io executor serializes
 * open/negotiate/close (and the USB claims under them); a writer thread
 * feeds the stream pull-style; flows collect on [scope].
 */
class DacPlaybackEngine(
    context: Context,
    private val scope: CoroutineScope,
) {
    enum class Phase { IDLE, PREPARING, PLAYING, PAUSED, ENDED, FAILED }

    /** The DAC's hardware volume as the player shows it. */
    data class VolumeView(
        val fraction: Double,
        val dbText: String?,
        val muted: Boolean,
        val hasMute: Boolean,
    )

    /** Everything the player screen renders, updated from any engine thread. */
    data class State(
        val phase: Phase = Phase.IDLE,
        val track: ScannedTrack? = null,
        val dacName: String? = null,
        val wireFormatLine: String? = null,
        val failure: String? = null,
        val notice: String? = null,
        val bitPerfectVerified: Boolean? = null,
        val bitPerfectLine: String? = null,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val statsLine: String? = null,
        val volume: VolumeView? = null,
    )

    private val app = context.applicationContext
    private val io: ExecutorService = Executors.newSingleThreadExecutor()

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    @Volatile private var session: DacSession? = null
    @Volatile private var stream: DacStream? = null
    @Volatile private var counterRateHz = 1
    @Volatile private var seekBaseMs = 0L

    // Mutated on the io executor only; the writer reads through readerLock.
    private var reader: WavPcmReader? = null
    private var writer: Thread? = null
    @Volatile private var writerRunning = false
    private val readerLock = Any()
    private var jobs = mutableListOf<Job>()

    init {
        scope.launch { positionLoop() }
    }

    // ---- controls (any thread) -------------------------------------------------

    /**
     * Starts [track]. WAV only in this build: anything else surfaces an
     * honest note instead of a silent no-op, and does not stop what plays.
     */
    fun play(track: ScannedTrack) {
        if (track.container != LosslessContainer.WAV) {
            _state.update {
                it.copy(
                    notice = "${track.container.name} playback lands with the decoder milestone — " +
                        "WAV plays today.",
                )
            }
            return
        }
        io.execute { startPlayback(track) }
    }

    fun togglePause() {
        val current = stream ?: return
        when (_state.value.phase) {
            Phase.PAUSED -> current.play()
            Phase.PLAYING -> current.pause()
            else -> Unit
        }
    }

    fun stop() {
        io.execute {
            releasePlayback()
            _state.value = State()
        }
    }

    /** Seek: reposition the file reader, drop the stream buffer, re-base the position. */
    fun seekTo(ms: Long) {
        val current = stream ?: return
        val readerNow = reader ?: return
        val now = _state.value
        if (now.phase != Phase.PLAYING && now.phase != Phase.PAUSED) return
        if (now.durationMs <= 0L || readerNow.sampleRateHz <= 0) return
        val clamped = ms.coerceIn(0L, now.durationMs)
        val frame = clamped * readerNow.sampleRateHz / 1000L
        synchronized(readerLock) {
            try {
                readerNow.seekToFrame(frame)
                current.flush()
                seekBaseMs = frame * 1000L / readerNow.sampleRateHz
            } catch (error: Exception) {
                _state.update {
                    it.copy(failure = "seek failed: ${error.message ?: error.javaClass.simpleName}")
                }
            }
        }
    }

    fun setVolumeFraction(fraction: Double) {
        session?.volume?.setFraction(fraction)
    }

    fun toggleMute() {
        val volume = session?.volume ?: return
        _state.value.volume?.let { view -> volume.setMute(!view.muted) }
    }

    /** Last call from the activity's onDestroy: release the DAC. */
    fun close() {
        io.execute { releasePlayback() }
        io.shutdown()
    }

    // ---- internals (io thread) --------------------------------------------------

    private class PlaybackFailure(message: String) : Exception(message)

    private fun startPlayback(track: ScannedTrack) {
        releasePlayback()
        _state.value = State(phase = Phase.PREPARING, track = track)
        try {
            val dacs = UsbDac.attachedDacs(app)
            if (dacs.isEmpty()) {
                throw PlaybackFailure("No USB DAC is attached. Plug one in — see the Devices tab.")
            }
            val granted = dacs.firstOrNull { UsbDac.hasPermission(app, it) }
            if (granted == null) {
                val pending = dacs.first()
                _state.update {
                    it.copy(notice = "Waiting for USB permission for ${pending.productName}…")
                }
                UsbDac.requestPermission(app, pending) { allowed ->
                    if (allowed) {
                        io.execute { openAndStream(pending, track) }
                    } else {
                        io.execute {
                            _state.update {
                                it.copy(
                                    phase = Phase.FAILED,
                                    notice = null,
                                    failure = "USB permission was denied for ${pending.productName}.",
                                )
                            }
                        }
                    }
                }
                return
            }
            openAndStream(granted, track)
        } catch (error: Exception) {
            _state.update {
                it.copy(phase = Phase.FAILED, notice = null, failure = error.honestMessage())
            }
        }
    }

    private fun openAndStream(dac: DacDeviceInfo, track: ScannedTrack) {
        _state.update {
            it.copy(phase = Phase.PREPARING, dacName = dac.productName, failure = null, notice = null)
        }
        var opened: DacSession? = null
        try {
            val newSession = UsbDac.open(app, dac, DacConfig(requireHardwareVolume = false))
            opened = newSession
            val request = StreamRequest.pcm(
                sampleRate = track.sampleRateHz,
                channels = track.channels,
                bitDepth = track.bitDepth,
            )
            // Exact policy: a DAC that cannot run this rate/depth fails here
            // with its own reason; nothing is re-rated behind the user's back.
            val format = newSession.negotiate(request)
            if (format.validBits != track.bitDepth) {
                throw PlaybackFailure(
                    "${dac.productName} runs the request as ${format.validBits}-bit audio, not the " +
                        "file's ${track.bitDepth}-bit — refusing to play it altered.",
                )
            }
            val newReader = WavPcmReader.open(app, track.uri, format.subslotBytes)
            if (newReader.totalFrames <= 0L) {
                newReader.close()
                throw PlaybackFailure("the file's data chunk is empty")
            }
            if (newReader.channels != track.channels || newReader.sampleRateHz != track.sampleRateHz) {
                newReader.close()
                throw PlaybackFailure(
                    "the file changed since the scan — its header no longer matches the library row",
                )
            }
            val newStream = newSession.openStream(format)
            session = newSession
            stream = newStream
            reader = newReader
            counterRateHz = format.counterRateHz
            seekBaseMs = 0L
            val durationMs = newReader.totalFrames * 1000L / newReader.sampleRateHz
            _state.update {
                it.copy(
                    phase = Phase.PLAYING,
                    positionMs = 0L,
                    durationMs = durationMs,
                    wireFormatLine = wireLine(format),
                    bitPerfectVerified = null,
                    bitPerfectLine = null,
                    statsLine = null,
                    volume = volumeView(newSession),
                )
            }
            observe(newSession, newStream)
            writerRunning = true
            writer = Thread({ pump(newStream, newReader) }, "wav-writer").also { it.start() }
        } catch (error: Exception) {
            reader?.let { r -> runCatching { r.close() } }
            runCatching { opened?.close() }
            clearLive()
            _state.update {
                it.copy(
                    phase = Phase.FAILED,
                    notice = null,
                    failure = error.honestMessage(),
                    wireFormatLine = null,
                    statsLine = null,
                    volume = null,
                )
            }
        }
    }

    /** The writer thread's body: the usbdac pull loop over the file reader. */
    private fun pump(current: DacStream, wire: WavPcmReader) {
        val frameBytes = current.format.bytesPerFrame
        val chunk = ByteBuffer
            .allocateDirect(maxOf(1, current.format.sampleRate / 100) * frameBytes)
            .order(ByteOrder.LITTLE_ENDIAN)
        chunk.limit(0)
        var endOfAudio = false
        try {
            while (writerRunning) {
                if (!chunk.hasRemaining()) {
                    // The ring is full enough; wait instead of rendering audio
                    // nobody can take.
                    if (current.writableBytes < chunk.capacity()) {
                        Thread.sleep(2)
                        continue
                    }
                    chunk.clear()
                    synchronized(readerLock) { endOfAudio = !wire.readWire(chunk) }
                    chunk.flip()
                    if (endOfAudio && !chunk.hasRemaining()) break
                }
                // write() never blocks; a short count means "full, try again".
                if (current.write(chunk) == 0) Thread.sleep(2)
            }
            if (endOfAudio) {
                // Play the tail out; the position loop flips to ENDED once the
                // stream reports isDrained.
                current.drain()
            }
        } catch (error: DacException) {
            _state.update {
                it.copy(
                    phase = Phase.FAILED,
                    failure = "the stream failed: ${error.message ?: "USB transport error"}",
                )
            }
        } catch (error: IOException) {
            _state.update {
                it.copy(phase = Phase.FAILED, failure = "the file could not be read: ${error.message}")
            }
        } catch (_: InterruptedException) {
            // stop(): releasePlayback closes the stream right after this.
        }
    }

    /** Collects the library's live signals into the state flow. */
    private fun observe(session: DacSession, stream: DacStream) {
        jobs += scope.launch {
            stream.bitPerfect.collect { value ->
                _state.update {
                    it.copy(bitPerfectVerified = value.isVerified, bitPerfectLine = describe(value))
                }
            }
        }
        jobs += scope.launch {
            stream.state.collect { value ->
                _state.update {
                    when (value) {
                        StreamState.PAUSED -> it.copy(phase = Phase.PAUSED)
                        StreamState.BUFFERING,
                        StreamState.PLAYING,
                        StreamState.DRAINING,
                            -> it.copy(phase = Phase.PLAYING)
                        StreamState.DRAINED -> it.copy(phase = Phase.ENDED)
                        StreamState.FAILED -> it.copy(
                            phase = Phase.FAILED,
                            failure = "the stream failed on the bus — the stats line and the usbdac logcat say why",
                        )
                        StreamState.CLOSED -> it
                    }
                }
            }
        }
        jobs += scope.launch {
            session.state.collect { value ->
                if (value == DacState.LOST && this@DacPlaybackEngine.session === session) {
                    _state.update { it.copy(phase = Phase.FAILED, failure = "the DAC was unplugged") }
                    io.execute { releasePlayback() }
                }
            }
        }
        val volume = session.volume
        if (volume == null) return
        val hasMute = volume.hasMute == true
        jobs += scope.launch {
            volume.state.collect { value ->
                _state.update {
                    it.copy(
                        volume = VolumeView(
                            fraction = value.fraction,
                            dbText = "%.1f dB".format(Locale.US, value.db),
                            muted = value.muted == true,
                            hasMute = hasMute,
                        ),
                    )
                }
            }
        }
    }

    /** Position/stats poll, 250 ms; also finishes drained tracks. */
    private suspend fun positionLoop() {
        while (scope.isActive) {
            delay(250)
            val current = stream ?: continue
            val now = _state.value
            if (now.phase == Phase.PLAYING || now.phase == Phase.PAUSED) {
                val position = seekBaseMs + current.playedFrames * 1000L / counterRateHz
                _state.update { it.copy(positionMs = position.coerceAtMost(it.durationMs)) }
                val stats = runCatching { current.stats() }.getOrNull()
                if (stats != null) {
                    _state.update {
                        it.copy(
                            statsLine = "buffer ${stats.bufferMs}/${stats.bufferTargetMs} ms · " +
                                "underruns ${stats.underruns} · lost ${stats.lostFrames} frames",
                        )
                    }
                }
                if (current.isDrained) {
                    _state.update { it.copy(phase = Phase.ENDED, positionMs = it.durationMs) }
                    io.execute { releasePlayback() }
                }
            }
        }
    }

    /** Closes writer, jobs, reader, stream and session, in that order. io thread only. */
    private fun releasePlayback() {
        writerRunning = false
        writer?.let { w -> runCatching { w.join(2000) } }
        writer = null
        jobs.forEach { it.cancel() }
        jobs.clear()
        reader?.let { r -> runCatching { r.close() } }
        reader = null
        stream?.let { s -> runCatching { s.close() } }
        stream = null
        session?.let { s -> runCatching { s.close() } }
        session = null
    }

    private fun clearLive() {
        session = null
        stream = null
        reader = null
        writer = null
        writerRunning = false
        jobs.forEach { it.cancel() }
        jobs.clear()
    }

    private fun describe(value: BitPerfectState): String = when (value) {
        is BitPerfectState.Verified -> "Bit-perfect — verified on the USB stream"
        is BitPerfectState.NotVerified -> "Not bit-perfect: ${value.reason}"
        is BitPerfectState.RequestedViaPlatform -> "Bit-perfect requested from the platform: ${value.detail}"
        is BitPerfectState.Unverifiable -> "Unverifiable from the app: ${value.reason}"
    }

    private fun wireLine(format: StreamFormat): String {
        val kHz = if (format.sampleRate % 1000 == 0) {
            (format.sampleRate / 1000).toString()
        } else {
            "%.1f".format(Locale.US, format.sampleRate / 1000.0)
        }
        return "DAC wire: $kHz kHz · ${format.validBits}-bit · ${format.channels} ch · " +
            "${format.subslotBytes}-byte slots"
    }

    private fun volumeView(session: DacSession): VolumeView? {
        val volume = session.volume ?: return null
        // The exact fraction arrives with the first state collection below.
        return VolumeView(fraction = 0.0, dbText = null, muted = false, hasMute = volume.hasMute == true)
    }

    private fun Throwable.honestMessage(): String = when (this) {
        is PlaybackFailure -> message ?: "playback was refused"
        is DacException -> message ?: "the DAC session failed"
        else -> message ?: javaClass.simpleName
    }
}
