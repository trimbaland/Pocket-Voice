package com.ollie.pocket;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Catch orphaned durable recordings; no recognition is run inside this periodic sweep. */
public final class RecordingSweepWorker extends Worker {
 public RecordingSweepWorker(@NonNull Context context,@NonNull WorkerParameters parameters){super(context,parameters);}
 @NonNull @Override public Result doWork(){
  Context c=getApplicationContext();
  try{if(isStopped())return Result.retry();TranscriptionQueue.scan(c,new CaptureWork.AndroidScheduler(c));return Result.success();}
  catch(Exception e){CaptureWork.error(c);return Result.retry();}
 }
}
