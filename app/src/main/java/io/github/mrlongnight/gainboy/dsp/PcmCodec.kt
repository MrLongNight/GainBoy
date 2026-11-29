package io.github.mrlongnight.gainboy.dsp
import java.nio.ByteBuffer
internal object PcmCodec {
 fun decodePcm16(b:ByteBuffer,o:FloatArray,n:Int){var i=0;while(i<n){o[i]=b.short/32768f;i++}}
 fun decodePcm16Stereo(b:ByteBuffer,l:FloatArray,r:FloatArray,n:Int){var i=0;while(i<n){l[i]=b.short/32768f;r[i]=b.short/32768f;i++}}
 fun encodePcm16(a:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){b.putShort(toPcm16(a[i]));i++}}
 fun encodePcm16Stereo(l:FloatArray,r:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){b.putShort(toPcm16(l[i]));b.putShort(toPcm16(r[i]));i++}}
 fun decodeFloat(b:ByteBuffer,o:FloatArray,n:Int){var i=0;while(i<n){o[i]=finite(b.float);i++}}
 fun decodeFloatStereo(b:ByteBuffer,l:FloatArray,r:FloatArray,n:Int){var i=0;while(i<n){l[i]=finite(b.float);r[i]=finite(b.float);i++}}
 fun encodeFloat(a:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){b.putFloat(finite(a[i]));i++}}
 fun encodeFloatStereo(l:FloatArray,r:FloatArray,b:ByteBuffer,n:Int){var i=0;while(i<n){b.putFloat(finite(l[i]));b.putFloat(finite(r[i]));i++}}
 /** Rounds to nearest instead of truncating, which removes a constant DC/rounding bias; exact for decoded PCM16 input. */
 private fun toPcm16(v:Float):Short=Math.round(finite(v).coerceIn(-1f,1f)*32768f).coerceIn(-32768,32767).toShort()
 private fun finite(v:Float)=if(v.isFinite())v else 0f
}
