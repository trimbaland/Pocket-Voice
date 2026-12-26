package com.ollie.pocket;
import android.content.Context;
import com.google.android.gms.wearable.*;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
public class AudioSyncTest {
 static int pass,fail;
 static void check(String id,boolean ok,String desc){System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+desc);if(ok)pass++;else fail++;}
 static boolean until(BooleanSupplier test)throws Exception{for(int i=0;i<200;i++){if(test.getAsBoolean())return true;Thread.sleep(10);}return false;}
 static DataItem last(Context c){return c.dataClient.sent.get(c.dataClient.sent.size()-1);}
 public static void main(String[] args)throws Exception{
  System.out.println("id\tresult\tcase");
  Context watch=new Context(true),phone=new Context();AudioStore.Draft d=AudioSync.store(watch).begin();byte[] data=new byte[16000];new Random(1).nextBytes(data);d.append(data,data.length);AudioStore.Clip clip=d.finish();String id=clip.id();
  AudioSync.send(watch,clip);check("S01",until(()->watch.dataClient.sent.size()==1)&&last(watch).map.getAsset("pcm")!=null&&!AudioSync.delivered(watch,id),"Watch sends asset, not a premature receipt");DataItem payload=last(watch);
  NoteListener.accept(phone,payload);check("S02",until(()->phone.dataClient.sent.size()==1)&&AudioSync.store(phone).get(id)!=null&&AudioStore.hash(AudioSync.store(phone).get(id)).equals(AudioStore.hash(clip)),"Phone acknowledges only when verified recording exists");DataItem ack=last(phone);
  check("S03",!AudioTranscription.auto(phone)&&Notes.get(phone,id)==null&&!AudioTranscription.busy(id),"No automatic transcription/key by default");
  NoteListener.accept(watch,ack);check("S04",until(()->AudioSync.delivered(watch,id))&&AudioSync.store(watch).get(id)!=null,"Watch marks delivered and retains original");
  NoteListener.accept(phone,payload);check("S05",until(()->phone.dataClient.sent.size()==2)&&AudioSync.store(phone).list().size()==1,"Duplicate delivery one file");
  AudioSync.retry(watch,true);check("S06",until(()->watch.dataClient.sent.size()==2)&&!AudioSync.delivered(watch,id),"Restore resets receipt with fresh attempt");DataItem restored=last(watch);
  NoteListener.accept(watch,ack);Thread.sleep(120);check("S07",!AudioSync.delivered(watch,id),"Stale ack cannot mark restored attempt delivered");
  Context replacement=new Context();NoteListener.accept(replacement,restored);check("S08",until(()->replacement.dataClient.sent.size()==1)&&AudioSync.store(replacement).get(id)!=null,"Restore sends bytes to replacement phone");
  Context broken=new Context();broken.failCommit=true;NoteListener.accept(broken,payload);Thread.sleep(200);check("S09",broken.dataClient.sent.isEmpty()&&AudioSync.store(broken).get(id)!=null,"Metadata storage failure withholds receipt; original retained");
  Context corrupt=new Context();DataMap bad=new DataMap();bad.putAll(payload.map);bad.putString("sha","0".repeat(64));NoteListener.accept(corrupt,new DataItem("/pocket/audio/"+id,bad));Thread.sleep(200);check("S10",corrupt.dataClient.sent.isEmpty()&&AudioSync.store(corrupt).list().isEmpty(),"Checksum mismatch no ack");
  AudioTranscription.maybe(phone,AudioSync.store(phone).get(id),true);check("S11",!AudioTranscription.busy(id),"Even explicit request without key does not upload");
  check("S12",AudioTranscription.saveText(phone,AudioSync.store(phone).get(id),"Make a note that I want to make a fashion app")&&!AudioTranscription.saveText(phone,AudioSync.store(phone).get(id),"Another text")&&Notes.all(phone).length()==1&&Notes.get(phone,id).optString("category").equals("Ideas")&&Notes.get(phone,id).optString("source").equals("Watch"),"One immutable transcript per recording; source preserved");
  System.err.println("Audio transfer mocks: "+pass+" pass / "+fail+" fail");System.exit(fail==0?0:1);
 }
}
