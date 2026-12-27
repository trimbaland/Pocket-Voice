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
 static synchronized JSONObject newNote(Context c,String original){return saveCapture(c,UUID.randomUUID().toString(),original);}
 static synchronized JSONObject saveCapture(Context c,String id,String original){
  if(original==null||original.trim().isEmpty()||original.length()>MAX_TRANSCRIPT||!validId(id))throw new IllegalArgumentException("Invalid or oversized note");
  JSONObject n=get(c,id);
  if(n!=null){if(!original.equals(n.optString("original")))throw new IllegalArgumentException("Capture ID conflict");}
  else {n=make(id,original,isWatch(c)?"Watch":"Phone",System.currentTimeMillis());if(isWatch(c))set(n,"attempt",UUID.randomUUID().toString());}
  // Always re-commit on retry: SharedPreferences can update memory even if its disk commit fails.
  put(c,n);if(isWatch(c))send(c,n);return n;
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
 /** Recently deleted notes, newest deletion first. Their text is still recoverable. */
 static List<JSONObject> trash(Context c){
  List<JSONObject> out=new ArrayList<>();JSONArray a=all(c);
  for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n!=null&&n.optBoolean("deleted")&&!n.optBoolean("erased"))out.add(n);}
  out.sort((x,y)->Long.compare(y.optLong("updated"),x.optLong("updated")));return out;
 }
 static boolean erased(Context c,String id){JSONObject n=get(c,id);return n!=null&&n.optBoolean("erased");}
 /** Explicit, irreversible erase of already deleted notes. A blank marker keeps the ID, so a late
  * watch delivery or an old backup cannot bring the note back. */
 static synchronized int erase(Context c,Collection<String> ids){
  JSONArray a=all(c);int count=0;
  for(int i=0;i<a.length();i++){
   JSONObject n=a.optJSONObject(i);if(n==null||!n.optBoolean("deleted")||n.optBoolean("erased")||!ids.contains(n.optString("id")))continue;
   JSONObject blank=new JSONObject();
   for(String key:new String[]{"id","created","source"})set(blank,key,n.opt(key));
   for(String key:new String[]{"original","title"})set(blank,key,"");
   set(blank,"category","Inbox");set(blank,"kind","Note");set(blank,"done",false);set(blank,"deleted",true);set(blank,"erased",true);
   set(blank,"updated",Math.max(System.currentTimeMillis(),n.optLong("updated")+1));
   try{a.put(i,blank);}catch(JSONException e){throw new IllegalStateException(e);}count++;
  }
  if(count>0)write(c,a);return count;
 }
 record MergeResult(int imported,int invalid,int conflicts){}
 static boolean validText(JSONObject n,String key,boolean blankAllowed){
  Object raw=n.opt(key);return raw instanceof String&&((String)raw).length()<=MAX_TRANSCRIPT&&(blankAllowed||!((String)raw).trim().isEmpty());
 }
 static boolean exactTime(JSONObject n,String key,long max){
  Object raw=n.opt(key);if(!(raw instanceof Number))return false;
  double value=((Number)raw).doubleValue();return Double.isFinite(value)&&Math.floor(value)==value&&value>=0&&value<=max;
 }
 static synchronized MergeResult mergeDetailed(Context c,JSONArray a){
  int count=0,invalid=0,conflicts=0;JSONArray old=all(c);
  LinkedHashMap<String,JSONObject> entries=new LinkedHashMap<>();
  for(int i=0;i<old.length();i++){JSONObject n=old.optJSONObject(i);if(n!=null)entries.put(n.optString("id"),n);}
  long maxFuture=System.currentTimeMillis()+86400000L;
  for(int i=0;i<a.length();i++){
   JSONObject n=a.optJSONObject(i);
   if(n==null||!(n.opt("id") instanceof String)||!validId(n.optString("id"))||!validText(n,"original",false)||!validText(n,"title",false)||(n.has("corrected")&&(!validText(n,"corrected",true)||(!n.optString("corrected").isEmpty()&&n.optString("corrected").trim().isEmpty())))||!Arrays.asList(Organizer.GROUPS).contains(n.optString("category"))||!Arrays.asList("Note","Idea","Task").contains(n.optString("kind"))||!exactTime(n,"created",maxFuture)||!exactTime(n,"updated",maxFuture)||n.optLong("updated")<n.optLong("created")){invalid++;continue;}
   boolean invalidFlag=false;for(String flag:new String[]{"done","deleted","review","transcript_review","suspect_transcript","titled"})if(n.has(flag)&&!(n.opt(flag) instanceof Boolean))invalidFlag=true;
   if(invalidFlag||(n.optBoolean("transcript_review")&&(!"Inbox".equals(n.optString("category"))||!"Note".equals(n.optString("kind"))))){invalid++;continue;}
   JSONObject prev=entries.get(n.optString("id"));
   // A UUID identifies one immutable capture. Never let a backup substitute the evidence.
   if(prev!=null&&(!prev.optString("original").equals(n.optString("original"))||prev.optLong("created")!=n.optLong("created"))){conflicts++;continue;}
   // A legacy backup cannot silently remove a corrected transcript or review state.
   if(prev!=null&&n.optLong("updated")>prev.optLong("updated")&&((prev.has("corrected")&&!n.has("corrected"))||(prev.has("transcript_review")&&!n.has("transcript_review"))||(prev.optBoolean("deleted")&&!n.optBoolean("deleted")))){conflicts++;continue;}
   if(prev==null||n.optLong("updated")>prev.optLong("updated")){entries.put(n.optString("id"),n);count++;}
   else if(n.optLong("updated")==prev.optLong("updated")&&!sameContent(n,prev)){conflicts++;}
  }
  if(count>0){JSONArray merged=new JSONArray();for(JSONObject n:entries.values())merged.put(n);write(c,merged);}
  return new MergeResult(count,invalid,conflicts);
 }
 static boolean sameContent(JSONObject a,JSONObject b){return a.optString("title").equals(b.optString("title"))&&a.optString("original").equals(b.optString("original"))&&a.optString("corrected").equals(b.optString("corrected"))&&a.optBoolean("transcript_review")==b.optBoolean("transcript_review")&&a.optBoolean("suspect_transcript")==b.optBoolean("suspect_transcript")&&a.optBoolean("review")==b.optBoolean("review")&&a.optString("category").equals(b.optString("category"))&&a.optString("kind").equals(b.optString("kind"))&&a.optBoolean("done")==b.optBoolean("done")&&a.optBoolean("deleted")==b.optBoolean("deleted");}
 static int merge(Context c,JSONArray a){return mergeDetailed(c,a).imported();}
}
