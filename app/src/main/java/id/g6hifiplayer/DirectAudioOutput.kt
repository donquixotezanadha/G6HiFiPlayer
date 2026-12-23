package id.g6hifiplayer

import android.media.AudioDeviceInfo
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Build 1.60/1.61: Media3 AudioOutput that writes to the native DIRECT track (UAPP method).
 *
 * The native track is always 24-bit packed stereo at the source sample rate, flags = DIRECT. Input PCM from the sink is
 * converted without any gain or dither: 24-bit is copied byte for byte, 16-bit is padded with a zero low byte (same value,
 * lossless), 32-bit int keeps its top 24 bits. Float (Media3's carrier for 24-bit files) is converted back to the exact 24-bit integers.
 * Volume is left to the hardware/stream volume; setVolume() is ignored on purpose.
 */
@UnstableApi
internal class DirectAudioOutput private constructor(
    private val handle: Long,
    private val sampleRateHz: Int,
    private val channels: Int,
    private val inEncoding: Int,
    private val inBytes: Int,
    private val bufferFrames: Int,
    private val sessionId: Int
) : AudioOutput {
    private val listeners = CopyOnWriteArraySet<AudioOutput.Listener>()
    private val outBuf = ByteArray(CHUNK_FRAMES * 6)
    private var released = false
    private var writtenFrames = 0L
    private var started = false          // native start() has been called since the last flush
    private var playing = false
    private var positionAnnounced = false

    // Fallback clock used when AudioTrack::getPosition is unavailable or stays at 0 while playing.
    private var clockMode = false
    private var clockAccumNs = 0L
    private var clockStartNs = 0L
    private var playingSinceMs = 0L

    private var stopAtMs = 0L
    private val md5Check = OutputMd5(sampleRateHz)   // Hifi 1.24: read-only MD5 of what the track accepts

    // Hifi 2.73 classic round 30: a track that is playing but accepts nothing and does not move is dead (seen after the headset was
    // unplugged and play was pressed: no sound, no progress, no error). Detected in write() and reported as a recoverable error.
    private var blockedSinceMs = 0L
    private var blockedPos = -1L
    private var startStatus = 0

    override fun play() {
        if (released) return
        if (AuxMode.lockSeconds() > 0) return   // Fusion II 105: keep the old path silent so it can close (the player is paused right after)
        if (!playing) {
            playing = true
            clockStartNs = System.nanoTime()
            playingSinceMs = SystemClock.elapsedRealtime()
        }
        blockedSinceMs = 0L
        AuxMode.apply()
        val st = NativeDirectStream.start(handle)
        startStatus = st
        if (st != 0) {
            DirectOutputState.log("start FAILED status=$st route: ${try { NativeDirectStream.routeInfo(handle) } catch (_: Throwable) { "?" }}")
            try { AudioPathLog.add(AudioPathLog.KIND_ERROR, "OUTPUT START FAILED", "Hifi output", "native start returned $st") } catch (_: Throwable) { }
        }
        if (!started) {
            started = true
            val route = NativeDirectStream.routeInfo(handle)
            DirectOutputState.route = route
            DirectOutputState.log("start=$st route: $route")
        }
    }

    override fun pause() {
        if (released) return
        if (playing) {
            clockAccumNs += System.nanoTime() - clockStartNs
            playing = false
        }
        blockedSinceMs = 0L
        NativeDirectStream.pause(handle)
    }

    /** Hifi 2.73 classic round 30: called whenever the track accepted nothing. Throws a recoverable error when it is dead. */
    @Throws(AudioOutput.WriteException::class)
    private fun noteBlocked() {
        if (!playing) { blockedSinceMs = 0L; return }
        val now = SystemClock.elapsedRealtime()
        if (blockedSinceMs == 0L) { blockedSinceMs = now; blockedPos = NativeDirectStream.position(handle); return }
        if (now - blockedSinceMs < STALL_MS) return
        val pos = NativeDirectStream.position(handle)
        if (pos != blockedPos) { blockedSinceMs = now; blockedPos = pos; return }   // still moving: only a full buffer
        blockedSinceMs = 0L
        val route = try { NativeDirectStream.routeInfo(handle) } catch (_: Throwable) { "?" }
        DirectOutputState.log("output stalled: nothing accepted and no movement for ${STALL_MS} ms (start status $startStatus, position $pos); reopening. route: $route")
        try { AudioPathLog.add(AudioPathLog.KIND_ERROR, "OUTPUT STALLED", "Hifi output", "no progress for ${STALL_MS} ms, start status $startStatus, reopened") } catch (_: Throwable) { }
        throw AudioOutput.WriteException(DEAD_OBJECT, true)
    }

    @Throws(AudioOutput.WriteException::class)
    override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
        if (released) return false
        val frameBytes = channels * inBytes
        while (buffer.remaining() >= frameBytes) {
            val frames = minOf(buffer.remaining() / frameBytes, CHUNK_FRAMES)
            val outLen = convert(buffer, frames)
            val n = NativeDirectStream.write(handle, outBuf, 0, outLen)
            if (n < 0) {
                if (n == WOULD_BLOCK) { noteBlocked(); return false }
                throw AudioOutput.WriteException(n, n == DEAD_OBJECT)
            }
            val accepted = n / 6
            if (accepted <= 0) { noteBlocked(); return false }
            blockedSinceMs = 0L
            try { md5Check.feed(outBuf, accepted, presentationTimeUs) } catch (_: Throwable) { }
            buffer.position(buffer.position() + accepted * frameBytes)
            writtenFrames += accepted
            if (accepted < frames) return false
        }
        // A trailing partial frame cannot be played; drop it so the sink does not wait on it forever.
        if (buffer.hasRemaining()) buffer.position(buffer.limit())
        return true
    }

    override fun flush() {
        if (released) return
        NativeDirectStream.pause(handle)
        NativeDirectStream.flush(handle)
        md5Check.onFlush()
        writtenFrames = 0
        started = false
        playing = false
        clockMode = false
        clockAccumNs = 0
        clockStartNs = 0
        stopAtMs = 0
        positionAnnounced = false
    }

    override fun stop() {
        if (released) return
        if (stopAtMs == 0L) stopAtMs = SystemClock.elapsedRealtime()
        NativeDirectStream.stop(handle)
    }

    override fun release() {
        if (released) return
        released = true
        try { NativeDirectStream.close(handle) } catch (_: Throwable) { }
        // Build 1.62: the sink may open the next track's output before it releases this one. Only the output that is
        // still the current one may switch the "DIRECT active" state off; otherwise the info line wrongly turns orange.
        synchronized(lock) {
            if (live === this) {
                live = null
                DirectOutputState.active = false
            }
        }
        DirectOutputState.log("released ${sampleRateHz} Hz output")
        for (l in listeners) l.onReleased()
    }

    /** Closes this output at once because the next track needs the single DIRECT slot (see [create]). */
    private fun forceClose() {
        if (released) return
        DirectOutputState.log("closing the previous ${sampleRateHz} Hz output to make room for the next track")
        try { NativeDirectStream.pause(handle); NativeDirectStream.flush(handle); NativeDirectStream.stop(handle) } catch (_: Throwable) { }
        release()
    }

    override fun setVolume(volume: Float) {
        // Bit-perfect: no software gain. The stream/hardware volume stays in charge.
    }

    override fun isOffloadedPlayback(): Boolean = false
    override fun getAudioSessionId(): Int = sessionId
    override fun getSampleRate(): Int = sampleRateHz
    override fun getBufferSizeInFrames(): Long = bufferFrames.toLong()

    override fun getPositionUs(): Long {
        if (released) return 0L
        var frames = if (clockMode) -1L else NativeDirectStream.position(handle)
        if (!clockMode && playing && frames <= 0L && writtenFrames > 0 &&
            SystemClock.elapsedRealtime() - playingSinceMs > 2000L) {
            clockMode = true
            DirectOutputState.log("getPosition unavailable or stuck at 0; using the clock for the playback position")
        }
        if (clockMode || frames < 0L) {
            val ns = clockAccumNs + if (playing) System.nanoTime() - clockStartNs else 0L
            frames = ns * sampleRateHz / 1_000_000_000L
        }
        // After stop() everything written must be reported as played within the buffer duration, otherwise the
        // sink would wait for the end of the track forever.
        if (stopAtMs != 0L && frames < writtenFrames &&
            SystemClock.elapsedRealtime() - stopAtMs > bufferFrames * 1000L / sampleRateHz + 700L) {
            frames = writtenFrames
        }
        if (frames > writtenFrames) frames = writtenFrames
        if (!positionAnnounced && frames > 0 && playing) {
            positionAnnounced = true
            for (l in listeners) l.onPositionAdvancing(System.currentTimeMillis())
        }
        return frames * 1_000_000L / sampleRateHz
    }

    override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
    override fun isStalled(): Boolean = false
    override fun addListener(listener: AudioOutput.Listener) { listeners.add(listener) }
    override fun removeListener(listener: AudioOutput.Listener) { listeners.remove(listener) }
    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) { }
    override fun setOffloadDelayPadding(delayInFrames: Int, paddingInFrames: Int) { }
    override fun setOffloadEndOfStream() { }
    override fun attachAuxEffect(effectId: Int) { }
    override fun setAuxEffectSendLevel(level: Float) { }
    override fun setPreferredDevice(preferredDevice: AudioDeviceInfo?) { }

    /** Converts [frames] frames starting at the buffer position to stereo 24-bit packed little-endian in [outBuf]. */
    private fun convert(buffer: ByteBuffer, frames: Int): Int {
        var src = buffer.position()
        var o = 0
        val out = outBuf
        val mono = channels == 1
        for (i in 0 until frames) {
            for (c in 0 until 2) {
                val s = src + (if (mono) 0 else c) * inBytes
                when (inEncoding) {
                    C.ENCODING_PCM_16BIT -> {
                        out[o] = 0
                        out[o + 1] = buffer.get(s)
                        out[o + 2] = buffer.get(s + 1)
                    }
                    C.ENCODING_PCM_24BIT -> {
                        out[o] = buffer.get(s)
                        out[o + 1] = buffer.get(s + 1)
                        out[o + 2] = buffer.get(s + 2)
                    }
                    C.ENCODING_PCM_32BIT -> {
                        out[o] = buffer.get(s + 1)
                        out[o + 1] = buffer.get(s + 2)
                        out[o + 2] = buffer.get(s + 3)
                    }
                    C.ENCODING_PCM_FLOAT -> {
                        // Media3 hands 24-bit (and deeper) PCM over as float (ToFloatPcmAudioProcessor). A float carries a
                        // 24-bit integer exactly (24-bit mantissa), so n / 2^23 -> n is exact: no rounding error, no gain.
                        val bits = (buffer.get(s).toInt() and 0xFF) or
                            ((buffer.get(s + 1).toInt() and 0xFF) shl 8) or
                            ((buffer.get(s + 2).toInt() and 0xFF) shl 16) or
                            ((buffer.get(s + 3).toInt() and 0xFF) shl 24)
                        val f = java.lang.Float.intBitsToFloat(bits)
                        var v = if (f.isNaN()) 0 else Math.round(f * 8388608f)
                        if (v > 8388607) v = 8388607 else if (v < -8388608) v = -8388608
                        out[o] = v.toByte()
                        out[o + 1] = (v shr 8).toByte()
                        out[o + 2] = (v shr 16).toByte()
                    }
                    else -> error("unsupported PCM encoding $inEncoding")
                }
                o += 3
            }
            src += channels * inBytes
        }
        countDepth(o)
        return o
    }

    /** Counts non-zero samples and samples with a non-zero low byte in [outBuf] (24-bit packed, little endian). */
    private fun countDepth(length: Int) {
        if (DirectOutputState.depthVerdict() == 1) return
        var active = 0L
        var low = 0L
        var i = 0
        val b = outBuf
        while (i + 2 < length) {
            val lo = b[i].toInt()
            if (lo != 0) { low++; active++ } else if (b[i + 1].toInt() != 0 || b[i + 2].toInt() != 0) active++
            i += 3
        }
        DirectOutputState.activeSamples += active
        DirectOutputState.lowByteSamples += low
    }

    companion object {
        private const val CHUNK_FRAMES = 2048
        private const val BUFFER_MS = 400
        private const val STALL_MS = 1500L
        private const val WOULD_BLOCK = -11
        private const val DEAD_OBJECT = -32
        private const val FORMAT_PCM_24_BIT_PACKED = 6
        private const val FLAG_DIRECT = 1
        private const val DEMOTE_RETRIES = 10
        private const val DEMOTE_FORCE_CLOSE_AT = 5
        private const val DEMOTE_WAIT_MS = 200L
        // Measured on this phone (dumps + logcat 24 Nov): the boot-time mixer threads are AudioOut_D / _15 / _1D = output ids 13 / 21 / 29;
        // every DIRECT output opened by the app is a NEW thread with a higher id (37, 69, 101, 141 ...).
        private const val LAST_MIXER_OUTPUT_ID = 29

        /**
         * True when the track landed on a mixer thread instead of a DIRECT one. The flags of the route are not readable on this
         * phone (0xfffffc19), so the output id is used: ids up to LAST_MIXER_OUTPUT_ID are the mixer threads. When the flags ARE
         * readable they decide. Unknown = not demoted.
         */
        private fun demoted(handle: Long): Boolean {
            val text = try { NativeDirectStream.routeInfo(handle) } catch (_: Throwable) { return false }
            val flags = Regex("flags=0x([0-9a-fA-F]+)").find(text)?.groupValues?.get(1)?.toLongOrNull(16)
            if (flags != null && flags != 0xFFFFFC19L) return (flags and 1L) == 0L
            val id = Regex("\\(id (\\d+)\\)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return false
            return id <= LAST_MIXER_OUTPUT_ID
        }

        // The output that is currently open (the policy allows only one DIRECT track at a time).
        private val lock = Any()
        private var live: DirectAudioOutput? = null

        /**
         * Hifi 2.73 classic 130 (route re-check after a headset event): the route of the output that is open right now, read again.
         * Returns the route text when that output sits on a mixer thread, null when it is on DIRECT or no DIRECT output is open.
         * Read only: it closes and changes nothing.
         */
        fun liveRouteIfDemoted(): String? {
            val o = synchronized(lock) { live } ?: return null
            return try {
                if (demoted(o.handle)) NativeDirectStream.routeInfo(o.handle) else null
            } catch (_: Throwable) { null }
        }

        fun bytesPerSample(encoding: Int): Int = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT -> 4
            C.ENCODING_PCM_FLOAT -> 4
            else -> 0
        }

        /** Bit depth the PCM at the output really carries (float is the 24-bit carrier Media3 uses for 24-bit files). */
        fun carriedBits(encoding: Int): Int = when (encoding) {
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_FLOAT -> 24
            C.ENCODING_PCM_32BIT -> 32
            else -> 0
        }

        fun isEligible(encoding: Int, sampleRate: Int, channelCount: Int): Boolean =
            bytesPerSample(encoding) > 0 && sampleRate in 8000..192000 && (channelCount == 1 || channelCount == 2)

        fun describeInput(encoding: Int): String = when (encoding) {
            C.ENCODING_PCM_16BIT -> "PCM 16-bit padded to 24-bit"
            C.ENCODING_PCM_24BIT -> "PCM 24-bit"
            C.ENCODING_PCM_32BIT -> "PCM 32-bit (top 24 bits)"
            C.ENCODING_PCM_FLOAT -> "PCM 24-bit"
            else -> "encoding $encoding"
        }

        /** Opens the native DIRECT track for this configuration, or returns null (the provider then reports an error; there is no other output). */
        fun create(config: AudioOutputProvider.OutputConfig): DirectAudioOutput? {
            val channels = if (config.channelMask == android.media.AudioFormat.CHANNEL_OUT_MONO) 1 else 2
            if (config.isTunneling || config.isOffload) return null
            if (!isEligible(config.encoding, config.sampleRate, channels)) return null
            if (!NativeDirectStream.ensureLoaded()) {
                DirectOutputState.log("native DIRECT unavailable: ${NativeDirectStream.loadError}")
                return null
            }
            AuxMode.apply()
            // The previous track's DIRECT output may still be closing; the policy allows one DIRECT track at a time.
            // Build 1.62: wait up to ~2 s for it to close by itself; if it is still open then, the sink has already asked for
            // the next track's output, so the old one is no longer needed and is closed here instead of failing playback.
            var handle = NativeDirectStream.open(config.sampleRate, FORMAT_PCM_24_BIT_PACKED, FLAG_DIRECT, BUFFER_MS)
            var attempts = 0
            while (handle == 0L && attempts++ < 40) {
                if (attempts == 20) {
                    val old = synchronized(lock) { live }
                    old?.forceClose()
                }
                try { Thread.sleep(100) } catch (_: InterruptedException) { break }
                handle = NativeDirectStream.open(config.sampleRate, FORMAT_PCM_24_BIT_PACKED, FLAG_DIRECT, BUFFER_MS)
            }
            // Hifi 2026-11-24: the policy can ACCEPT the open but demote the track to the mixer (flags without DIRECT, 48 kHz, 16-bit
            // HAL). Seen when the headset is plugged in while a track is playing: the new track was opened 6 ms after the audio
            // patch changed, while the old DIRECT output was still there. The route is read back right after open; a demoted
            // track is closed and the DIRECT open is repeated for about two seconds. If it is still on the mixer after that, the
            // open FAILS (null -> playback error): never play through the mixer without telling the user.
            var demotedTries = 0
            while (handle != 0L && demotedTries < DEMOTE_RETRIES && demoted(handle)) {
                demotedTries++
                DirectOutputState.log("DIRECT request was demoted to the mixer (${NativeDirectStream.routeInfo(handle)}); reopening $demotedTries/$DEMOTE_RETRIES")
                try { NativeDirectStream.close(handle) } catch (_: Throwable) { }
                handle = 0L
                if (demotedTries == DEMOTE_FORCE_CLOSE_AT) {
                    val old = synchronized(lock) { live }
                    old?.forceClose()
                }
                try { Thread.sleep(DEMOTE_WAIT_MS) } catch (_: InterruptedException) { break }
                handle = NativeDirectStream.open(config.sampleRate, FORMAT_PCM_24_BIT_PACKED, FLAG_DIRECT, BUFFER_MS)
            }
            if (handle != 0L && demoted(handle)) {
                // Strict mode: no silent playback through the mixer. The track is closed and the open fails like any other failed
                // DIRECT open (playback error), so the user sees that something is wrong and can press play again.
                DirectOutputState.log("DIRECT output refused: still on the mixer after $demotedTries reopen(s) (${config.sampleRate} Hz); route: ${NativeDirectStream.routeInfo(handle)}")
                try { NativeDirectStream.close(handle) } catch (_: Throwable) { }
                return null
            }
            if (demotedTries > 0 && handle != 0L) {
                DirectOutputState.log("DIRECT output obtained after $demotedTries reopen(s); route: ${NativeDirectStream.routeInfo(handle)}")
            }
            if (handle == 0L) {
                DirectOutputState.log("native DIRECT open failed (${config.sampleRate} Hz): ${NativeDirectStream.lastLog()}")
                return null
            }
            val bufferFrames = (config.sampleRate.toLong() * BUFFER_MS / 1000).toInt()
            val session = NativeDirectStream.session(handle)
            val output = DirectAudioOutput(handle, config.sampleRate, channels, config.encoding, bytesPerSample(config.encoding),
                bufferFrames, session)
            synchronized(lock) { live = output }
            DirectOutputState.rate = config.sampleRate
            DirectOutputState.sourceLabel = describeInput(config.encoding)
            DirectOutputState.inputBits = carriedBits(config.encoding)
            DirectOutputState.resetDepthCheck()
            DirectOutputState.active = true
            DirectOutputState.route = NativeDirectStream.routeInfo(handle)
            DirectOutputState.log("opened ${config.sampleRate} Hz ${channels}ch from ${describeInput(config.encoding)} -> 24-bit packed DIRECT, buffer $bufferFrames frames, route: ${DirectOutputState.route}")
            return output
        }
    }
}
