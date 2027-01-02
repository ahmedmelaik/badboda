package com.melaik.badboda.feature.music.stage

import com.melaik.badboda.feature.music.SoundTap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** What the drawings see of the sound: 48 bands from low to high, the wave itself and the beat. */
class Spectrum {
    val bands = FloatArray(BANDS)
    val peaks = FloatArray(BANDS)
    val wave = FloatArray(WAVE)
    var bass = 0f
    var level = 0f

    private val samples = FloatArray(N)
    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val fresh = FloatArray(BANDS)
    private var loudest = 0.5f

    fun update() {
        val sound = SoundTap.read(samples)
        if (sound) {
            for (i in 0 until N) {
                re[i] = samples[i] * WINDOW[i]
                im[i] = 0f
            }
            fft(re, im)
            val rate = SoundTap.sampleRate.toFloat()
            var top = 0f
            for (k in 0 until BANDS) {
                val from = 42f * RATIO.pow(k) * N / rate
                val to = 42f * RATIO.pow(k + 1) * N / rate
                var m = at(from)
                var bin = from.toInt() + 1
                while (bin < to && bin < N / 2) m = max(m, hypot(re[bin], im[bin++]))
                // high notes carry less energy: lift them a little
                val db = 20f * log10(m / (N / 4f) + 1e-6f) + k * 0.42f
                fresh[k] = ((db + 62f) / 56f).coerceIn(0f, 1f)
                top = max(top, fresh[k])
            }
            // quiet songs move as much as loud ones
            loudest = max(top, loudest * 0.9965f).coerceAtLeast(0.34f)
            for (k in 0 until BANDS) fresh[k] = (fresh[k] / loudest).pow(1.9f)
        } else {
            fresh.fill(0f)
        }
        for (k in 0 until BANDS) {
            bands[k] += (fresh[k] - bands[k]) * if (fresh[k] > bands[k]) 0.62f else 0.16f
            peaks[k] = max(bands[k], peaks[k] - 0.008f)
        }
        for (i in 0 until WAVE) {
            val s = if (sound) samples[N - WAVE * 4 + i * 4] * 1.5f / loudest else 0f
            wave[i] += (s.coerceIn(-1f, 1f) - wave[i]) * 0.55f
        }
        var low = 0f
        for (k in 0 until 8) low += bands[k] / 8
        bass += (low - bass) * if (low > bass) 0.7f else 0.14f
        level += (bands.average().toFloat() - level) * 0.25f
    }

    private fun at(bin: Float): Float {
        val i = bin.toInt().coerceIn(0, N / 2 - 2)
        val f = bin - i
        return hypot(re[i], im[i]) * (1 - f) + hypot(re[i + 1], im[i + 1]) * f
    }

    companion object {
        const val BANDS = 48
        const val WAVE = 256
        private const val N = 2048
        private val RATIO = (14_000f / 42f).pow(1f / BANDS)
        private val WINDOW = FloatArray(N) { 0.5f - 0.5f * cos(2f * PI.toFloat() * it / (N - 1)) }

        /** A still, lively moment for the choices in the panel. */
        val sample = Spectrum().apply {
            for (k in 0 until BANDS) {
                bands[k] = (0.25f + 0.75f * abs(sin(k * 0.52f + 0.6f) * cos(k * 0.19f))) * (1f - k * 0.008f)
                peaks[k] = (bands[k] + 0.1f).coerceAtMost(1f)
            }
            for (i in 0 until WAVE) wave[i] = 0.7f * sin(i * 0.11f) * sin(i * 0.031f + 0.5f)
            bass = 0.7f
            level = 0.5f
        }

        private fun fft(re: FloatArray, im: FloatArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val a = re[i]; re[i] = re[j]; re[j] = a
                    val b = im[i]; im[i] = im[j]; im[j] = b
                }
            }
            var len = 2
            while (len <= n) {
                val angle = -2.0 * PI / len
                val wr = cos(angle).toFloat()
                val wi = sin(angle).toFloat()
                var i = 0
                while (i < n) {
                    var cr = 1f
                    var ci = 0f
                    for (k in 0 until len / 2) {
                        val p = i + k
                        val q = p + len / 2
                        val xr = re[q] * cr - im[q] * ci
                        val xi = re[q] * ci + im[q] * cr
                        re[q] = re[p] - xr; im[q] = im[p] - xi
                        re[p] += xr; im[p] += xi
                        val next = cr * wr - ci * wi
                        ci = cr * wi + ci * wr
                        cr = next
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}
