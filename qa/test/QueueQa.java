package com.ollie.pocket;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tests the production queue policy and engine lifecycle; fake scheduler, fake recognizer, real files. */
public class QueueQa {
 static int pass,fail;
 static void check(String id,boolean ok,String desc){System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+desc);if(ok)pass++;else fail++;}
 static final class Scheduler implements TranscriptionQueue.Scheduler {
  TranscriptionQueue.Mode configured=TranscriptionQueue.Mode.NONE;
  final Map<String,TranscriptionQueue.Mode> jobs=new LinkedHashMap<>();
  public void configure(TranscriptionQueue.Mode m){configured=m;}
  public void enqueue(String id,TranscriptionQueue.Mode m){jobs.put(id,m);}
  public void cancel(String id){jobs.remove(id);}
 }
 static AudioStore.Clip clip(Context c)throws Exception{return OfflineQa.clip(c,16000,1000,false);}
 static void local(Context c)throws Exception{OfflineQa.modelFixture(c,OfflineModelStore.Language.EN);c.storage.put("offline_language","en");c.storage.put("offline_auto","true");}
 static TranscriptionQueue.Outcome run(Context c,AudioStore.Clip clip,TranscriptionQueue.Mode mode){return TranscriptionQueue.run(c,clip.id(),mode,()->false);}
 static final TranscriptionQueue.Mode OFF=TranscriptionQueue.Mode.OFFLINE, CLOUD=TranscriptionQueue.Mode.CLOUD;
 static final TranscriptionQueue.Outcome DONE=TranscriptionQueue.Outcome.DONE, RETRY=TranscriptionQueue.Outcome.RETRY;
 public static void main(String[] args)throws Exception{
  System.out.println("id\tresult\tcase");
  Context phone=new Context();Scheduler s=new Scheduler();AudioStore.Clip a=clip(phone);
  TranscriptionQueue.capture(phone,a,s);
  check("J01",s.jobs.isEmpty()&&s.configured==TranscriptionQueue.Mode.NONE,"No default automatic processing");
  phone.storage.put("mock_key","exists");phone.storage.put("audio_auto","true");
  TranscriptionQueue.capture(phone,a,s);
  check("J02",s.configured==CLOUD&&s.jobs.get(a.id())==CLOUD,"Explicit cloud opt-in chooses network-constrained job");
  local(phone);s.jobs.clear();TranscriptionQueue.capture(phone,a,s);
  check("J03",s.configured==OFF&&s.jobs.get(a.id())==OFF,"Offline preference wins over cloud; no fallback");
  Context watch=new Context(true);AudioStore.Clip w=clip(watch);watch.storage.putAll(phone.storage);Scheduler watched=new Scheduler();
  TranscriptionQueue.capture(watch,w,watched);
  check("J04",watched.jobs.isEmpty()&&watched.configured==TranscriptionQueue.Mode.NONE,"Watch cannot enqueue recognition");
  AudioStore.Clip orphan=clip(phone);Scheduler recovered=new Scheduler();TranscriptionQueue.reconcile(phone,recovered);
  check("J05",recovered.jobs.size()==2&&recovered.jobs.get(orphan.id())==OFF,"Reconciliation discovers durable audio never enqueued");
  TranscriptionQueue.reconcile(phone,recovered);
  check("J06",recovered.jobs.size()==2,"Repeat reconciliation yields stable UUID+mode identity");
  int count=OfflineEngine.calls;
  check("J07",run(phone,a,CLOUD)==DONE&&OfflineEngine.calls==count&&Notes.get(phone,a.id())==null,"Stale cloud work exits without using either engine");
  check("J08",run(phone,a,OFF)==DONE&&Notes.get(phone,a.id())!=null&&OfflineEngine.calls==count+1&&!AudioTranscription.busy(a.id()),"Worker waits until transcript is durably saved and claim released");
  check("J09",run(phone,a,OFF)==DONE&&OfflineEngine.calls==count+1&&Notes.all(phone).length()==1,"Repeated job cannot duplicate saved transcript");
  // Existing transcript and tombstone are both terminal for automatic transcription.
  Notes.update(phone,a.id(),latest->Notes.set(latest,"deleted",true));
  check("J10",run(phone,a,OFF)==DONE&&Notes.get(phone,a.id()).optBoolean("deleted")&&OfflineEngine.calls==count+1,"Deleted transcription never resurrected");
  check("J11",run(phone,orphan,OFF)==DONE&&Notes.get(phone,orphan.id())!=null,"Orphan recovered without foreground UI");
  AudioStore.Clip stopped=clip(phone);
  check("J12",TranscriptionQueue.run(phone,stopped.id(),OFF,()->true)==RETRY&&!AudioTranscription.busy(stopped.id())&&Notes.get(phone,stopped.id())==null,"Stopped before start does not claim or infer");
  AudioStore.Clip paused=clip(phone);AtomicBoolean stop=new AtomicBoolean();OfflineEngine.start=new CountDownLatch(1);OfflineEngine.finish=new CountDownLatch(1);
  ExecutorService tester=Executors.newSingleThreadExecutor();
  Future<TranscriptionQueue.Outcome> running=tester.submit(()->TranscriptionQueue.run(phone,paused.id(),OFF,stop::get));
  check("J13",OfflineEngine.start.await(3,TimeUnit.SECONDS)&&!running.isDone()&&AudioTranscription.busy(paused.id()),"Scheduler-facing task stays active during inference");
  check("J14",run(phone,paused,OFF)==RETRY,"Concurrent worker retries rather than launching duplicate");
  stop.set(true);OfflineEngine.finish.countDown();
  check("J15",running.get(3,TimeUnit.SECONDS)==RETRY&&Notes.get(phone,paused.id())==null&&!AudioTranscription.busy(paused.id())&&AudioSync.store(phone).get(paused.id())!=null&&!phone.storage.containsKey("offline_attempt_"+paused.id()),"Cooperative stop retains audio and clears controlled attempt");
  OfflineEngine.start=null;OfflineEngine.finish=null;
  check("J16",run(phone,paused,OFF)==DONE&&Notes.get(phone,paused.id())!=null,"Controlled stop can be retried automatically");
  AudioStore.Clip crash=clip(phone);phone.storage.put("offline_attempt_"+crash.id(),"true");
  check("J17",run(phone,crash,OFF)==DONE&&Notes.get(phone,crash.id())==null&&OfflineTranscription.failure(phone,crash.id()).contains("interrupted"),"Unknown native crash is held instead of a crash loop");
  AudioStore.Clip removed=clip(phone);AudioSync.delete(phone,removed.id());
  check("J18",run(phone,removed,OFF)==DONE&&Notes.get(phone,removed.id())==null&&!AudioTranscription.saveText(phone,removed,"Late result"),"Deleted local audio cannot generate a late note");
  AudioStore.Clip revoke=clip(phone);phone.storage.remove("offline_auto");phone.storage.remove("audio_auto");
  check("J19",run(phone,revoke,OFF)==DONE&&Notes.get(phone,revoke.id())==null,"Consent revoked after enqueue prevents inference");
  phone.storage.put("audio_auto","true");phone.storage.put("cloud_attempt_"+revoke.id(),"true");
  check("J20",run(phone,revoke,CLOUD)==DONE&&AudioTranscription.failure(phone,revoke.id()).contains("interrupted")&&Notes.get(phone,revoke.id())==null,"Interrupted possibly billed upload never automatically replayed");
  AudioStore.Clip failed=clip(phone);phone.storage.put("audio_failure_"+failed.id(),"Retry manually");
  check("J21",run(phone,failed,CLOUD)==DONE&&!AudioTranscription.busy(failed.id()),"Terminal failure requires explicit retry");
  check("J22",TranscriptionQueue.run(phone,"../../private",CLOUD,()->false)==DONE,"Invalid work payload cannot select arbitrary files");
  Context missing=new Context();missing.storage.put("offline_language","es");missing.storage.put("offline_auto","true");missing.storage.put("mock_key","exists");missing.storage.put("audio_auto","true");AudioStore.Clip m=clip(missing);
  check("J23",run(missing,m,OFF)==DONE&&OfflineTranscription.failure(missing,m.id()).contains("Download")&&AudioTranscription.failure(missing,m.id()).isEmpty(),"Missing selected model yields visible error, never uploads");
  // Actual audio receipt integration invokes same queue adapter after verified publication.
  Context intake=new Context();local(intake);AudioStore.Clip inbound=clip(intake);CaptureWork.requests.clear();AudioSync.process(intake,inbound);
  check("J24",CaptureWork.requests.get(inbound.id())==OFF,"New phone capture goes through scheduler interface");
  // Manual edit during recognition wins, including after a worker stops.
  AudioStore.Clip manual=clip(intake);OfflineEngine.start=new CountDownLatch(1);OfflineEngine.finish=new CountDownLatch(1);
  Future<TranscriptionQueue.Outcome> late=tester.submit(()->run(intake,manual,OFF));
  OfflineEngine.start.await(3,TimeUnit.SECONDS);AudioTranscription.saveText(intake,manual,"My exact wording");OfflineEngine.finish.countDown();
  check("J25",late.get(3,TimeUnit.SECONDS)==DONE&&Notes.get(intake,manual.id()).optString("original").equals("My exact wording"),"Manual transcript wins over late automatic output");
  Context badLang=new Context();badLang.storage.put("offline_language","invalid");badLang.storage.put("offline_auto","true");badLang.storage.put("mock_key","exists");badLang.storage.put("audio_auto","true");AudioStore.Clip invalid=clip(badLang);Scheduler badScheduler=new Scheduler();TranscriptionQueue.capture(badLang,invalid,badScheduler);
  check("J26",badScheduler.configured==OFF&&badScheduler.jobs.isEmpty()&&run(badLang,invalid,CLOUD)==DONE,"Invalid offline language cannot cause a cloud fallback");
  OfflineEngine.start=null;OfflineEngine.finish=null;OfflineEngine.text="File under work I need to call the dentist";AudioStore.Clip routed=clip(intake);
  boolean transcription=run(intake,routed,OFF)==DONE;
  var pending=Notes.get(intake,routed.id());
  check("J27",transcription&&pending!=null&&pending.optBoolean("transcript_review")&&"Inbox".equals(pending.optString("category"))&&"Work".equals(pending.optString("suggested_category")),"Explicit spoken routing remains a suggestion until on-device transcript is reviewed");
  boolean confirmed=TranscriptReview.confirm(intake,routed.id(),OfflineEngine.text);var filed=Notes.get(intake,routed.id());
  check("J28",confirmed&&"Work".equals(filed.optString("category"))&&"Task".equals(filed.optString("kind"))&&OfflineEngine.text.equals(filed.optString("original"))&&AudioSync.store(intake).get(routed.id())!=null,"User-confirmed route, kind, original and audio preserved");
  tester.shutdownNow();System.err.println("Queue QA: "+pass+" pass / "+fail+" fail");System.exit(fail==0?0:1);
 }
}
