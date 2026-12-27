package com.ollie.pocket;

import java.io.*;

/** Conservative signal check: not a speech detector. Retain all audio even when too quiet. */
final class AudioSignal {
 private static final int WINDOW=3200; // 100 ms of 16 kHz PCM16
 static int readBlock(InputStream in,byte[] buffer)throws IOException{int offset=0;while(offset<buffer.length){int n=in.read(buffer,offset,buffer.length-offset);if(n<0)break;if(n==0){int one=in.read();if(one<0)break;buffer[offset++]=(byte)one;}else offset+=n;}return offset;}
 /** 0–100 meter position for one block of PCM16; DC offset removed. About 0 for silence, 60+ for speech. */
 static int level(byte[] pcm,int count){
  int samples=count/2;if(samples==0)return 0;long sum=0,squares=0;
  for(int i=0;i+1<count;i+=2){int s=(short)((pcm[i]&255)|(pcm[i+1]<<8));sum+=s;squares+=(long)s*s;}
  double mean=sum/(double)samples,rms=Math.sqrt(Math.max(0,squares/(double)samples-mean*mean));
  if(rms<1)return 0;
  return (int)Math.max(0,Math.min(100,Math.round(20*Math.log10(rms)*100/80)));
 }
 static final int QUIET_LEVEL=48;// 80 RMS, the same threshold as audible()
 static boolean audible(AudioStore.Clip clip)throws IOException{
  if(clip.bytes()<AudioStore.BYTES_PER_SECOND/4)return false;
  int active=0;long read=0;
  try(InputStream in=new FileInputStream(clip.file())){
   byte[] buffer=new byte[WINDOW];int n;
   while((n=readBlock(in,buffer))>0){
    read+=n;if(read>clip.bytes()||(n&1)!=0)throw new IOException("PCM changed");
    // Remove DC offset so a stuck microphone value does not look like speech.
    long sum=0,squares=0;int samples=n/2;
    for(int i=0;i<n;i+=2){int sample=(short)((buffer[i]&255)|(buffer[i+1]<<8));sum+=sample;squares+=(long)sample*sample;}
    double variance=squares/(double)samples-Math.pow(sum/(double)samples,2);
    if(variance>=80.0*80.0)active++;
   }
  }
  if(read!=clip.bytes())throw new IOException("PCM size changed");
  return active>=2;
 }
}
