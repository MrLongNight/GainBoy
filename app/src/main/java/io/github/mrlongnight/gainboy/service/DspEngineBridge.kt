package io.github.mrlongnight.gainboy.service

import io.github.mrlongnight.gainboy.dsp.DspChain
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.freezeForHandoff

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Thread-safe settings/meter bridge; never retains Android components. */
object DspEngineBridge {
    private val settings = AtomicReference(DspSettings().freezeForHandoff())
    private val active = AtomicBoolean(false)
    private val chain = AtomicReference<DspChain?>(null)

    /** Set by the playback service. While non-null it overrides any trim sent by the UI. */
    private var serviceTrimDb: Float? = null

    @Synchronized
    fun setSettings(value: DspSettings) {
        val trim = serviceTrimDb
        publish(if (trim == null) value else value.copy(automaticTrimDb = trim))
    }

    @Synchronized
    internal fun setTrackTrimDb(trimDb: Float) {
        serviceTrimDb = trimDb
        publish(settings.get().copy(automaticTrimDb = trimDb))
    }

    @Synchronized
    internal fun clearTrackTrim() {
        serviceTrimDb = null
    }

    private fun publish(value: DspSettings) {
        val frozen = value.freezeForHandoff()
        settings.set(frozen)
        chain.get()?.updateSettings(frozen)
    }

    fun currentSettings() = settings.get()

    @Synchronized
    fun setMeteringActive(value: Boolean) {
        active.set(value)
        chain.get()?.setMeteringActive(value)
    }

    fun isMeteringActive() = active.get()

    fun readMeteringSnapshot(): DspMetering =
        chain.get()?.readMeteringSnapshot() ?: DspMetering.EMPTY

    fun copyMeteringSnapshotTo(target: DspMeteringSnapshot) {
        chain.get()?.copyMeteringSnapshotTo(target) ?: target.copyFrom(DspMetering.EMPTY)
    }

    fun lookaheadLatencyUs(): Long =
        chain.get()?.lookaheadLatencyUs ?: 0L

    @Synchronized
    internal fun attachChain(value: DspChain) {
        value.updateSettings(settings.get())
        value.setMeteringActive(active.get())
        chain.set(value)
    }

    internal fun detachChain(value: DspChain) {
        chain.compareAndSet(value, null)
    }
}
