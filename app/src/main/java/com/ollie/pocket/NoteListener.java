package com.ollie.pocket;
import android.content.Context;
import android.net.Uri;
import com.google.android.gms.wearable.*;
import org.json.JSONObject;
public class NoteListener extends WearableListenerService {
 @Override public void onDataChanged(DataEventBuffer events){for(DataEvent event:events)if(event.getType()==DataEvent.TYPE_CHANGED)accept(this,event.getDataItem());}
 static void reconcile(Context context){
  Context c=context.getApplicationContext();
  try{Wearable.getDataClient(c).getDataItems(Uri.parse("wear://*/pocket/"),DataClient.FILTER_PREFIX).addOnSuccessListener(buffer->{try{for(DataItem item:buffer)accept(c,item);}finally{buffer.release();}});}catch(Exception ignored){}
 }
 static void accept(Context c,DataItem item){
  boolean watch=Notes.isWatch(c);String path=item.getUri().getPath();if(path==null)return;
  if(path.startsWith("/pocket/audio/")||path.startsWith("/pocket/audioAck/")){AudioSync.accept(c,item);return;}
  try{
   DataMap m=DataMapItem.fromDataItem(item).getDataMap();String id=m.getString("id","");String attempt=m.getString("attempt","");
   if(!Notes.validId(id))return;
   if(!watch&&path.equals("/pocket/note/"+id)){
    String original=m.getString("original","");String error=original.trim().isEmpty()||original.length()>Notes.MAX_TRANSCRIPT?"Transcript is empty or too long":"";
    if(error.isEmpty()){
     synchronized(Notes.class){
      if(Notes.get(c,id)==null){JSONObject n=Notes.make(id,original,"Watch",m.getLong("created",System.currentTimeMillis()));Notes.set(n,"sync","Delivered");Notes.put(c,n);AiCleanup.maybe(c,n);}
     }
    }
    PutDataMapRequest ack=PutDataMapRequest.create("/pocket/ack/"+id);ack.getDataMap().putString("id",id);ack.getDataMap().putLong("ack",System.currentTimeMillis());ack.getDataMap().putString("attempt",attempt);ack.getDataMap().putString("error",error);Wearable.getDataClient(c).putDataItem(ack.asPutDataRequest().setUrgent());
   }else if(watch&&path.equals("/pocket/ack/"+id)){
    JSONObject n=Notes.get(c,id);
    if(n==null||!n.optString("attempt","").equals(attempt))return;
    String error=m.getString("error","");
    String state=error.isEmpty()?"Delivered":"Needs attention";
    // Receipts are replayed on every app open. Only the first one may rewrite the store and redraw.
    if(!state.equals(n.optString("sync"))){Notes.set(n,"sync",state);Notes.put(c,n);}
    Wearable.getDataClient(c).deleteDataItems(Uri.parse("wear://*/pocket/note/"+id),DataClient.FILTER_LITERAL);
    Wearable.getDataClient(c).deleteDataItems(Uri.parse("wear://*"+path),DataClient.FILTER_LITERAL);
   }
  }catch(Exception ignored){}
 }
}
