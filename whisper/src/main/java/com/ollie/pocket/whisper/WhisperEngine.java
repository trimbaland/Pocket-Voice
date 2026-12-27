package com.ollie.pocket.whisper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Whisper on the phone's own processor. No network, microphone or files other than the model. */
public final class WhisperEngine {
 public record Result(String text,double confidence){}
 // Whisper can invent a word such as "you" for pure silence (0.21 in our tests). The least certain of 146 human
 // clips scored 0.56. Below this the note reports "no usable words"; the recording is always kept.
 private static final double INVENTED=0.35;
 private static final boolean SUPPORTED=detect();
 private WhisperEngine(){}
 public static boolean supported(){return SUPPORTED;}

 private static boolean detect(){
  String arch=System.getProperty("os.arch","");
  if(!arch.equals("aarch64"))return true;
  try{return capable(new String(Files.readAllBytes(Paths.get("/proc/cpuinfo")),StandardCharsets.UTF_8));}catch(IOException|RuntimeException e){return false;}
 }
 /** Every core must have the instructions the ARM build uses, or the app would crash part-way through. */
 public static boolean capable(String cpuinfo){
  int cores=0;
  for(String line:cpuinfo.split("\n"))if(line.startsWith("Features")){
   List<String> f=Arrays.asList(line.substring(line.indexOf(':')+1).trim().split("\\s+"));cores++;
   if(!f.contains("asimddp")||!f.contains("asimdhp")||!f.contains("fphp"))return false;
  }
  return cores>0;
 }
 private static final class Library{static{System.loadLibrary("pocket_whisper");}static void load(){}}

 public static Result transcribe(File model,short[] pcm,String language,BooleanSupplier stopped)throws IOException{
  if(!SUPPORTED)throw new IOException("This processor is not supported");
  Library.load();double[] confidence=new double[1];
  int threads=Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()));
  byte[] text=run(model.getAbsolutePath(),pcm,language,threads,stopped,confidence);
  if(text==null)throw new IOException("Transcription failed");
  return new Result(confidence[0]<INVENTED?"":clean(new String(text,StandardCharsets.UTF_8)),confidence[0]);
 }
 /** Whisper marks silence and noise like [BLANK_AUDIO] or (wind blowing). Those are not words anyone said. */
 public static String clean(String raw){
  return raw.replaceAll("\\[[^\\]]{0,60}\\]|\\([^)]{0,60}\\)|♪"," ").replaceAll("\\s+"," ").trim();
 }
 private static native byte[] run(String model,short[] pcm,String language,int threads,BooleanSupplier stopped,double[] confidence);
}
