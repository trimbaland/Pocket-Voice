package com.ollie.pocket;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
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
 static void maybe(Context c,AudioStore.Clip clip,boolean explicit){
  if(Notes.isWatch(c)||!AiCleanup.hasKey(c)||(!explicit&&(!auto(c)||!failure(c,clip.id()).isEmpty()))||Notes.get(c,clip.id())!=null||!claim(clip.id()))return;
  Context ctx=c.getApplicationContext();AudioSync.changed(ctx);
  EXEC.execute(()->{
   HttpURLConnection conn=null;String id=clip.id();
   try{
    if(!AiCleanup.hasKey(ctx)||(!explicit&&(!auto(ctx)||OfflineTranscription.preferred(ctx)))||Notes.get(ctx,id)!=null||AudioSync.store(ctx).get(id)==null)return;
    if(!explicit&&!AudioSignal.audible(clip)){Notes.prefs(ctx).edit().putString("audio_failure_"+id,"Too quiet or short. Listen or retry explicitly.").apply();return;}
    String boundary="Pocket"+UUID.randomUUID().toString().replace("-","");
    byte[] prefix=("--"+boundary+"\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\ngpt-transcribe\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"response_format\"\r\n\r\njson\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"note.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8);
    byte[] suffix=("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8);
    conn=(HttpURLConnection)new URL("https://api.openai.com/v1/audio/transcriptions").openConnection();
    conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(60000);conn.setRequestMethod("POST");conn.setRequestProperty("Authorization","Bearer "+AiCleanup.key(ctx));conn.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);conn.setDoOutput(true);conn.setFixedLengthStreamingMode(prefix.length+44L+clip.bytes()+suffix.length);
    try(OutputStream out=conn.getOutputStream()){out.write(prefix);AudioStore.wav(clip,out);out.write(suffix);}
    int status=conn.getResponseCode();if(status!=200)throw new IOException("Transcription returned HTTP "+status);
    String response;try(InputStream in=conn.getInputStream()){response=new String(AiCleanup.read(in,1_000_001),StandardCharsets.UTF_8);}
    String transcript=new JSONObject(response).optString("text","").trim();
    if(transcript.isEmpty()||transcript.length()>Notes.MAX_TRANSCRIPT)throw new IOException("Empty or oversized transcript");
    // Disabling permission during a request cannot undo its upload, but prevents accepting the result.
    if(!AiCleanup.hasKey(ctx)||(!explicit&&!auto(ctx)))return;
    if(AudioSync.store(ctx).get(id)!=null)saveText(ctx,clip,transcript,"Cloud",false);
    Notes.prefs(ctx).edit().remove("audio_failure_"+id).apply();
   }catch(Exception e){Notes.prefs(ctx).edit().putString("audio_failure_"+id,"Transcription unavailable. Original recording saved; retry when ready.").apply();}
   finally{if(conn!=null)conn.disconnect();release(id);AudioSync.changed(ctx);}
  });
 }
 static boolean saveText(Context ctx,AudioStore.Clip clip,String raw){return saveText(ctx,clip,raw,"Manual",false);}
 static boolean saveText(Context ctx,AudioStore.Clip clip,String raw,String engine,boolean review){
  // The audio UUID is also the note UUID. A retry or late AI result must not replace a human transcript.
  JSONObject note;
  synchronized(Notes.class){
   if(Notes.get(ctx,clip.id())!=null)return false;
   note=Notes.make(clip.id(),raw,Notes.prefs(ctx).getString("audio_source_"+clip.id(),"Phone"),clip.created());Notes.set(note,"sync","Saved on phone");Notes.set(note,"transcription",engine);if(review)Notes.set(note,"review",true);boolean suspicious=!"Manual".equals(engine)&&TranscriptReview.suspicious(raw,clip.bytes());if(suspicious)Notes.set(note,"suspect_transcript",true);if("On-device".equals(engine)||suspicious)TranscriptReview.pending(note);Notes.put(ctx,note);
  }
  if(!note.optBoolean("transcript_review"))AiCleanup.maybe(ctx,note);AudioSync.changed(ctx);return true;
 }
}
