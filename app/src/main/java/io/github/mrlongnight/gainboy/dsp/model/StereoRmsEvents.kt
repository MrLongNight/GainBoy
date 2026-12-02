package io.github.mrlongnight.gainboy.dsp.model

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Immutable scalar copy of the most recent stereo output-meter window. */
data class StereoRmsFrame(
    val leftRms: Float,
    val rightRms: Float,
    val leftPeak: Float,
    val rightPeak: Float
) {
    companion object {
        val EMPTY = StereoRmsFrame(0f, 0f, 0f, 0f)
    }
}

/**
 * Bounded notification stream plus an atomic latest-value snapshot.
 * The audio thread only packs primitive values and emits the singleton Unit; consumers never
 * receive a reference to a reusable mutable audio-thread array.
 */
object StereoRmsEvents {
    const val INTERVAL_MILLIS = 25L

    private val latestRms = AtomicLong(packPair(0f, 0f))
    private val latestPeak = AtomicLong(packPair(0f, 0f))
    private val writeSequence = AtomicLong(0L)

    private val mutableFlow = MutableSharedFlow<Unit>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    init {
        // Warm the replay slot before any audio callback can signal a new meter frame.
        mutableFlow.tryEmit(Unit)
    }

    val flow: SharedFlow<Unit> = mutableFlow.asSharedFlow()

    /** Called by the UI collector, never by the audio callback. Returns a stable scalar snapshot. */
    fun readLatest(): StereoRmsFrame {
        while (true) {
            val before = writeSequence.get()
            if ((before and 1L) != 0L) continue
            val rms = latestRms.get()
            val peak = latestPeak.get()
            val after = writeSequence.get()
            if (before == after) {
                return StereoRmsFrame(
                    unpackFirst(rms),
                    unpackSecond(rms),
                    unpackFirst(peak),
                    unpackSecond(peak)
                )
            }
        }
    }

    /** Primitive-only publication; safe for the real-time audio thread. */
    internal fun publish(leftRms: Float, rightRms: Float, leftPeak: Float, rightPeak: Float) {
        writeSequence.incrementAndGet()
        latestRms.set(packPair(leftRms, rightRms))
        latestPeak.set(packPair(leftPeak, rightPeak))
        writeSequence.incrementAndGet()
        mutableFlow.tryEmit(Unit)
    }

    internal fun reset() {
        writeSequence.incrementAndGet()
        latestRms.set(packPair(0f, 0f))
        latestPeak.set(packPair(0f, 0f))
        writeSequence.incrementAndGet()
        mutableFlow.tryEmit(Unit)
    }

    private fun packPair(first: Float, second: Float): Long =
        (java.lang.Float.floatToRawIntBits(first).toLong() shl 32) or
            (java.lang.Float.floatToRawIntBits(second).toLong() and 0xFFFF_FFFFL)

    private fun unpackFirst(packed: Long): Float =
        java.lang.Float.intBitsToFloat((packed shr 32).toInt())

    private fun unpackSecond(packed: Long): Float =
        java.lang.Float.intBitsToFloat(packed.toInt())
}
