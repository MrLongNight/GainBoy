package io.github.mrlongnight.gainboy.dsp.math

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Streaming, in-place 2048 point radix-2 FFT. All working memory is allocated once. */
class FftEngine(private val displayBinCount: Int = 64) {
    companion object {
        const val FFT_SIZE = 2048
        const val SUB_BASS_DISPLAY_BINS = 15 // 20 * 1000^(15/64) is approximately 100 Hz.
        private const val HALF = FFT_SIZE / 2
    }
    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)
    private val ring = FloatArray(FFT_SIZE)
    private val window = FloatArray(FFT_SIZE)
    private val twiddleCos = FloatArray(HALF)
    private val twiddleSin = FloatArray(HALF)
    private val mapStart = IntArray(displayBinCount)
    private val mapEnd = IntArray(displayBinCount)
    private var writeIndex = 0
    private var amplitudeScale = 0f
    var dominantBin: Int = 0
        private set
    var windowsProcessed: Long = 0L
        private set
    val displayBins = FloatArray(displayBinCount)

    init {
        var windowSum = 0.0
        var i = 0
        while (i < FFT_SIZE) {
            window[i] = (0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
            windowSum += window[i]
            i++
        }
        // A Hann window has ~0.5 coherent gain. Normalize by its actual sum so
        // a bin-centered sinus is reported at its input peak amplitude.
        amplitudeScale = (2.0 / windowSum).toFloat()
        i = 0
        while (i < HALF) {
            val angle = 2.0 * PI * i / FFT_SIZE
            twiddleCos[i] = cos(angle).toFloat()
            twiddleSin[i] = -sin(angle).toFloat()
            i++
        }
        configure(48000)
    }

    fun configure(sampleRate: Int) {
        val rate = sampleRate.coerceAtLeast(8000)
        val minBin = max(1, (20.0 * FFT_SIZE / rate).toInt())
        val maxBin = min(HALF - 1, (20000.0 * FFT_SIZE / rate).toInt()).coerceAtLeast(minBin + 1)
        var i = 0
        while (i < displayBinCount) {
            val lowHz = 20.0 * Math.pow(1000.0, i.toDouble() / displayBinCount)
            val highHz = 20.0 * Math.pow(1000.0, (i + 1).toDouble() / displayBinCount)
            mapStart[i] = max(minBin, (lowHz * FFT_SIZE / rate).toInt()).coerceAtMost(maxBin)
            mapEnd[i] = max(mapStart[i] + 1, (highHz * FFT_SIZE / rate).toInt() + 1).coerceAtMost(maxBin + 1)
            i++
        }
        reset()
    }

    fun reset() {
        ring.fill(0f); displayBins.fill(0f)
        writeIndex = 0; dominantBin = 0; windowsProcessed = 0L
    }

    /** Pushes a mono fold-down of the block; a new spectrum is produced every 2048 samples. */
    fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, channelCount: Int) {
        var i = 0
        while (i < frameCount) {
            val r = if (channelCount > 1) right[i] else left[i]
            val sample = (left[i] + r) * 0.5f
            ring[writeIndex] = if (sample.isFinite()) sample else 0f
            writeIndex++
            if (writeIndex == FFT_SIZE) { transformRing(); writeIndex = 0 }
            i++
        }
    }

    private fun transformRing() {
        var i = 0
        while (i < FFT_SIZE) {
            real[i] = ring[(writeIndex + i) and (FFT_SIZE - 1)] * window[i]
            imag[i] = 0f
            i++
        }
        fftInPlace()
        var best = 1
        var bestMagnitude = 0f
        i = 1
        while (i < HALF) {
            val magnitude = sqrt(real[i] * real[i] + imag[i] * imag[i])
            if (magnitude > bestMagnitude) { bestMagnitude = magnitude; best = i }
            i++
        }
        dominantBin = best
        i = 0
        while (i < displayBinCount) {
            var peak = 0f
            var bin = mapStart[i]
            while (bin < mapEnd[i]) {
                val magnitude = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]) * amplitudeScale
                if (magnitude > peak) peak = magnitude
                bin++
            }
            displayBins[i] = if (peak.isFinite()) peak else 0f
            i++
        }
        windowsProcessed++
    }

    private fun fftInPlace() {
        var j = 0
        var i = 1
        while (i < FFT_SIZE) {
            var bit = FFT_SIZE shr 1
            while ((j and bit) != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = real[i]; real[i] = real[j]; real[j] = t
                t = imag[i]; imag[i] = imag[j]; imag[j] = t
            }
            i++
        }
        var length = 2
        while (length <= FFT_SIZE) {
            val halfLength = length shr 1
            val stride = FFT_SIZE / length
            var start = 0
            while (start < FFT_SIZE) {
                var k = 0
                while (k < halfLength) {
                    val twiddle = k * stride
                    val wr = twiddleCos[twiddle]; val wi = twiddleSin[twiddle]
                    val even = start + k; val odd = even + halfLength
                    val tr = wr * real[odd] - wi * imag[odd]
                    val ti = wr * imag[odd] + wi * real[odd]
                    real[odd] = real[even] - tr; imag[odd] = imag[even] - ti
                    real[even] += tr; imag[even] += ti
                    k++
                }
                start += length
            }
            length = length shl 1
        }
    }
}