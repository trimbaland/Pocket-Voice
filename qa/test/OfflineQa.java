package com.ollie.pocket;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.util.zip.*;

public class OfflineQa {
 static int pass,fail;
 static void check(String id,boolean ok,String desc){System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+desc);if(ok)pass++;else fail++;}
 interface Attempt{void run()throws Exception;}
 static boolean rejects(Attempt a){try{a.run();return false;}catch(Exception e){return true;}}
 static boolean until(BooleanSupplier test)throws Exception{for(int i=0;i<400;i++){if(test.getAsBoolean())return true;Thread.sleep(10);}return false;}
 static byte[] zip(String root,String... extras)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  try(ZipOutputStream z=new ZipOutputStream(bytes)){
   for(String n:new String[]{"am/final.mdl","conf/model.conf","conf/mfcc.conf","graph/HCLr.fst","graph/Gr.fst"}){
    z.putNextEntry(new ZipEntry(root+"/"+n));z.write(new byte[]{1,2,3});z.closeEntry();
   }
   for(String n:extras){z.putNextEntry(new ZipEntry(n));z.write(new byte[]{7});z.closeEntry();}
  }
  return bytes.toByteArray();
 }
 static AudioStore.Clip clip(Context c,int samples,int amplitude,boolean dc)throws Exception{
  byte[] pcm=new byte[samples*2];for(int i=0;i<samples;i++){short value=(short)(dc?amplitude:amplitude*Math.sin(i*.09));pcm[i*2]=(byte)value;pcm[i*2+1]=(byte)(value>>8);}
  AudioStore.Draft d=AudioSync.store(c).begin();d.append(pcm,pcm.length);return d.finish();
 }
 static void modelFixture(Context c,OfflineModelStore.Language l)throws Exception{
  File target=OfflineTranscription.models(c).dir(l);
  for(String name:new String[]{"am/final.mdl","conf/model.conf","conf/mfcc.conf","graph/HCLr.fst","graph/Gr.fst",".pocket-ready"}){
   File f=new File(target,name);f.getParentFile().mkdirs();Files.write(f.toPath(),name.equals(".pocket-ready")?l.sha.getBytes(java.nio.charset.StandardCharsets.US_ASCII):new byte[]{1});
  }
 }
 public static void main(String[] args)throws Exception{
  System.out.println("id\tresult\tcase");
  var lang=OfflineModelStore.Language.EN;
  File temp=Files.createTempDirectory("pocket-model-qa").toFile();
  byte[] good=zip(lang.root);
  File archive=new File(temp,"synthetic.zip");Files.write(archive.toPath(),good);
  File output=new File(temp,"extracted");output.mkdir();OfflineModelStore.extract(archive,output,lang.root);
  check("M01",OfflineModelStore.structure(output),"Expected archive structure unpacked");
  File bad=new File(temp,"bad.zip");Files.write(bad.toPath(),zip(lang.root,lang.root+"/../../outside"));
  File badDir=new File(temp,"bad");badDir.mkdir();check("M02",rejects(()->OfflineModelStore.extract(bad,badDir,lang.root))&&!new File(temp,"outside").exists(),"Zip traversal rejected");
  Files.write(bad.toPath(),zip(lang.root,"unexpected/file"));check("M03",rejects(()->OfflineModelStore.extract(bad,badDir,lang.root)),"Wrong root rejected");
  Files.write(bad.toPath(),zip(lang.root,lang.root+"/.pocket-ready"));check("M04",rejects(()->OfflineModelStore.extract(bad,badDir,lang.root)),"ZIP cannot inject ready marker");
  OfflineModelStore ms=new OfflineModelStore(new File(temp,"models"));
  check("M05",rejects(()->ms.install(lang,new ByteArrayInputStream(good),OfflineModelStore.MAX_ZIP+1,null))&&!ms.ready(lang),"Oversized download blocked");
  check("M06",rejects(()->ms.install(lang,new ByteArrayInputStream(good),good.length+1,null))&&!ms.ready(lang),"Truncated download is not installed");
  check("M07",rejects(()->ms.install(lang,new ByteArrayInputStream(good),good.length,(n,total)->{throw new InterruptedIOException("cancel");}))&&!ms.ready(lang),"Cancelled install is not published");
  check("M08",!ms.ready(lang)&&ms.dir(lang).exists()==false,"Failed staging never appears ready");
  check("M09",rejects(()->ms.install(lang,new ByteArrayInputStream(good),good.length,null))&&!ms.ready(lang),"Altered/unpinned archive is rejected before publishing");
  Files.write(bad.toPath(),zip(lang.root,lang.root+"/data-directory/"));check("M10",rejects(()->OfflineModelStore.extract(bad,badDir,lang.root)),"ZIP directory payload cannot bypass extracted-size limits");
  Context phone=new Context();AudioStore.Clip quiet=clip(phone,16000,5,false);AudioStore.Clip silence=clip(phone,16000,0,false);AudioStore.Clip dc=clip(phone,16000,500,true);AudioStore.Clip shortClip=clip(phone,1600,2000,false);AudioStore.Clip speech=clip(phone,16000,1000,false);
  check("Q01",!AudioSignal.audible(silence),"Digital silence not automatically transcribed");
  check("Q02",!AudioSignal.audible(quiet),"Very quiet signal held for manual review");
  check("Q03",!AudioSignal.audible(dc),"DC stuck mic signal held");
  check("Q04",!AudioSignal.audible(shortClip),"Very short recording retained but not automatically transcribed");
  check("Q05",AudioSignal.audible(speech),"Audible synthetic waveform passes (not speech recognition)");
  check("Q06",AudioSync.store(phone).list().size()==5,"Signal checks do not delete recordings");
  phone.storage.put("mock_key","exists");phone.storage.put("audio_auto","true");
  phone.storage.put("offline_language","en");phone.storage.put("offline_auto","true");
  OfflineTranscription.route(phone,speech);
  check("T01",!AudioTranscription.busy(speech.id())&&!OfflineTranscription.failure(phone,speech.id()).isEmpty()&&AudioTranscription.failure(phone,speech.id()).isEmpty(),"Missing selected offline model never falls back to cloud");
  modelFixture(phone,lang);phone.storage.remove("offline_failure_"+speech.id());
  OfflineTranscription.route(phone,silence);
  check("T02",until(()->!OfflineTranscription.failure(phone,silence.id()).isEmpty())&&Notes.get(phone,silence.id())==null&&OfflineEngine.calls==0,"Silence produces no fake task and no engine call");
  OfflineTranscription.route(phone,speech);
  check("T03",until(()->Notes.get(phone,speech.id())!=null)&&Notes.get(phone,speech.id()).optString("transcription").equals("On-device")&&Notes.get(phone,speech.id()).optBoolean("review")&&Notes.get(phone,speech.id()).optString("category").equals("Inbox")&&Notes.get(phone,speech.id()).optBoolean("transcript_review"),"Local result retained in Inbox with provenance and mandatory transcript review");
  OfflineTranscription.route(phone,speech);check("T04",OfflineEngine.calls==1&&Notes.all(phone).length()==1,"Repeated route cannot duplicate note");
  String original=Notes.get(phone,speech.id()).optString("original");check("T09",TranscriptReview.confirm(phone,speech.id(),"Make a note that I want to make a wardrobe app")&&Notes.get(phone,speech.id()).optString("original").equals(original)&&TranscriptReview.effective(Notes.get(phone,speech.id())).contains("wardrobe")&&Notes.get(phone,speech.id()).optString("category").equals("Ideas")&&!Notes.get(phone,speech.id()).optBoolean("transcript_review"),"Correction preserves raw recognition and refiles only after explicit confirmation");
  AudioStore.Clip race=clip(phone,16000,1000,false);OfflineEngine.start=new CountDownLatch(1);OfflineEngine.finish=new CountDownLatch(1);OfflineTranscription.maybe(phone,race,lang,true);
  check("T05",OfflineEngine.start.await(3,TimeUnit.SECONDS)&&AudioTranscription.busy(race.id())&&!AudioTranscription.claim(race.id()),"Shared claim prevents concurrent cloud/local duplicate");
  AudioTranscription.saveText(phone,race,"A manually corrected transcript");OfflineEngine.finish.countDown();
  check("T06",until(()->!AudioTranscription.busy(race.id()))&&Notes.get(phone,race.id()).optString("original").equals("A manually corrected transcript"),"Late automated result cannot overwrite manual transcript");
  OfflineEngine.start=null;OfflineEngine.finish=null;OfflineEngine.text="";
  AudioStore.Clip empty=clip(phone,16000,1000,false);OfflineTranscription.maybe(phone,empty,lang,true);
  check("T07",until(()->!OfflineTranscription.failure(phone,empty.id()).isEmpty())&&Notes.get(phone,empty.id())==null&&AudioSync.store(phone).get(empty.id())!=null,"Empty recognition retains audio without creating note");
  AudioStore.Clip crash=clip(phone,16000,1000,false);phone.storage.put("offline_attempt_"+crash.id(),"true");int before=OfflineEngine.calls;OfflineTranscription.route(phone,crash);check("T10",!AudioTranscription.busy(crash.id())&&OfflineEngine.calls==before&&OfflineTranscription.failure(phone,crash.id()).contains("interrupted"),"Interrupted inference is held instead of entering a native crash retry loop");
  Context guard=new Context();AudioStore.Clip suspicious=clip(guard,16000*3,1000,false);
  String looping=("send the report ".repeat(20)).trim();
  check("T11",TranscriptReview.suspicious(looping,suspicious.bytes()),"Detects implausibly long and repetitive machine text");
  AudioTranscription.saveText(guard,suspicious,looping,"Cloud",false);
  var held=Notes.get(guard,suspicious.id());
  check("T12",held.optBoolean("suspect_transcript")&&held.optBoolean("transcript_review")&&held.optString("category").equals("Inbox")&&held.optString("original").equals(looping)&&AudioSync.store(guard).get(suspicious.id())!=null,"Suspicious cloud transcript held with raw text and audio, not auto-filed");
  AudioStore.Clip repeated=clip(guard,16000*30,1000,false);
  check("T13",TranscriptReview.suspicious("el que se ha hecho ".repeat(5),repeated.bytes()),"Repetition tripwire works even without excess words per second");
  check("T14",!TranscriptReview.suspicious("I want to make a fashion app",suspicious.bytes()),"Ordinary short example not flagged");
  check("T15",TranscriptReview.confirm(guard,suspicious.id(),"Send the report")&&!Notes.get(guard,suspicious.id()).optBoolean("suspect_transcript")&&Notes.get(guard,suspicious.id()).optString("original").equals(looping),"User confirmation clears warning but retains raw hypothesis");
  Context watch=new Context(true);check("T08",!OfflineTranscription.supported(watch),"Watch never runs local speech engine");
  System.err.println("Offline QA: "+pass+" pass / "+fail+" fail");System.exit(fail==0?0:1);
 }
}
