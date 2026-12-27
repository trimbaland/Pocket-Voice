package com.ollie.pocket;
import java.io.File;
/** No native recognizer or models in the watch APK. */
final class OfflineEngine {
 record Result(String text,double confidence){}
 static boolean supported(){return false;}
 static Result transcribe(File model,AudioStore.Clip clip){throw new UnsupportedOperationException("Transcribe on paired phone");}
}
