package com.ollie.pocket;
import android.content.Context;
import com.google.android.gms.wearable.*;
import org.json.*;
import java.util.*;
public class NativeLogicTestV11 {
 static int pass=0,fail=0;
 static void test(String id,String s,boolean condition,String evidence){
  if(condition)pass++;else fail++;
  System.out.println(id+"\t"+(condition?"PASS":"FAIL")+"\t"+s+"\t"+evidence);
 }
 static DataItem last(Context c){return c.dataClient.sent.get(c.dataClient.sent.size()-1);}
 static JSONObject newSynthetic(String raw){return Notes.make(UUID.randomUUID().toString(),raw,"Phone",System.currentTimeMillis());}
 public static void main(String[] args) throws Exception {
  System.out.println("id\tresult\tcase\tevidence");
  Context watch=new Context(true),phone=new Context();
  JSONObject first=Notes.newNote(watch,"Make a note that I want to make a fashion app");
  String id=first.getString("id");DataItem payload=last(watch);
  test("N01","Watch saves before transfer",Notes.all(watch).length()==1&&first.getString("sync").equals("Waiting for phone"),"Persisted original and stable ID");
  test("N02","Urgent data-item request",watch.dataClient.lastUrgent,"Mock observed setUrgent()");
  NoteListener.accept(phone,payload);
  test("N03","Phone receives and categorises",Notes.get(phone,id).getString("category").equals("Ideas")&&Notes.get(phone,id).getString("original").equals(first.getString("original")),"Exact transcript retained");
  NoteListener.accept(phone,payload);
  test("N04","Duplicate delivery is idempotent",Notes.all(phone).length()==1,"Same ID delivered twice; one row");
  NoteListener.accept(watch,last(phone));
  test("N05","Ack marks watch delivered",Notes.get(watch,id).getString("sync").equals("Delivered")&&watch.dataClient.deletes.contains("wear://*/pocket/note/"+id),"Acknowledgement processed and data item delete requested");
  int before=watch.dataClient.sent.size();Notes.retry(watch);
  test("N06","No resending delivered note",watch.dataClient.sent.size()==before,"Retry skipped delivered record");
  watch.dataClient.fail=true;JSONObject second=Notes.newNote(watch,"Call dentist");watch.dataClient.fail=false;
  test("N07","Failed transport retains pending note",Notes.get(watch,second.getString("id")).getString("sync").equals("Waiting for phone"),"No phone required to save transcript");
  Notes.retry(watch);DataItem retry=last(watch);NoteListener.accept(phone,retry);
  test("N08","Reopening/retry delivers pending note",Notes.get(phone,second.getString("id"))!=null,"Mock retry produced phone row");
  Context failingPhone=new Context();failingPhone.failCommit=true;
  NoteListener.accept(failingPhone,retry);
  test("N09","Failed phone storage must not ack",failingPhone.dataClient.sent.isEmpty()&&Notes.all(failingPhone).length()==0,"Commit failure; no acknowledgement");
  Context reconciled=new Context();reconciled.dataClient.pending.add(payload);NoteListener.reconcile(reconciled);
  test("N10","Foreground reconciliation recovers queued item",Notes.get(reconciled,id)!=null,"Mock getDataItems returns stored item");
  Context newPhone=new Context();DataItem oldAck=last(phone);Notes.resendHistory(watch);for(DataItem item:watch.dataClient.sent.subList(watch.dataClient.sent.size()-Notes.all(watch).length(),watch.dataClient.sent.size()))NoteListener.accept(newPhone,item);
  test("N11","Recover delivered notes on phone replacement",Notes.get(newPhone,id)!=null,"Explicit resend history restored prior delivered note");
  JSONObject afterResend=Notes.get(watch,id);
  NoteListener.accept(watch,oldAck);
  test("N20","Stale acknowledgement cannot clear new restore attempt",Notes.get(watch,id).getString("sync").equals("Waiting for phone")&&afterResend.getString("attempt").equals(Notes.get(watch,id).getString("attempt")),"Restore uses a new attempt ID");
  Context badStore=new Context();badStore.storage.put("notes","corrupt-json");Notes.newNote(badStore,"A new thought");
  test("N12","Corrupt note store quarantined, not silently overwritten",badStore.storage.get("recovery_raw").equals("corrupt-json")&&badStore.storage.containsKey("storage_warning"),"Malformed prior storage retained for explicit recovery");
  Context longWatch=new Context(true);boolean rejected=false;try{Notes.newNote(longWatch,"x".repeat(12001));}catch(IllegalArgumentException e){rejected=true;}
  test("N13","Oversize watch capture is accepted or visibly rejected",rejected&&Notes.all(longWatch).length()==0,"Repository rejects before queuing; UI length guard shows explanation");
  Context imported=new Context();JSONObject invalid=newSynthetic("Bad category");invalid.put("category","Not a valid category");invalid.put("id","not-uuid");int count=Notes.merge(imported,new JSONArray().put(invalid));
  test("N14","Native import validates ID & category",count==0,"Invalid ID/category imported: "+count);
  JSONObject note=newSynthetic("An idea");Notes.put(imported,note);JSONObject older=new JSONObject(note.toString()).put("updated",note.getLong("updated")-1).put("title","Old");
  test("N15","Older backup ignored",Notes.merge(imported,new JSONArray().put(older))==0,"Last-updated comparison");
  JSONObject tomb=new JSONObject(note.toString()).put("updated",note.getLong("updated")+1).put("deleted",true);Notes.merge(imported,new JSONArray().put(tomb));
  test("N16","Old backup cannot revive tombstone",Notes.merge(imported,new JSONArray().put(note))==0&&Notes.get(imported,note.getString("id")).getBoolean("deleted"),"Tombstone retained");
  JSONObject conflict=new JSONObject(tomb.toString()).put("updated",tomb.getLong("updated")).put("title","Same-time edit");
  test("N17","Same-time concurrent edit is conflict-visible",Notes.mergeDetailed(imported,new JSONArray().put(conflict)).conflicts()==1,"Equal timestamp conflict counted; UI reports conflicts");
  Context racing=new Context();JSONObject initial=newSynthetic("Original");Notes.put(racing,initial);JSONObject stale=Notes.get(racing,initial.getString("id"));JSONObject edited=Notes.get(racing,initial.getString("id"));edited.put("title","AI improved");edited.put("updated",edited.getLong("updated")+1);Notes.put(racing,edited);Notes.update(racing,stale.getString("id"),latest->Notes.set(latest,"done",true));
  test("N18","Done update preserves concurrent title edit",Notes.get(racing,initial.getString("id")).getString("title").equals("AI improved"),"Field-specific update preserved newer title");
  boolean controlled=false;try{Notes.newNote(new Context(),"  ");}catch(IllegalArgumentException e){controlled=true;}catch(Exception e){controlled=false;}
  test("N19","Empty input rejected cleanly at storage boundary",controlled,"Whitespace rejected with controlled IllegalArgumentException");
  JSONObject future=newSynthetic("Future time");future.put("updated",System.currentTimeMillis()+10L*365*86400000L);test("N21","Future timestamp backup rejected",Notes.mergeDetailed(imported,new JSONArray().put(future)).invalid()==1,"Far-future updated date rejected before merge");
  JSONObject replacement=new JSONObject(tomb.toString()).put("original","Changed evidence").put("updated",tomb.getLong("updated")+2);
  test("N22","A newer backup cannot replace original evidence",Notes.mergeDetailed(imported,new JSONArray().put(replacement)).conflicts()==1&&Notes.get(imported,note.getString("id")).getString("original").equals(note.getString("original")),"UUID collision rejected, even with newer timestamp");
  JSONObject resurrection=new JSONObject(tomb.toString()).put("deleted",false).put("updated",tomb.getLong("updated")+2);
  test("N23","Clock skew cannot resurrect deleted note",Notes.mergeDetailed(imported,new JSONArray().put(resurrection)).conflicts()==1&&Notes.get(imported,note.getString("id")).getBoolean("deleted"),"Newer conflicting non-deleted backup held");
  Context verified=new Context();JSONObject corrected=newSynthetic("Raw recognition");corrected.put("corrected","User correction").put("transcript_review",false);Notes.put(verified,corrected);
  JSONObject legacy=new JSONObject(corrected.toString()).put("updated",corrected.getLong("updated")+1);legacy.remove("corrected");legacy.remove("transcript_review");
  test("N24","Legacy backup cannot strip correction/review",Notes.mergeDetailed(verified,new JSONArray().put(legacy)).conflicts()==1&&Notes.get(verified,corrected.getString("id")).getString("corrected").equals("User correction"),"Review metadata retained");
  JSONObject legitimate=new JSONObject(corrected.toString()).put("updated",corrected.getLong("updated")+2).put("corrected","New correction");
  test("N25","Explicit subsequent correction is importable",Notes.mergeDetailed(verified,new JSONArray().put(legitimate)).imported()==1&&Notes.get(verified,corrected.getString("id")).getString("corrected").equals("New correction"),"Original unchanged");
  JSONObject impossible=newSynthetic("Impossible chronology");impossible.put("created",impossible.getLong("updated")+1000);
  test("N26","Impossible chronology rejected",Notes.mergeDetailed(verified,new JSONArray().put(impossible)).invalid()==1,"Created after updated");
  JSONObject malformed=newSynthetic("Synthetic");malformed.put("original",new JSONObject().put("text","not a transcript"));
  test("N27","Non-string transcript rejected",Notes.mergeDetailed(verified,new JSONArray().put(malformed)).invalid()==1,"JSON object is not coerced into text");
  JSONObject pending=newSynthetic("Possible idea");TranscriptReview.pending(pending);pending.put("category","Ideas");
  test("N28","Unverified transcript cannot be silently refiled by backup",Notes.mergeDetailed(verified,new JSONArray().put(pending)).invalid()==1,"Needs explicit review before filing");
  JSONObject malformedFlag=newSynthetic("Synthetic");malformedFlag.put("deleted","true");
  test("N29","Non-boolean tombstone rejected",Notes.mergeDetailed(verified,new JSONArray().put(malformedFlag)).invalid()==1,"String flag is not coerced into deletion");
  Context retryDraft=new Context();String draftId=UUID.randomUUID().toString();retryDraft.failCommit=true;boolean failed=false;try{Notes.saveCapture(retryDraft,draftId,"A failed draft");}catch(IllegalStateException e){failed=true;}
  retryDraft.failCommit=false;Notes.saveCapture(retryDraft,draftId,"A failed draft");Notes.saveCapture(retryDraft,draftId,"A failed draft");
  test("N30","Native capture retries keep stable ID",failed&&Notes.all(retryDraft).length()==1&&Notes.get(retryDraft,draftId).optString("original").equals("A failed draft"),"Failed commit and retry; one saved note");
  boolean uuidConflict=false;try{Notes.saveCapture(retryDraft,draftId,"Different text");}catch(IllegalArgumentException ex){uuidConflict=true;}
  test("N31","Draft UUID cannot overwrite original capture",uuidConflict&&Notes.get(retryDraft,draftId).optString("original").equals("A failed draft"),"Conflicting content rejected");
  System.err.println("Native mock tests: PASS="+pass+" FAIL="+fail);
  if(fail>0)System.exit(1);
 }
}
