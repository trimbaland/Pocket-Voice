package com.ollie.pocket;

import android.content.*;
import android.net.Uri;
import com.google.android.gms.wearable.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Audio files use a separate, bounded Data Layer asset, not a JSON transcript. */
final class AudioSync {
 private static final ExecutorService EXEC=Executors.newSingleThreadExecutor();
 private static final Set<String> RECEIVING=ConcurrentHashMap.newKeySet();
 static AudioStore store(Context c)throws IOException{return new AudioStore(new File(c.getFilesDir(),"recordings"));}
 static void changed(Context c){c.sendBroadcast(new Intent(Notes.ACTION).setPackage(c.getPackageName()));}
 static boolean delivered(Context c,String id){return "yes".equals(Notes.prefs(c).getString("audio_ack_"+id,""));}
 static void process(Context c,AudioStore.Clip clip){
  if(Notes.isWatch(c))send(c,clip);else CaptureWork.schedule(c,clip);
  changed(c);
 }
 static void retry(Context c,boolean restore){
  Context ctx=c.getApplicationContext();EXEC.execute(()->{
   try{
    if(!Notes.isWatch(ctx)){CaptureWork.reconcile(ctx);return;}
    List<AudioStore.Clip> clips=store(ctx).list();
    if(Notes.isWatch(ctx)&&restore){for(AudioStore.Clip clip:clips)if(!Notes.prefs(ctx).edit().putString("audio_ack_"+clip.id(),"").remove("audio_attempt_"+clip.id()).commit())throw new IOException("Cannot reset restore attempt");}
    int queued=0;
    for(AudioStore.Clip clip:clips){
     if(Notes.isWatch(ctx)){if(!delivered(ctx,clip.id())&&queued++<4)sendNow(ctx,clip);}

    }
   }catch(Exception e){Notes.prefs(ctx).edit().putString("audio_store_error","Could not access a recording. Check storage and retry.").apply();changed(ctx);}
  });
 }
 static void send(Context c,AudioStore.Clip clip){Context ctx=c.getApplicationContext();EXEC.execute(()->sendNow(ctx,clip));}
 private static void sendNow(Context c,AudioStore.Clip clip){
  if(!Notes.isWatch(c)||delivered(c,clip.id()))return;
  try{
   String sha=AudioStore.hash(clip),attempt=Notes.prefs(c).getString("audio_attempt_"+clip.id(),"");
   if(attempt.isEmpty()){attempt=UUID.randomUUID().toString();if(!Notes.prefs(c).edit().putString("audio_attempt_"+clip.id(),attempt).commit())throw new IOException("Cannot persist send attempt");}
   byte[] audio=Files.readAllBytes(clip.file().toPath());if(audio.length!=clip.bytes())throw new IOException("Audio changed");
   PutDataMapRequest req=PutDataMapRequest.create("/pocket/audio/"+clip.id());DataMap map=req.getDataMap();
   map.putString("id",clip.id());map.putString("attempt",attempt);map.putLong("bytes",clip.bytes());map.putLong("created",clip.created());map.putString("sha",sha);map.putAsset("pcm",Asset.createFromBytes(audio));
   Wearable.getDataClient(c).putDataItem(req.asPutDataRequest().setUrgent()).addOnFailureListener(e->{Notes.prefs(c).edit().putString("audio_store_error","Audio waiting for phone; retry from recordings.").apply();changed(c);});
  }catch(Exception e){Notes.prefs(c).edit().putString("audio_store_error","Audio remains on watch; retry from recordings.").apply();changed(c);}
 }
 static void accept(Context c,DataItem item){
  Context ctx=c.getApplicationContext();String path=item.getUri().getPath();
  if(path==null)return;
  try{
   DataMap map=DataMapItem.fromDataItem(item).getDataMap();
   String id=map.getString("id",""),attempt=map.getString("attempt",""),sha=map.getString("sha","");
   if(!AudioStore.validId(id)||!AudioStore.validId(attempt)||!sha.matches("[0-9a-f]{64}"))return;
   if(!Notes.isWatch(ctx)&&path.equals("/pocket/audio/"+id)){
    long bytes=map.getLong("bytes",0);Asset asset=map.getAsset("pcm");if(asset==null||bytes<=0||bytes>AudioStore.MAX_BYTES||(bytes&1)!=0)return;
    // Already received: acknowledge again without re-reading the asset. This also stops a recording the
    // user deleted here from returning while the watch has not yet seen the receipt.
    if(Notes.erased(ctx,id)){acknowledge(ctx,id,attempt,sha);return;}
    if(attempt.equals(Notes.prefs(ctx).getString("audio_received_"+id,""))&&(store(ctx).get(id)!=null||"yes".equals(Notes.prefs(ctx).getString("audio_deleted_"+id,"")))){acknowledge(ctx,id,attempt,sha);return;}
    String token=id+"/"+attempt;if(!RECEIVING.add(token))return;
    Wearable.getDataClient(ctx).getFdForAsset(asset).addOnSuccessListener(response->{
     // Read and hash the asset off the UI thread. Ack is sent only AFTER durable local publication.
     EXEC.execute(()->{
      try(InputStream in=response.getInputStream()){
       if(in==null)throw new IOException("No asset");
       AudioStore.Clip clip=store(ctx).receive(id,bytes,sha,in);
       long created=map.getLong("created",clip.created());if(created>0&&created<=System.currentTimeMillis()+86400000L)clip.file().setLastModified(created);
       if(!Notes.prefs(ctx).edit().putString("audio_source_"+id,"Watch").putString("audio_received_"+id,attempt).remove("audio_deleted_"+id).commit())throw new IOException("Cannot save audio source");
       clip=store(ctx).get(id);
       acknowledge(ctx,id,attempt,sha);
       CaptureWork.schedule(ctx,clip);changed(ctx);
      }catch(Exception e){Notes.prefs(ctx).edit().putString("audio_store_error","Audio transfer incomplete; watch keeps the original.").apply();changed(ctx);}
      finally{try{response.release();}finally{RECEIVING.remove(token);}}
     });
    }).addOnFailureListener(e->RECEIVING.remove(token));
   }else if(Notes.isWatch(ctx)&&path.equals("/pocket/audioAck/"+id)){
    EXEC.execute(()->{try{
     if(!attempt.equals(Notes.prefs(ctx).getString("audio_attempt_"+id,"")))return;
     Uri receipt=Uri.parse("wear://*"+path),payload=Uri.parse("wear://*/pocket/audio/"+id);
     // Receipts are replayed on every app open; do not hash the audio or redraw again.
     if(delivered(ctx,id)){Wearable.getDataClient(ctx).deleteDataItems(payload,DataClient.FILTER_LITERAL);Wearable.getDataClient(ctx).deleteDataItems(receipt,DataClient.FILTER_LITERAL);return;}
     AudioStore.Clip clip=store(ctx).get(id);if(clip==null||!sha.equals(AudioStore.hash(clip)))return;
     if(!Notes.prefs(ctx).edit().putString("audio_ack_"+id,"yes").commit())return;
     Wearable.getDataClient(ctx).deleteDataItems(payload,DataClient.FILTER_LITERAL);Wearable.getDataClient(ctx).deleteDataItems(receipt,DataClient.FILTER_LITERAL);Notes.prefs(ctx).edit().remove("audio_store_error").apply();changed(ctx);retry(ctx,false);
    }catch(Exception ignored){}});
   }
  }catch(Exception ignored){}
 }
 private static void acknowledge(Context c,String id,String attempt,String sha){
  PutDataMapRequest ack=PutDataMapRequest.create("/pocket/audioAck/"+id);DataMap a=ack.getDataMap();a.putString("id",id);a.putString("attempt",attempt);a.putString("sha",sha);
  Wearable.getDataClient(c).putDataItem(ack.asPutDataRequest().setUrgent());
 }
 /** Only releases the local copy. Already delivered audio stays on the paired phone. */
 static void delete(Context c,String id)throws IOException{
  // Record the deletion first, so an interrupted delete can be repeated but never silently undone.
  if(!Notes.isWatch(c)&&!Notes.prefs(c).edit().putString("audio_deleted_"+id,"yes").commit())throw new IOException("Cannot record deletion");
  synchronized(Notes.class){store(c).delete(id);}
  if(!Notes.isWatch(c))CaptureWork.cancel(c,id);
  Notes.prefs(c).edit().remove("audio_ack_"+id).remove("audio_attempt_"+id).remove("audio_failure_"+id).remove("cloud_attempt_"+id).remove("offline_failure_"+id).remove("offline_attempt_"+id).remove("audio_source_"+id).apply();
  if(Notes.isWatch(c))Wearable.getDataClient(c).deleteDataItems(Uri.parse("wear://*/pocket/audio/"+id),DataClient.FILTER_LITERAL);
  changed(c);
 }
}
