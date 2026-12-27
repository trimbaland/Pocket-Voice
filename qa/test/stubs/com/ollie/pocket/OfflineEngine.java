package com.ollie.pocket;
import java.io.File;
import java.util.concurrent.CountDownLatch;
/** Deterministic fake. Not a real speech recognizer. */
final class OfflineEngine {
 record Result(String text,double confidence){}
 static volatile int calls=0;
 static volatile CountDownLatch start=null,finish=null;
 static volatile String text="make a note that i want to make a fashion app";
 static volatile double confidence=.61;
 static boolean supported(){return true;}
 static volatile boolean whisper=true;
 static boolean supports(OfflineModelStore.Language l){return l!=null&&(!l.whisper()||whisper);}
 static Result transcribe(File model,AudioStore.Clip clip,java.util.function.BooleanSupplier stopped)throws InterruptedException{
  calls++;CountDownLatch s=start,f=finish;if(s!=null)s.countDown();if(f!=null)f.await();if(stopped.getAsBoolean())throw new InterruptedException("Stopped");return new Result(text,confidence);
 }
}
