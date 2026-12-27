package com.ollie.pocket;
import android.content.Context;
import java.util.concurrent.ConcurrentHashMap;
/** Test scheduler observation only, never runs real WorkManager. */
final class CaptureWork {
 static final java.util.Map<String,TranscriptionQueue.Mode> requests=new ConcurrentHashMap<>();
 static final TranscriptionQueue.Scheduler fake=new TranscriptionQueue.Scheduler(){
  public void configure(TranscriptionQueue.Mode m){}
  public void enqueue(String id,TranscriptionQueue.Mode mode){requests.put(id,mode);}
  public void cancel(String id){requests.remove(id);}
 };
 static void schedule(Context c,AudioStore.Clip clip){TranscriptionQueue.capture(c,clip,fake);}
 static void reconcile(Context c){try{TranscriptionQueue.reconcile(c,fake);}catch(Exception ignored){}}
 static void cancel(Context c,String id){fake.cancel(id);}
}
