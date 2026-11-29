package io.github.mrlongnight.gainboy.dsp
import java.nio.ByteBuffer
internal object PcmCodec {
 fun decodePcm16(b:ByteBuffer,o:FloatArray,n:Int){var i=0;while(i<n){o[i]=b.short/32768f;i++}}
 fun decodePcm16Stereo(b:ByteBuffer,l:FloatArray,r:FloatArray,n:Int){var i=0;while(i<n){l[i]=b.short/32768f;r[i]=b.short/32768f;i++}}
 fun encodePcm16(a:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){val v=finite(a[i]).coerceIn(-1f,1f);b.putShort((v*32768f).toInt().coerceIn(-32768,32767).toShort());i++}}
 fun encodePcm16Stereo(l:FloatArray,r:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){val x=finite(l[i]).coerceIn(-1f,1f);val y=finite(r[i]).coerceIn(-1f,1f);b.putShort((x*32768f).toInt().coerceIn(-32768,32767).toShort());b.putShort((y*32768f).toInt().coerceIn(-32768,32767).toShort());i++}}
 fun decodeFloat(b:ByteBuffer,o:FloatArray,n:Int){var i=0;while(i<n){o[i]=finite(b.float);i++}}
 fun decodeFloatStereo(b:ByteBuffer,l:FloatArray,r:FloatArray,n:Int){var i=0;while(i<n){l[i]=finite(b.float);r[i]=finite(b.float);i++}}
 fun encodeFloat(a:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){b.putFloat(finite(a[i]));i++}}
 fun encodeFloatStereo(l:FloatArray,r:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){b.putFloat(finite(l[i]));b.putFloat(finite(r[i]));i++}}
 private fun finite(v:Float)=if(v.isFinite())v else 0f
}