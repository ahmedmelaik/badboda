package com.melaik.badboda.feature.music

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Keeps the last seconds of the song's own sound as it passes through the player, so a picture
 * can move with it. It reads the player, not the microphone, so it needs no permission.
 */
object SoundTap : TeeAudioProcessor.AudioBufferSink {
    private const val SIZE = 1 shl 18
    private val ring = FloatArray(SIZE)

    @Volatile private var written = 0L

    @Volatile var sampleRate = 44_100
        private set
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT

    // the sound is handed over a little before it is heard: this clock follows what is heard
    private var heardBase = 0L
    private var heardSince = 0L
    private var playing = false
    private var speed = 1f

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8_000)
        channels = channelCount.coerceAtLeast(1)
        this.encoding = encoding
        synchronized(this) {
            heardBase = written
            heardSince = SystemClock.elapsedRealtime()
        }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val data = buffer.order(ByteOrder.nativeOrder())
        var at = written
        when (encoding) {
            C.ENCODING_PCM_16BIT -> while (data.remaining() >= 2 * channels) {
                var sum = 0f
                repeat(channels) { sum += data.short / 32_768f }
                ring[(at++ and (SIZE - 1L)).toInt()] = sum / channels
            }
            C.ENCODING_PCM_FLOAT -> while (data.remaining() >= 4 * channels) {
                var sum = 0f
                repeat(channels) { sum += data.float }
                ring[(at++ and (SIZE - 1L)).toInt()] = sum / channels
            }
        }
        written = at
    }

    /** Called by the player whenever it starts, stops or changes speed. */
    fun onPlayback(isPlaying: Boolean, newSpeed: Float) = synchronized(this) {
        heardBase = heard()
        heardSince = SystemClock.elapsedRealtime()
        playing = isPlaying
        speed = newSpeed
    }

    private fun heard(): Long =
        if (!playing) heardBase
        else heardBase + ((SystemClock.elapsedRealtime() - heardSince) * speed * sampleRate / 1000f).toLong()

    /** Copies the samples being heard now into [out]; false when there is nothing to hear. */
    fun read(out: FloatArray): Boolean = synchronized(this) {
        if (!playing) return false
        val last = written
        var end = heard()
        // lost count (a device change, a stall): start again a usual buffer behind
        if (end > last || last - end > sampleRate * 2L) {
            end = (last - sampleRate / 4).coerceAtLeast(0)
            heardBase = end
            heardSince = SystemClock.elapsedRealtime()
        }
        if (end < out.size) return false
        for (i in out.indices) out[i] = ring[((end - out.size + i) and (SIZE - 1L)).toInt()]
        true
    }

    /** The normal player parts, with this tap on the way to the loudspeaker. */
    fun renderers(context: Context): DefaultRenderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(TeeAudioProcessor(SoundTap)))
                .build()
    }
}
