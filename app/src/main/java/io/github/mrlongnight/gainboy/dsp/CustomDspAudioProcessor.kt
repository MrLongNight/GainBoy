package io.github.mrlongnight.gainboy.dsp
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder
/** Media3 adapter with reusable block buffers. */
class CustomDspAudioProcessor:BaseAudioProcessor(){
 private val chain=DspChain()
 private val left=FloatArray(BLOCK_FRAMES);private val right=FloatArray(BLOCK_FRAMES)
 private var channels=2;private var encoding=C.ENCODING_INVALID;private var bytesPerSample=0
 override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat{
  val valid=inputAudioFormat.encoding==C.ENCODING_PCM_16BIT||inputAudioFormat.encoding==C.ENCODING_PCM_FLOAT
  if(!valid||inputAudioFormat.channelCount !in 1..2||inputAudioFormat.sampleRate<=0){encoding=C.ENCODING_INVALID;return AudioProcessor.AudioFormat.NOT_SET}
  channels=inputAudioFormat.channelCount;encoding=inputAudioFormat.encoding;bytesPerSample=if(encoding==C.ENCODING_PCM_16BIT)2 else 4
  chain.configure(inputAudioFormat.sampleRate,channels);DspEngineBridge.attachChain(chain);return inputAudioFormat
 }
 override fun queueInput(inputBuffer:ByteBuffer){
  if(encoding==C.ENCODING_INVALID||!inputBuffer.hasRemaining())return
  val oldOrder=inputBuffer.order();inputBuffer.order(ByteOrder.nativeOrder())
  val bpf=bytesPerSample*channels;val complete=inputBuffer.remaining()/bpf
  if(complete==0){inputBuffer.position(inputBuffer.limit());inputBuffer.order(oldOrder);return}
  val output=replaceOutputBuffer(complete*bpf).order(ByteOrder.nativeOrder())
  var remaining=complete
  while(remaining>0){
   val frames=minOf(remaining,BLOCK_FRAMES)
   if(encoding==C.ENCODING_PCM_16BIT){if(channels==2)PcmCodec.decodePcm16Stereo(inputBuffer,left,right,frames) else {PcmCodec.decodePcm16(inputBuffer,left,frames);copyMono(frames)}}
   else {if(channels==2)PcmCodec.decodeFloatStereo(inputBuffer,left,right,frames) else {PcmCodec.decodeFloat(inputBuffer,left,frames);copyMono(frames)}}
   chain.processBlock(left,right,frames)
   if(encoding==C.ENCODING_PCM_16BIT){if(channels==2)PcmCodec.encodePcm16Stereo(left,right,output,frames) else PcmCodec.encodePcm16(left,output,frames)}
   else {if(channels==2)PcmCodec.encodeFloatStereo(left,right,output,frames) else PcmCodec.encodeFloat(left,output,frames)}
   remaining-=frames
  }
  inputBuffer.position(inputBuffer.limit());inputBuffer.order(oldOrder);output.flip()
 }
 /** Flush the limiter's delayed tail so the final lookahead window is not truncated at track end. */
 override fun onQueueEndOfStream(){
  val framesToDrain=chain.lookaheadLatencySamples
  if(encoding==C.ENCODING_INVALID||framesToDrain<=0)return
  val bytesPerFrame=bytesPerSample*channels
  val output=replaceOutputBuffer(framesToDrain*bytesPerFrame).order(ByteOrder.nativeOrder())
  var remaining=framesToDrain
  while(remaining>0){
   val frames=minOf(remaining,BLOCK_FRAMES)
   left.fill(0f,0,frames);right.fill(0f,0,frames)
   chain.processEndOfStreamPadding(left,right,frames)
   if(encoding==C.ENCODING_PCM_16BIT){
    if(channels==2)PcmCodec.encodePcm16Stereo(left,right,output,frames) else PcmCodec.encodePcm16(left,output,frames)
   }else{
    if(channels==2)PcmCodec.encodeFloatStereo(left,right,output,frames) else PcmCodec.encodeFloat(left,output,frames)
   }
   remaining-=frames
  }
  output.flip()
 }
 override fun onFlush(){chain.reset();chain.setMeteringActive(DspEngineBridge.isMeteringActive())}
 override fun onReset(){chain.reset();DspEngineBridge.detachChain(chain);encoding=C.ENCODING_INVALID;bytesPerSample=0}
 private fun copyMono(n:Int){var i=0;while(i<n){right[i]=left[i];i++}}
 companion object{private const val BLOCK_FRAMES=1024}
}
