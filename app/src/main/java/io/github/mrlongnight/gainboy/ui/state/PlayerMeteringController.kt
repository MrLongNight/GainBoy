package io.github.mrlongnight.gainboy.ui.state

import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Owns the foreground-only meter polling loop and its reusable UI-side snapshots. */
internal class PlayerMeteringController(
    private val scope: CoroutineScope,
    private val publish: (DspMetering) -> Unit
) {
    private val buffers = arrayOf(DspMeteringSnapshot(), DspMeteringSnapshot())
    private var nextBuffer = 0
    private var job: Job? = null

    fun setForeground(foreground: Boolean) {
        if (foreground) {
            DspEngineBridge.setMeteringActive(true)
            if (job?.isActive != true) {
                job = scope.launch {
                    while (isActive) {
                        val target = buffers[nextBuffer]
                        DspEngineBridge.copyMeteringSnapshotTo(target)
                        publish(target)
                        nextBuffer = nextBuffer xor 1
                        delay(METERING_INTERVAL_MS)
                    }
                }
            }
        } else {
            job?.cancel()
            job = null
            DspEngineBridge.setMeteringActive(false)
            publish(DspMetering.EMPTY)
            nextBuffer = 0
        }
    }

    private companion object {
        const val METERING_INTERVAL_MS = 16L
    }
}
