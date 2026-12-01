package io.github.mrlongnight.gainboy.dsp.model

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Bounded, allocation-free publication surface for preallocated stereo RMS frames.
 * Emitted arrays are borrowed audio-thread buffers; consumers must copy scalar values before retaining them.
 */
object StereoRmsEvents {
    const val INTERVAL_MILLIS = 50L

    private val mutableFlow = MutableSharedFlow<FloatArray>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val warmupFrame = FloatArray(2)

    init {
        // Force SharedFlow replay-buffer creation before a DSP stage can publish from its audio callback.
        mutableFlow.tryEmit(warmupFrame)
    }

    val flow: SharedFlow<FloatArray> = mutableFlow.asSharedFlow()

    internal fun publish(preallocatedFrame: FloatArray) {
        mutableFlow.tryEmit(preallocatedFrame)
    }
}
