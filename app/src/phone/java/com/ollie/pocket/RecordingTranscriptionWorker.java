package com.ollie.pocket;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** One idempotent recording task. Ordinary (not expedited) system-scheduled work. */
public final class RecordingTranscriptionWorker extends Worker {
 public RecordingTranscriptionWorker(@NonNull Context context,@NonNull WorkerParameters parameters){super(context,parameters);}
 @NonNull @Override public Result doWork(){
  String id=getInputData().getString("recording");
  TranscriptionQueue.Mode mode;try{mode=TranscriptionQueue.Mode.valueOf(getInputData().getString("engine"));}catch(Exception e){return Result.failure();}
  var result=TranscriptionQueue.run(getApplicationContext(),id,mode,this::isStopped);
  return result==TranscriptionQueue.Outcome.RETRY?Result.retry():Result.success();
 }
}
