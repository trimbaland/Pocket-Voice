package com.ollie.pocket;

import android.content.Context;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;

/** Persistent scheduling policy, independent of the Android scheduler implementation.
 * The file is the durable source of truth; jobs contain UUID + engine only. */
final class TranscriptionQueue {
 enum Mode { NONE, OFFLINE, CLOUD }
 enum Outcome { DONE, RETRY }
 interface Scheduler {
  void configure(Mode mode);
  void enqueue(String id,Mode mode);
  void cancel(String id);
 }
 static Mode mode(Context c){
  if(Notes.isWatch(c))return Mode.NONE;
  if(OfflineTranscription.preferred(c))return Mode.OFFLINE;
  return AudioTranscription.auto(c)?Mode.CLOUD:Mode.NONE;
 }
 static boolean candidate(Context c,AudioStore.Clip clip,Mode mode){
  return clip!=null&&mode!=Mode.NONE&&mode(c)==mode&&Notes.get(c,clip.id())==null&&unblocked(c,clip,mode);
 }
 private static boolean unblocked(Context c,AudioStore.Clip clip,Mode mode){
  String id=clip.id();if(Items.hidden(c,id))return false;
  if(mode==Mode.OFFLINE){
   var lang=OfflineTranscription.selected(c);
   String failure=OfflineTranscription.failure(c,id);
   return lang!=null&&(failure.isEmpty()||!failure.startsWith(lang.id+":"));
  }
  return AudioTranscription.failure(c,id).isEmpty();
 }
 static void capture(Context c,AudioStore.Clip clip,Scheduler scheduler){
  Mode mode=mode(c);scheduler.configure(mode);
  if(candidate(c,clip,mode))scheduler.enqueue(clip.id(),mode);
 }
 static void reconcile(Context c,Scheduler scheduler)throws IOException{
  scheduler.configure(mode(c));scan(c,scheduler);
 }
 /** Sweep catches a process kill between durable audio publication and enqueue. */
 static void scan(Context c,Scheduler scheduler)throws IOException{
  Mode mode=mode(c);if(mode==Mode.NONE)return;
  List<AudioStore.Clip> clips=AudioSync.store(c).list();
  // One parse of the note store for the whole pass, not one per recording.
  Set<String> written=new HashSet<>();JSONArray notes=Notes.all(c);
  for(int i=0;i<notes.length();i++){JSONObject n=notes.optJSONObject(i);if(n!=null)written.add(n.optString("id"));}
  // Oldest first to avoid starvation after a backlog. WorkManager itself does not guarantee FIFO.
  for(int i=clips.size()-1;i>=0;i--){
   AudioStore.Clip clip=clips.get(i);
   if(!written.contains(clip.id())&&unblocked(c,clip,mode))scheduler.enqueue(clip.id(),mode);
  }
 }
 /** One wording for a recording that has no transcript yet, wherever it is shown. */
 static String status(Context c,String id){
  if(AudioTranscription.busy(id))return "Transcribing…";
  String error=OfflineTranscription.readableFailure(c,id);if(error.isEmpty())error=AudioTranscription.failure(c,id);
  if(!error.isEmpty())return error;
  return mode(c)==Mode.NONE?"No text yet":"Turning into text…";
 }
 static Outcome run(Context c,String id,Mode expected,BooleanSupplier stopped){
  if(stopped.getAsBoolean())return Outcome.RETRY;
  if(!AudioStore.validId(id)||expected==Mode.NONE||mode(c)!=expected)return Outcome.DONE;
  try{
   AudioStore.Clip clip=AudioSync.store(c).get(id);
   if(!candidate(c,clip,expected))return Outcome.DONE;
   if(AudioTranscription.busy(id))return Outcome.RETRY;
   Future<?> work=expected==Mode.OFFLINE
    ?OfflineTranscription.maybe(c,clip,OfflineTranscription.selected(c),false,stopped)
    :AudioTranscription.maybe(c,clip,false,stopped);
   if(work==null)return AudioTranscription.busy(id)?Outcome.RETRY:Outcome.DONE;
   // WorkManager must not report success while inference is only sitting in an in-process executor.
   work.get();
   if(stopped.getAsBoolean())return Outcome.RETRY;
   // If the job was pre-empted by a mode change, reconcile will schedule the new engine.
   // A definitive terminal error is visible and explicitly retryable. A storage failure can be retried.
   return candidate(c,AudioSync.store(c).get(id),expected)?Outcome.RETRY:Outcome.DONE;
  }catch(InterruptedException e){Thread.currentThread().interrupt();return Outcome.RETRY;}
   catch(Exception e){return Outcome.RETRY;}
 }
}
