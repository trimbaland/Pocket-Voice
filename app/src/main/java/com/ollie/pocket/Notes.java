package com.ollie.pocket;
import android.content.*;
import android.content.res.Configuration;
import org.json.*;
import java.util.*;
import java.util.function.Consumer;
import com.google.android.gms.wearable.*;

final class Notes {
 static final String ACTION="com.ollie.pocket.CHANGED";
 static final int MAX_TRANSCRIPT=12000;
 static boolean isWatch(Context c){return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_WATCH;}
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("pocket",Context.MODE_PRIVATE);}
 static boolean validId(String id){return id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
 static JSONObject make(String id,String original,String source,long when){
  if(!validId(id)||original==null||original.trim().isEmpty()||original.length()>MAX_TRANSCRIPT)throw new IllegalArgumentException("Invalid or oversized note");
  Organizer.Result r=Organizer.organize(original);
  JSONObject n=new JSONObject();
  set(n,"id",id);set(n,"original",original);set(n,"title",r.title());set(n,"category",r.category());set(n,"kind",r.kind());set(n,"review",r.review());set(n,"source",source);set(n,"created",when);set(n,"updated",when);set(n,"done",false);set(n,"deleted",false);set(n,"sync",source.equals("Watch")?"Waiting for phone":"Saved on phone");set(n,"treatment","Offline");return n;
 }
 static synchronized JSONArray all(Context c){
  String raw=prefs(c).getString("notes","[]");
  try{return new JSONArray(raw);}catch(Exception e){
   // Do not overwrite corrupt content. Preserve every different raw value for manual recovery.
   String q=prefs(c).getString("recovery_raw","");
   if(!raw.equals(q)&&!prefs(c).edit().putString("recovery_raw",raw).putString("storage_warning","Note storage was damaged; original bytes are retained for recovery.").commit())throw new IllegalStateException("Cannot preserve damaged store");
   return new JSONArray();
  }
 }
 static synchronized JSONObject get(Context c,String id){JSONArray a=all(c);for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n!=null&&id.equals(n.optString("id")))return n;}return null;}
 static synchronized void write(Context c,JSONArray a){
  if(!prefs(c).edit().putString("notes",a.toString()).commit())throw new IllegalStateException("Storage failed");
  c.sendBroadcast(new Intent(ACTION).setPackage(c.getPackageName()));
 }
 static synchronized void put(Context c,JSONObject n){
  JSONArray a=all(c),b=new JSONArray();boolean found=false;
  for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;if(o.optString("id").equals(n.optString("id"))){b.put(n);found=true;}else b.put(o);}
  if(!found)b.put(n);write(c,b);
 }
 // Read the latest record and merge only selected fields. Never write a stale card snapshot.
 static synchronized boolean update(Context c,String id,Consumer<JSONObject> edit){
  JSONObject n=get(c,id);if(n==null)return false;edit.accept(n);
  set(n,"updated",Math.max(System.currentTimeMillis(),n.optLong("updated")+1));put(c,n);return true;
 }
 static synchronized JSONObject newNote(Context c,String original){
  if(original==null||original.trim().isEmpty()||original.length()>MAX_TRANSCRIPT)throw new IllegalArgumentException("Invalid or oversized note");
  JSONObject n=make(UUID.randomUUID().toString(),original,isWatch(c)?"Watch":"Phone",System.currentTimeMillis());
  if(isWatch(c))set(n,"attempt",UUID.randomUUID().toString());put(c,n);if(isWatch(c))send(c,n);return n;
 }
 static void set(JSONObject n,String k,Object v){try{n.put(k,v);}catch(JSONException e){throw new IllegalStateException(e);}}
 static void send(Context c,JSONObject n){
  if(!isWatch(c)||!"Waiting for phone".equals(n.optString("sync")))return;
  PutDataMapRequest req=PutDataMapRequest.create("/pocket/note/"+n.optString("id"));
  req.getDataMap().putString("id",n.optString("id"));req.getDataMap().putString("original",n.optString("original"));req.getDataMap().putLong("created",n.optLong("created"));req.getDataMap().putString("attempt",n.optString("attempt",""));
  try{Wearable.getDataClient(c).putDataItem(req.asPutDataRequest().setUrgent()).addOnFailureListener(e->{});}catch(Exception ignored){}
 }
 static void retry(Context c){if(!isWatch(c))return;JSONArray a=all(c);for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n!=null&&!n.optBoolean("deleted"))send(c,n);}}
 static synchronized void resendHistory(Context c){
  if(!isWatch(c))return;
  JSONArray a=all(c);
  for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n==null||n.optBoolean("deleted")||n.optString("original").length()>MAX_TRANSCRIPT)continue;set(n,"attempt",UUID.randomUUID().toString());set(n,"sync","Waiting for phone");}
  write(c,a);retry(c);
 }
 record MergeResult(int imported,int invalid,int conflicts){}
 static synchronized MergeResult mergeDetailed(Context c,JSONArray a){
  int count=0,invalid=0,conflicts=0;JSONArray old=all(c);
  LinkedHashMap<String,JSONObject> entries=new LinkedHashMap<>();
  for(int i=0;i<old.length();i++){JSONObject n=old.optJSONObject(i);if(n!=null)entries.put(n.optString("id"),n);}
  long maxFuture=System.currentTimeMillis()+86400000L;
  for(int i=0;i<a.length();i++){
   JSONObject n=a.optJSONObject(i);
   if(n==null||!validId(n.optString("id"))||n.optString("original").trim().isEmpty()||n.optString("original").length()>MAX_TRANSCRIPT||n.optString("corrected").length()>MAX_TRANSCRIPT||n.optString("title").trim().isEmpty()||!Arrays.asList(Organizer.GROUPS).contains(n.optString("category"))||!Arrays.asList("Note","Idea","Task").contains(n.optString("kind"))||n.optLong("created",-1)<0||n.optLong("updated",-1)<0||n.optLong("updated")>maxFuture){invalid++;continue;}
   JSONObject prev=entries.get(n.optString("id"));
   if(prev==null||n.optLong("updated")>prev.optLong("updated")){entries.put(n.optString("id"),n);count++;}
   else if(n.optLong("updated")==prev.optLong("updated")&&!sameContent(n,prev)){conflicts++;}
  }
  if(count>0){JSONArray merged=new JSONArray();for(JSONObject n:entries.values())merged.put(n);write(c,merged);}
  return new MergeResult(count,invalid,conflicts);
 }
 static boolean sameContent(JSONObject a,JSONObject b){return a.optString("title").equals(b.optString("title"))&&a.optString("original").equals(b.optString("original"))&&a.optString("corrected").equals(b.optString("corrected"))&&a.optBoolean("transcript_review")==b.optBoolean("transcript_review")&&a.optBoolean("review")==b.optBoolean("review")&&a.optString("category").equals(b.optString("category"))&&a.optString("kind").equals(b.optString("kind"))&&a.optBoolean("done")==b.optBoolean("done")&&a.optBoolean("deleted")==b.optBoolean("deleted");}
 static int merge(Context c,JSONArray a){return mergeDetailed(c,a).imported();}
}
