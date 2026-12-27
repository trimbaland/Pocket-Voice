package com.ollie.pocket;

import android.content.Context;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** One thing on the home screen: text, a recording, or both under the same ID. */
final class Items {
 record Item(String id,JSONObject note,AudioStore.Clip clip,long created,boolean deleted){
  boolean archived(){return note!=null&&note.optBoolean("done");}
  String label(){String c=note==null?"Inbox":note.optString("category","Inbox");return c.equals("Inbox")?"":c;}
 }
 static boolean hidden(Context c,String id){return "yes".equals(Notes.prefs(c).getString("audio_trash_"+id,""));}

 /** Newest first, including recordings that have no text yet and anything in Deleted. */
 static List<Item> all(Context c)throws IOException{
  Map<String,AudioStore.Clip> audio=new HashMap<>();for(AudioStore.Clip clip:AudioSync.store(c).list())audio.put(clip.id(),clip);
  List<Item> out=new ArrayList<>();JSONArray a=Notes.all(c);
  for(int i=0;i<a.length();i++){
   JSONObject n=a.optJSONObject(i);if(n==null)continue;String id=n.optString("id");AudioStore.Clip clip=audio.remove(id);
   if(!n.optBoolean("erased"))out.add(new Item(id,n,clip,n.optLong("created"),n.optBoolean("deleted")));
  }
  for(AudioStore.Clip clip:audio.values())out.add(new Item(clip.id(),null,clip,clip.created(),hidden(c,clip.id())));
  out.sort((x,y)->Long.compare(y.created,x.created));return out;
 }
 /** Text and recording move together, and both come back together. */
 static void delete(Context c,String id,boolean deleted){
  synchronized(Notes.class){
   JSONObject n=Notes.get(c,id);
   if(n!=null){if(!n.optBoolean("erased"))Notes.update(c,id,x->Notes.set(x,"deleted",deleted));if(!hidden(c,id))return;}
   var edit=Notes.prefs(c).edit();if(deleted&&n==null)edit.putString("audio_trash_"+id,"yes");else edit.remove("audio_trash_"+id);
   if(!edit.commit())throw new IllegalStateException("Storage failed");
  }
  AudioSync.changed(c);
 }
 static void archive(Context c,String id,boolean done){Notes.update(c,id,x->Notes.set(x,"done",done));}
 /** Permanent. Audio first, so a failure leaves the item in Deleted rather than leaving hidden audio behind. */
 static void erase(Context c,Collection<String> ids)throws IOException{
  for(String id:ids){if(AudioSync.store(c).get(id)!=null)AudioSync.delete(c,id);if(!Notes.prefs(c).edit().remove("audio_trash_"+id).commit())throw new IOException("Storage failed");}
  Notes.erase(c,ids);AudioSync.changed(c);
 }
}
