package io.github.mrlongnight.gainboy.service
import io.github.mrlongnight.gainboy.dsp.DspChain
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.freezeForHandoff
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
/** Thread-safe settings/meter bridge; never retains Android components. */
object DspEngineBridge{
 private val settings=AtomicReference(DspSettings().freezeForHandoff());private val active=AtomicBoolean(false);private val chain=AtomicReference<DspChain?>(null)
 fun setSettings(value:DspSettings){val frozen=value.freezeForHandoff();settings.set(frozen);chain.get()?.updateSettings(frozen)}
 fun currentSettings()=settings.get()
 fun setMeteringActive(value:Boolean){active.set(value);chain.get()?.setMeteringActive(value)}
 fun isMeteringActive()=active.get()
 fun readMeteringSnapshot():DspMetering =
  chain.get()?.readMeteringSnapshot() ?: DspMetering.EMPTY
 fun copyMeteringSnapshotTo(target:DspMeteringSnapshot){
  chain.get()?.copyMeteringSnapshotTo(target) ?: target.copyFrom(DspMetering.EMPTY)
 }
 fun lookaheadLatencyUs():Long = chain.get()?.lookaheadLatencyUs ?: 0L
 internal fun attachChain(value:DspChain){
  chain.set(value)
  // Re-read after publishing to the audio thread so a concurrent UI update cannot be overwritten by a stale snapshot.
  while(true){
   val latest=settings.get()
   value.updateSettings(latest)
   if(settings.get()===latest)break
  }
  while(true){
   val latest=active.get()
   value.setMeteringActive(latest)
   if(active.get()==latest)break
  }
 }
 internal fun detachChain(value:DspChain){chain.compareAndSet(value,null)}
}