package io.github.mrlongnight.gainboy.dsp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
class CustomDspAudioProcessorTest{
 @Test fun pcm16RoundTripsExtremesAndZero(){
  val b=ByteBuffer.allocate(6).order(ByteOrder.nativeOrder()).putShort(Short.MIN_VALUE).putShort(0).putShort(Short.MAX_VALUE).flip()
  val a=FloatArray(3);PcmCodec.decodePcm16(b,a,3)
  assertEquals(-1f,a[0],0f);assertEquals(0f,a[1],0f);assertTrue(a[2]>.999f)
  val out=ByteBuffer.allocate(6).order(ByteOrder.nativeOrder());PcmCodec.encodePcm16(a,out,3);out.flip()
  assertEquals(Short.MIN_VALUE,out.short);assertEquals(0,out.short.toInt());assertEquals(Short.MAX_VALUE,out.short)
 }
 @Test fun oddPcm16BufferProcessesOnlyCompleteSamples(){
  val b=ByteBuffer.allocate(5).order(ByteOrder.nativeOrder()).putShort(1000).putShort(-1000).put(0x55).flip()
  val n=b.remaining()/2;val a=FloatArray(n);PcmCodec.decodePcm16(b,a,n)
  assertEquals(2,n);assertEquals(1000f/32768f,a[0],0f);assertEquals(-1000f/32768f,a[1],0f);assertEquals(1,b.remaining())
 }
 @Test fun stereoSamplesStayInterleaved(){
  val b=ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putShort(1000).putShort(-2000).putShort(3000).putShort(-4000).flip()
  val l=FloatArray(2);val r=FloatArray(2);PcmCodec.decodePcm16Stereo(b,l,r,2)
  assertEquals(1000f/32768f,l[0],0f);assertEquals(-2000f/32768f,r[0],0f);assertEquals(3000f/32768f,l[1],0f);assertEquals(-4000f/32768f,r[1],0f)
 }
 @Test fun floatCodecSanitizesNonFiniteSamples(){
  val b=ByteBuffer.allocate(12).order(ByteOrder.nativeOrder()).putFloat(-.5f).putFloat(Float.NaN).putFloat(1.25f).flip()
  val a=FloatArray(3);PcmCodec.decodeFloat(b,a,3);assertEquals(-.5f,a[0],0f);assertEquals(0f,a[1],0f);assertEquals(1.25f,a[2],0f)
 }
}