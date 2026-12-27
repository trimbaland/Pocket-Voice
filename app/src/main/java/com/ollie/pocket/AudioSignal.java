package com.ollie.pocket;

import java.io.*;

/** Conservative signal check: not a speech detector. Retain all audio even when too quiet. */
final class AudioSignal {
 private static final int WINDOW=3200; // 100 ms of 16 kHz PCM16
 static int readBlock(InputStream in,byte[] buffer)throws IOException{int offset=0;while(offset<buffer.length){int n=in.read(buffer,offset,buffer.length-offset);if(n<0)break;if(n==0){int one=in.read();if(one<0)break;buffer[offset++]=(byte)one;}else offset+=n;}return offset;}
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
