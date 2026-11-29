package io.github.mrlongnight.gainboy.service
import io.github.mrlongnight.gainboy.dsp.DspChain
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
/** Thread-safe settings/meter bridge; never retains Android components. */
object DspEngineBridge{
 private val settings=AtomicReference(DspSettings());private val active=AtomicBoolean(false);private val chain=AtomicReference<DspChain?>(null)
 fun setSettings(value:DspSettings){settings.set(value);chain.get()?.updateSettings(value)}
 fun currentSettings()=settings.get()
 fun setMeteringActive(value:Boolean){active.set(value);chain.get()?.setMeteringActive(value)}
 fun isMeteringActive()=active.get()
 fun readMeteringSnapshot():DspMetering =
  chain.get()?.readMeteringSnapshot() ?: DspMetering.EMPTY
 fun lookaheadLatencyUs():Long = chain.get()?.lookaheadLatencyUs ?: 0L
 internal fun attachChain(value:DspChain){chain.set(value);value.updateSettings(settings.get());value.setMeteringActive(active.get())}
 internal fun detachChain(value:DspChain){chain.compareAndSet(value,null)}
}