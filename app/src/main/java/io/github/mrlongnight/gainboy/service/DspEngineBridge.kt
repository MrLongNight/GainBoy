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
 fun readMeteringSnapshot():DspMetering{
  val s=chain.get()?.readMeteringSnapshot()?:return DspMetering()
  return DspMetering(fftBins=s.fftBins.toList(),inputPeakL=s.inputPeakL,inputPeakR=s.inputPeakR,outputPeakL=s.outputPeakL,outputPeakR=s.outputPeakR,inputRmsL=s.inputRmsL,inputRmsR=s.inputRmsR,outputRmsL=s.outputRmsL,outputRmsR=s.outputRmsR,shortTermLufs=s.shortTermLufs,limiterGainReductionDb=s.limiterGainReductionDb,agcGainDb=s.agcGainDb,balancerGainsDb=s.balancerGainsDb.toList(),breakFreeze=s.breakFreeze,bandKillFreeze=s.bandKillFreeze.toList())
 }
 internal fun attachChain(value:DspChain){chain.set(value);value.updateSettings(settings.get());value.setMeteringActive(active.get())}
 internal fun detachChain(value:DspChain){chain.compareAndSet(value,null)}
}