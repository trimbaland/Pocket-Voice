package com.ollie.pocket;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Explicitly opted-in, file-based transcription. No automatic uploads by default. */
final class AudioTranscription {
 private static final ExecutorService EXEC=Executors.newSingleThreadExecutor();
 private static final Set<String> RUNNING=ConcurrentHashMap.newKeySet();
 static boolean auto(Context c){return AiCleanup.hasKey(c)&&Notes.prefs(c).getBoolean("audio_auto",false);}
 static boolean busy(String id){return RUNNING.contains(id);}
 static boolean claim(String id){return RUNNING.add(id);}
 static void release(String id){RUNNING.remove(id);}
 static String failure(Context c,String id){return Notes.prefs(c).getString("audio_failure_"+id,"");}
 static boolean permitted(Context c,boolean explicit){return !Notes.isWatch(c)&&AiCleanup.hasKey(c)&&(explicit||(auto(c)&&!OfflineTranscription.preferred(c)));}
 static void failure(Context c,String id,String message){Notes.prefs(c).edit().putString("audio_failure_"+id,message).commit();}
 static Future<?> maybe(Context c,AudioStore.Clip clip,boolean explicit){return maybe(c,clip,explicit,()->false);}
 static Future<?> maybe(Context c,AudioStore.Clip clip,boolean explicit,BooleanSupplier stopped){
  String id=clip.id();
  if(stopped.getAsBoolean()||!permitted(c,explicit)||(!explicit&&!failure(c,id).isEmpty())||Notes.get(c,id)!=null)return null;
  if(!explicit&&!busy(id)&&Notes.prefs(c).getBoolean("cloud_attempt_"+id,false)){
   failure(c,id,"Previous AI upload was interrupted. Retry explicitly if you want to send it again; audio is saved.");AudioSync.changed(c);return null;
  }
  if(!claim(id))return null;
  Context ctx=c.getApplicationContext();AudioSync.changed(ctx);
  return EXEC.submit(()->{
   HttpURLConnection conn=null;boolean attempted=false;
   try{
    if(stopped.getAsBoolean()||!permitted(ctx,explicit)||Notes.get(ctx,id)!=null||AudioSync.store(ctx).get(id)==null)return;
    if(!explicit&&!AudioSignal.audible(clip)){failure(ctx,id,"Too quiet or short. Listen or retry explicitly.");return;}
    String boundary="Pocket"+UUID.randomUUID().toString().replace("-","");
    byte[] prefix=("--"+boundary+"\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\ngpt-transcribe\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"response_format\"\r\n\r\njson\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"note.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8);
    byte[] suffix=("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8);
    // Mark before any network I/O. If Android kills the process after the server may have
    // received the file, do not automatically upload (or bill) it again.
    String key=AiCleanup.key(ctx);
    if(stopped.getAsBoolean()||!permitted(ctx,explicit)||Notes.get(ctx,id)!=null||AudioSync.store(ctx).get(id)==null)return;
    if(!Notes.prefs(ctx).edit().putBoolean("cloud_attempt_"+id,true).commit())throw new IOException("Cannot persist upload attempt");
    attempted=true;
    conn=(HttpURLConnection)new URL("https://api.openai.com/v1/audio/transcriptions").openConnection();
    conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(60000);conn.setRequestMethod("POST");conn.setRequestProperty("Authorization","Bearer "+key);conn.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);conn.setDoOutput(true);conn.setFixedLengthStreamingMode(prefix.length+44L+clip.bytes()+suffix.length);
    if(stopped.getAsBoolean()||!permitted(ctx,explicit)){failure(ctx,id,"AI upload paused. Retry explicitly; audio is saved.");return;}
    try(OutputStream out=conn.getOutputStream()){out.write(prefix);AudioStore.wav(clip,out);out.write(suffix);}
    int status=conn.getResponseCode();if(status!=200)throw new IOException("Transcription returned HTTP "+status);
    String response;try(InputStream in=conn.getInputStream()){response=new String(AiCleanup.read(in,1_000_001),StandardCharsets.UTF_8);}
    String transcript=new JSONObject(response).optString("text","").trim();
    if(transcript.isEmpty()||transcript.length()>Notes.MAX_TRANSCRIPT)throw new IOException("Empty or oversized transcript");
    // Disabling permission during a request cannot undo its upload, but prevents accepting the result.
    if(stopped.getAsBoolean()||!permitted(ctx,explicit)){failure(ctx,id,"AI upload interrupted or permission changed. Retry explicitly; audio is saved.");return;}
    if(AudioSync.store(ctx).get(id)!=null){
     boolean saved=saveText(ctx,clip,transcript,"Cloud",false);
     if(!saved&&Notes.get(ctx,id)==null&&AudioSync.store(ctx).get(id)!=null)throw new IOException("Could not save result");
    }
    Notes.prefs(ctx).edit().remove("audio_failure_"+id).remove("cloud_attempt_"+id).commit();
   }catch(Exception e){if(attempted||!stopped.getAsBoolean())failure(ctx,id,"Transcription unavailable. Original recording saved; retry explicitly when ready.");}
   finally{if(conn!=null)conn.disconnect();release(id);AudioSync.changed(ctx);}
  });
 }
 static boolean saveText(Context ctx,AudioStore.Clip clip,String raw){return saveText(ctx,clip,raw,"Manual",false);}
 static boolean saveText(Context ctx,AudioStore.Clip clip,String raw,String engine,boolean review){
  // The audio UUID is also the note UUID. A retry or late AI result must not replace a human transcript.
  JSONObject note;
  synchronized(Notes.class){
   if(Notes.get(ctx,clip.id())!=null)return false;
   try{if(AudioSync.store(ctx).get(clip.id())==null)return false;}catch(IOException e){throw new IllegalStateException("Recording storage unavailable",e);}
   note=Notes.make(clip.id(),raw,Notes.prefs(ctx).getString("audio_source_"+clip.id(),"Phone"),clip.created());Notes.set(note,"sync","Saved on phone");Notes.set(note,"transcription",engine);if(review)Notes.set(note,"review",true);boolean suspicious=!"Manual".equals(engine)&&TranscriptReview.suspicious(raw,clip.bytes());if(suspicious)Notes.set(note,"suspect_transcript",true);if("On-device".equals(engine)||suspicious)TranscriptReview.pending(note);
   // Deleted while it was being transcribed: keep the words with it, in Deleted.
   if(Items.hidden(ctx,clip.id()))Notes.set(note,"deleted",true);
   Notes.put(ctx,note);if(Items.hidden(ctx,clip.id()))Notes.prefs(ctx).edit().remove("audio_trash_"+clip.id()).commit();
  }
  if(!note.optBoolean("transcript_review"))AiCleanup.maybe(ctx,note);AudioSync.changed(ctx);return true;
 }
}
