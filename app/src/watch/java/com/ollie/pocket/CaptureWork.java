package com.ollie.pocket;
import android.content.Context;
/** Watch records and transfers only; no WorkManager or recognition runtime. */
final class CaptureWork {
 static void schedule(Context c,AudioStore.Clip clip){}
 static void reconcile(Context c){}
 static void cancel(Context c,String id){}
}
