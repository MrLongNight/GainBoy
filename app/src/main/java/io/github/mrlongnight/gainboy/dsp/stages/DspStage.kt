package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.model.DspSettings

/** A configured, reusable DSP stage. Audio buffers are supplied by the caller. */
interface DspStage {
    fun configure(sampleRate: Int, channelCount: Int)
    fun reset()
    fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings)
}
