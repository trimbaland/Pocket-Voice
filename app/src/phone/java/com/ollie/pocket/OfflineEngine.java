package com.ollie.pocket;

import java.io.*;
import com.ollie.pocket.whisper.WhisperEngine;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.json.*;

/** Phone-only native dependency. No microphone or networking is used by this engine. */
final class OfflineEngine {
 record Result(String text,double confidence){}
 static boolean supported(){return true;}
 static boolean supports(OfflineModelStore.Language l){return l!=null&&(!l.whisper()||WhisperEngine.supported());}
 static Result transcribe(File model,AudioStore.Clip clip,java.util.function.BooleanSupplier stopped)throws Exception{
  if(stopped.getAsBoolean())throw new InterruptedIOException("Stopped");
  File single=new File(model,OfflineModelStore.WHISPER_FILE);if(single.isFile())return whisper(single,clip,stopped);
  StringBuilder text=new StringBuilder();double[] stats={0,0};
  try(Model loaded=new Model(model.getAbsolutePath());Recognizer recognizer=new Recognizer(loaded,AudioStore.RATE);InputStream in=new FileInputStream(clip.file())){
   recognizer.setWords(true);
   byte[] buffer=new byte[8000];long bytes=0;int n;
   while((n=AudioSignal.readBlock(in,buffer))>0){
    if(stopped.getAsBoolean())throw new InterruptedIOException("Stopped");
    bytes+=n;if(bytes>clip.bytes()||(n&1)!=0)throw new IOException("Recording changed");
    if(recognizer.acceptWaveForm(buffer,n))append(recognizer.getResult(),text,stats);
   }
   if(bytes!=clip.bytes())throw new IOException("Incomplete recording");
   if(stopped.getAsBoolean())throw new InterruptedIOException("Stopped");
   append(recognizer.getFinalResult(),text,stats);
  }
  return new Result(text.toString().trim(),stats[1]>0?stats[0]/stats[1]:0);
 }
 private static Result whisper(File model,AudioStore.Clip clip,java.util.function.BooleanSupplier stopped)throws IOException{
  short[] pcm=new short[(int)(clip.bytes()/2)];
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(clip.file()),65536))){
   for(int i=0;i<pcm.length;i++)pcm[i]=Short.reverseBytes(in.readShort());
   if(in.read()!=-1)throw new IOException("Recording changed");
  }
  WhisperEngine.Result r=WhisperEngine.transcribe(model,pcm,"en",stopped);
  return new Result(r.text(),r.confidence());
 }
 private static void append(String json,StringBuilder text,double[] stats)throws JSONException,IOException{
  JSONObject o=new JSONObject(json);String segment=o.optString("text","").trim();
  if(!segment.isEmpty()){if(text.length()>0)text.append(' ');text.append(segment);if(text.length()>Notes.MAX_TRANSCRIPT)throw new IOException("Transcript too long");}
  JSONArray words=o.optJSONArray("result");if(words!=null)for(int i=0;i<words.length();i++){JSONObject w=words.optJSONObject(i);if(w!=null){double conf=w.optDouble("conf",0);stats[0]+=Math.max(0,Math.min(1,conf));stats[1]++;}}
 }
}
