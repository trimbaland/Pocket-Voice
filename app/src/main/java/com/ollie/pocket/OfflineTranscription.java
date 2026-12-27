package com.ollie.pocket;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Single phone-side worker, so models are never removed during recognition/installation. */
final class OfflineTranscription {
 private static final ExecutorService EXEC=Executors.newSingleThreadExecutor();
 private static volatile String installing="",progress="";
 private static final AtomicBoolean CANCEL=new AtomicBoolean();
 static boolean supported(Context c){return !Notes.isWatch(c)&&OfflineEngine.supported();}
 static OfflineModelStore models(Context c)throws IOException{return new OfflineModelStore(new File(c.getFilesDir(),"speech-models"));}
 static OfflineModelStore.Language selected(Context c){return OfflineModelStore.Language.byId(Notes.prefs(c).getString("offline_language",""));}
 // The preference remains authoritative even if the configured model is missing: never silently switch to cloud.
 static boolean preferred(Context c){return supported(c)&&Notes.prefs(c).getBoolean("offline_auto",false);}
 static boolean offered(Context c,OfflineModelStore.Language l){return supported(c)&&OfflineEngine.supports(l);}
 static boolean ready(Context c,OfflineModelStore.Language l){try{return offered(c,l)&&models(c).ready(l);}catch(Exception e){return false;}}
 static boolean present(Context c,OfflineModelStore.Language l){try{return supported(c)&&models(c).dir(l).exists();}catch(Exception e){return false;}}
 static String status(){return progress;}
 static boolean installing(){return !installing.isEmpty();}
 static String failure(Context c,String id){return Notes.prefs(c).getString("offline_failure_"+id,"");}
 static void choose(Context c,OfflineModelStore.Language lang,boolean auto)throws IOException{
  if(!supported(c)||lang==null||!ready(c,lang))throw new IOException("Download a language first");
  if(!Notes.prefs(c).edit().putString("offline_language",lang.id).putBoolean("offline_auto",auto).commit())throw new IOException("Could not save setting");
  if(auto){android.content.SharedPreferences.Editor failures=Notes.prefs(c).edit();for(AudioStore.Clip clip:AudioSync.store(c).list())failures.remove("offline_failure_"+clip.id());failures.apply();}
  AudioSync.changed(c);AudioSync.retry(c,false);
 }
 static void disable(Context c)throws IOException{
  if(!Notes.prefs(c).edit().putBoolean("offline_auto",false).commit())throw new IOException("Could not save setting");
  AudioSync.changed(c);AudioSync.retry(c,false);
 }
 static synchronized void download(Context context,OfflineModelStore.Language lang){
  if(!offered(context,lang)||installing())return;
  Context c=context.getApplicationContext();installing=lang.id;progress="Preparing "+lang.label+"…";CANCEL.set(false);AudioSync.changed(c);
  EXEC.execute(()->{
   HttpURLConnection conn=null;
   try{
    OfflineModelStore model=models(c);
    // Previous process may have been killed during installation. Staging is never a ready model.
    File base=new File(c.getFilesDir(),"speech-models");File[] abandoned=base.listFiles((d,n)->n.startsWith("model-install-"));
    if(abandoned!=null)for(File f:abandoned)OfflineModelStore.removeTree(f);
    if(!model.ready(lang)){
     URL address=new URL(lang.url());
     // The model host hands large files to a delivery network. HTTPS only; the pinned hash decides what is accepted.
     for(int hop=0;;hop++){
      conn=(HttpURLConnection)address.openConnection();
      conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(20000);conn.setReadTimeout(30000);conn.setRequestMethod("GET");
      int code=conn.getResponseCode();if(code!=301&&code!=302&&code!=303&&code!=307&&code!=308)break;
      String next=conn.getHeaderField("Location");conn.disconnect();
      if(next==null||hop>=4)throw new IOException("Download unavailable");
      address=new URL(address,next);if(!"https".equals(address.getProtocol()))throw new IOException("Insecure download refused");
     }
     if(conn.getResponseCode()!=200)throw new IOException("Download unavailable");
     long expected=conn.getContentLengthLong();long[] last={-1};
     try(InputStream in=conn.getInputStream()){
      model.install(lang,in,expected,(bytes,total)->{
       if(CANCEL.get())throw new InterruptedIOException("Cancelled");
       long mb=bytes/(1024*1024);if(mb!=last[0]){last[0]=mb;progress="Downloading "+lang.label+" · "+mb+" MB"+(total>0?" / "+((total+1048575)/1048576)+" MB":"");AudioSync.changed(c);}
      });
     }
    }
    if(CANCEL.get())throw new InterruptedIOException("Cancelled");
    choose(c,lang,true);progress=lang.label+" installed and selected. Pending recordings will transcribe offline.";
   }catch(Exception e){progress=CANCEL.get()?"Download cancelled. Recordings unaffected.":"Could not install "+lang.label+". Check connection/storage and retry. Recordings unaffected.";}
   finally{if(conn!=null)conn.disconnect();installing="";AudioSync.changed(c);}
  });
 }
 static void cancelDownload(){CANCEL.set(true);}
 static synchronized void remove(Context context,OfflineModelStore.Language lang){
  if(!supported(context)||lang==null||installing())return;
  Context c=context.getApplicationContext();installing=lang.id;progress="Removing language…";AudioSync.changed(c);
  EXEC.execute(()->{try{
   // Keep offline preference when deleting selected model: missing model must not trigger cloud fallback.
   models(c).remove(lang);progress=lang.label+" model removed. Audio unaffected.";
  }catch(Exception e){progress="Could not remove model.";}finally{installing="";AudioSync.changed(c);}});
 }
 /** Route automatic work to one engine, no hidden fallback. */
 static void route(Context c,AudioStore.Clip clip){
  if(Notes.isWatch(c))return;
  if(preferred(c)){maybe(c,clip,selected(c),false);}
  else AudioTranscription.maybe(c,clip,false);
 }
 static Future<?> maybe(Context context,AudioStore.Clip clip,OfflineModelStore.Language lang,boolean explicit){return maybe(context,clip,lang,explicit,()->false);}
 static Future<?> maybe(Context context,AudioStore.Clip clip,OfflineModelStore.Language lang,boolean explicit,BooleanSupplier stopped){
  if(stopped.getAsBoolean()||!supported(context)||lang==null||Notes.get(context,clip.id())!=null)return null;
  String id=clip.id(),prior=failure(context,id);
  if(!explicit&&!AudioTranscription.busy(id)&&Notes.prefs(context).getBoolean("offline_attempt_"+id,false)){error(context,id,lang,"Previous transcription was interrupted. Retry manually; audio is saved.");AudioSync.changed(context);return null;}
  if(!explicit&&(!preferred(context)||(!prior.isEmpty()&&prior.startsWith(lang.id+":"))))return null;
  if(!ready(context,lang)){
   Notes.prefs(context).edit().putString("offline_failure_"+id,lang.id+":Download the "+lang.label+" model to transcribe.").apply();AudioSync.changed(context);return null;
  }
  if(!AudioTranscription.claim(id))return null;
  Context c=context.getApplicationContext();AudioSync.changed(c);
  return EXEC.submit(()->{
   try{
    if(stopped.getAsBoolean()||Notes.get(c,id)!=null||AudioSync.store(c).get(id)==null||(!explicit&&(!preferred(c)||selected(c)!=lang)))return;
    if(!ready(c,lang))throw new IOException("Model unavailable");
    boolean audible=AudioSignal.audible(clip);
    if(!explicit&&!audible){error(c,id,lang,"Too quiet or short. Listen to the recording or retry explicitly.");return;}
    if(!Notes.prefs(c).edit().putBoolean("offline_attempt_"+id,true).commit())throw new IOException("Cannot persist inference attempt");
    OfflineEngine.Result got=OfflineEngine.transcribe(models(c).dir(lang),clip,stopped);
    if(stopped.getAsBoolean())return;
    String transcript=got.text().trim();
    if(transcript.isEmpty()||transcript.length()>Notes.MAX_TRANSCRIPT){error(c,id,lang,"No usable words recognised. Listen or enter a transcript.");return;}
    if(!explicit&&(!preferred(c)||selected(c)!=lang))return;
    if(AudioSync.store(c).get(id)!=null)AudioTranscription.saveText(c,clip,transcript,"On-device",!audible||!Double.isFinite(got.confidence())||got.confidence()<0.80);
    Notes.prefs(c).edit().remove("offline_failure_"+id).remove("audio_failure_"+id).remove("cloud_attempt_"+id).commit();
   }catch(LinkageError|Exception e){if(!stopped.getAsBoolean())error(c,id,lang,"Offline transcription failed. Original audio saved; retry or choose another method.");}
   finally{Notes.prefs(c).edit().remove("offline_attempt_"+id).commit();AudioTranscription.release(id);AudioSync.changed(c);}
  });
 }
 private static void error(Context c,String id,OfflineModelStore.Language l,String msg){Notes.prefs(c).edit().putString("offline_failure_"+id,l.id+":"+msg).commit();}
 static String readableFailure(Context c,String id){String s=failure(c,id);int colon=s.indexOf(':');return colon<0?s:s.substring(colon+1);}
}
