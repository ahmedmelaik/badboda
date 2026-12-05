package com.melaik.badboda.feature.music

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlin.math.abs

/** Ready-made sound presets. Gains are in dB for 60 Hz, 230 Hz, 910 Hz, 3.6 kHz and 14 kHz. */
enum class EqPreset(val gainsDb: FloatArray, val bassBoost: Int) {
    FLAT(floatArrayOf(0f, 0f, 0f, 0f, 0f), 0),
    BASS(floatArrayOf(6f, 4f, 0f, 0f, 1f), 600),
    VOCAL(floatArrayOf(-2f, -1f, 4f, 4f, 1f), 0),
    TREBLE(floatArrayOf(-1f, 0f, 0f, 4f, 6f), 0),
    ROCK(floatArrayOf(5f, 3f, -1f, 3f, 5f), 300),
    POP(floatArrayOf(-1f, 2f, 5f, 2f, -1f), 0),
    CLASSICAL(floatArrayOf(4f, 2f, -1f, 2f, 4f), 0),
    JAZZ(floatArrayOf(3f, 1f, 2f, 3f, 4f), 100),
    SPOKEN(floatArrayOf(-4f, -2f, 5f, 4f, 0f), 0),
    CUSTOM(floatArrayOf(0f, 0f, 0f, 0f, 0f), 0),
}

/** The 5 reference frequencies (Hz) the preset gains are defined at. */
val EqReferenceFreqs = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

/**
 * Applies the chosen equalizer to the music player's audio session.
 * Works with whatever bands the phone offers by matching each band to the
 * closest reference frequency.
 */
class EqualizerController(sessionId: Int) {
    private val equalizer: Equalizer? = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bass: BassBoost? = runCatching { BassBoost(0, sessionId) }.getOrNull()

    fun apply(enabled: Boolean, preset: EqPreset, customDb: FloatArray) {
        val eq = equalizer ?: return
        runCatching {
            val gains = if (preset == EqPreset.CUSTOM) customDb else preset.gainsDb
            val range = eq.bandLevelRange // millibels
            for (band in 0 until eq.numberOfBands) {
                val centerHz = eq.getCenterFreq(band.toShort()) / 1000f
                val idx = EqReferenceFreqs.indices.minByOrNull { abs(EqReferenceFreqs[it] - centerHz) } ?: 0
                val mb = (gains[idx] * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                eq.setBandLevel(band.toShort(), mb.toShort())
            }
            eq.setEnabled(enabled && preset != EqPreset.FLAT)
        }
        runCatching {
            bass?.let {
                if (it.strengthSupported) it.setStrength(preset.bassBoost.toShort())
                it.setEnabled(enabled && preset.bassBoost > 0)
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bass?.release() }
    }
}
