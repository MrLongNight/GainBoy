package io.github.mrlongnight.gainboy.dsp

import java.nio.ByteBuffer

internal class ReusableOutputBufferPool {
    private var retainedBuffer: ByteBuffer? = null
    private var retainedCapacityBytes = 0

    fun retain(buffer: ByteBuffer) {
        check(buffer.isDirect) { "Media3 output storage must be direct" }
        retainedBuffer = buffer
        retainedCapacityBytes = buffer.capacity()
    }

    fun requireLease(candidate: ByteBuffer, requiredBytes: Int) {
        check(candidate === retainedBuffer) { "Media3 replaced the preallocated output buffer" }
        check(requiredBytes in 0..retainedCapacityBytes) {
            "Output request $requiredBytes exceeds the preallocated pool capacity $retainedCapacityBytes"
        }
    }

    fun clear() {
        retainedBuffer = null
        retainedCapacityBytes = 0
    }
}
