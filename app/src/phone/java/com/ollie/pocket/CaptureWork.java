package com.ollie.pocket;

import android.content.Context;
import androidx.work.*;
import java.util.concurrent.TimeUnit;

/** WorkManager exists only in the phone APK. No audio, text or API keys in work data. */
final class CaptureWork {
 private static final String PREFIX="pocket-transcription-";
 private static final String SWEEP=PREFIX+"reconcile";
 static String name(String id,TranscriptionQueue.Mode mode){return PREFIX+mode.name().toLowerCase(java.util.Locale.ROOT)+"-"+id;}
 static String tag(TranscriptionQueue.Mode mode){return PREFIX+mode.name().toLowerCase(java.util.Locale.ROOT);}
 static final class AndroidScheduler implements TranscriptionQueue.Scheduler {
  final WorkManager wm;final Context context;
  AndroidScheduler(Context c){context=c.getApplicationContext();wm=WorkManager.getInstance(context);}
  private void observe(Operation op){
   var result=op.getResult();
   result.addListener(()->{try{result.get();}catch(Exception e){error(context);}},Runnable::run);
  }
  public void configure(TranscriptionQueue.Mode mode){
   if(mode==TranscriptionQueue.Mode.NONE){
    wm.cancelUniqueWork(SWEEP);
    wm.cancelAllWorkByTag(tag(TranscriptionQueue.Mode.OFFLINE));
    wm.cancelAllWorkByTag(tag(TranscriptionQueue.Mode.CLOUD));return;
   }
   wm.cancelAllWorkByTag(tag(mode==TranscriptionQueue.Mode.OFFLINE?TranscriptionQueue.Mode.CLOUD:TranscriptionQueue.Mode.OFFLINE));
   // Infrequent recovery pass while automatic transcription is enabled, even if a capture was
   // interrupted between disk publication and database enqueue. No network constraint on scan.
   PeriodicWorkRequest sweep=new PeriodicWorkRequest.Builder(RecordingSweepWorker.class,30,TimeUnit.MINUTES)
       .setInitialDelay(30,TimeUnit.MINUTES).build();
   observe(wm.enqueueUniquePeriodicWork(SWEEP,ExistingPeriodicWorkPolicy.KEEP,sweep));
  }
  public void enqueue(String id,TranscriptionQueue.Mode mode){
   if(!AudioStore.validId(id)||mode==TranscriptionQueue.Mode.NONE)return;
   Constraints constraints=new Constraints.Builder()
      .setRequiredNetworkType(mode==TranscriptionQueue.Mode.CLOUD?NetworkType.CONNECTED:NetworkType.NOT_REQUIRED)
      .setRequiresBatteryNotLow(true).build();
   OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(RecordingTranscriptionWorker.class)
      .setInputData(new Data.Builder().putString("recording",id).putString("engine",mode.name()).build())
      .setConstraints(constraints).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
      .addTag(tag(mode)).build();
   observe(wm.enqueueUniqueWork(name(id,mode),ExistingWorkPolicy.KEEP,request));
  }
  public void cancel(String id){
   wm.cancelUniqueWork(name(id,TranscriptionQueue.Mode.OFFLINE));
   wm.cancelUniqueWork(name(id,TranscriptionQueue.Mode.CLOUD));
  }
 }
 static void error(Context c){Notes.prefs(c).edit().putString("audio_schedule_error","Automatic processing could not be queued. Original audio is saved; reopen Pocket or retry from Recordings.").apply();AudioSync.changed(c);}
 static synchronized void schedule(Context c,AudioStore.Clip clip){
  try{Notes.prefs(c).edit().remove("audio_schedule_error").apply();TranscriptionQueue.capture(c,clip,new AndroidScheduler(c));}catch(Exception e){error(c);}
 }
 static synchronized void reconcile(Context c){
  try{Notes.prefs(c).edit().remove("audio_schedule_error").apply();TranscriptionQueue.reconcile(c,new AndroidScheduler(c));}catch(Exception e){error(c);}
 }
 static void cancel(Context c,String id){try{new AndroidScheduler(c).cancel(id);}catch(Exception e){error(c);}}
}
