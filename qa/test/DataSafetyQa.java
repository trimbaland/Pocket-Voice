package com.ollie.pocket;

import android.content.Context;
import com.google.android.gms.wearable.*;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.*;
import org.json.*;

/** 1.7 regressions: receipt replay cost, deletion that sticks, erase, full backup, search and editing. */
public class DataSafetyQa {
 static int pass,fail;
 static void check(String id,boolean ok,String desc){System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+desc);if(ok)pass++;else fail++;}
 static boolean until(BooleanSupplier t)throws Exception{for(int i=0;i<300;i++){if(t.getAsBoolean())return true;Thread.sleep(10);}return false;}
 static AudioStore.Clip clip(Context c,int seed)throws Exception{byte[] b=new byte[32000];new Random(seed).nextBytes(b);AudioStore.Draft d=AudioSync.store(c).begin();d.append(b,b.length);return d.finish();}
 static byte[] backup(Context c)throws Exception{ByteArrayOutputStream o=new ByteArrayOutputStream();Backup.write(c,o);return o.toByteArray();}
 static Backup.Restored restore(Context c,byte[] b)throws Exception{return Backup.restore(c,new ByteArrayInputStream(b));}
 static boolean rejects(byte[] b){try{restore(new Context(),b);return false;}catch(IOException e){return true;}catch(Exception e){return false;}}
 public static void main(String[] args)throws Exception{
  System.out.println("id\tresult\tcase");
  // Receipt replay
  Context watch=new Context(true),phone=new Context();
  for(int i=0;i<50;i++){Notes.newNote(watch,"Thought "+i);NoteListener.accept(phone,watch.dataClient.sent.get(i));}
  watch.dataClient.pending.addAll(phone.dataClient.sent);NoteListener.reconcile(watch);
  JSONArray after=Notes.all(watch);int delivered=0;for(int i=0;i<after.length();i++)if("Delivered".equals(after.getJSONObject(i).optString("sync")))delivered++;
  check("D01",delivered==50,"First pass marks every note delivered");
  int commits=watch.commits,redraws=watch.broadcasts;NoteListener.reconcile(watch);
  check("D02",watch.commits==commits&&watch.broadcasts==redraws,"Reopening the watch app rewrites nothing for delivered notes");
  check("D03",watch.dataClient.deletes.stream().anyMatch(s->s.contains("/pocket/ack/")),"Processed receipts are removed from the data layer");
  // Audio receipt replay and deletion
  AudioStore.Clip clip=clip(watch,1);int n=watch.dataClient.sent.size(),p=phone.dataClient.sent.size();AudioSync.send(watch,clip);until(()->watch.dataClient.sent.size()>n);DataItem audio=watch.dataClient.sent.get(n);
  NoteListener.accept(phone,audio);until(()->phone.dataClient.sent.size()>p);DataItem ack=phone.dataClient.sent.get(p);
  AudioSync.delete(phone,clip.id());int q=phone.dataClient.sent.size();NoteListener.accept(phone,audio);
  check("D04",until(()->phone.dataClient.sent.size()>q)&&AudioSync.store(phone).get(clip.id())==null,"Recording deleted on the phone stays deleted, and is acknowledged");
  NoteListener.accept(watch,ack);until(()->AudioSync.delivered(watch,clip.id()));Thread.sleep(100);
  int b=watch.broadcasts,c=watch.commits;NoteListener.accept(watch,ack);Thread.sleep(150);
  check("D05",watch.broadcasts==b&&watch.commits==c,"Replayed audio receipt does no work");
  int m=watch.dataClient.sent.size();AudioSync.retry(watch,true);until(()->watch.dataClient.sent.size()>m);NoteListener.accept(phone,watch.dataClient.sent.get(m));
  check("D06",until(()->{try{return AudioSync.store(phone).get(clip.id())!=null;}catch(IOException e){return false;}}),"An explicit restore from the watch still brings it back");
  // Trash and erase
  Context c1=new Context();JSONObject secret=Notes.newNote(c1,"Private thought about a surprise");String id=secret.getString("id");
  check("D07",Notes.erase(c1,List.of(id))==0&&Notes.get(c1,id).getString("original").contains("surprise"),"A note that is not deleted cannot be erased");
  byte[] old=backup(c1);
  Notes.update(c1,id,x->Notes.set(x,"deleted",true));
  check("D08",Notes.trash(c1).size()==1,"Deleted note is listed for recovery");
  Notes.update(c1,id,x->Notes.set(x,"deleted",false));
  check("D09",Notes.trash(c1).isEmpty()&&Notes.get(c1,id).getString("original").equals("Private thought about a surprise"),"Restore returns the exact original");
  Notes.update(c1,id,x->Notes.set(x,"deleted",true));Notes.erase(c1,List.of(id));
  check("D10",!c1.storage.get("notes").contains("surprise")&&Notes.trash(c1).isEmpty(),"Erase removes the text from storage");
  check("D11",!new String(Backup.json(c1,null),"UTF-8").contains(id),"Erased notes are not exported");
  Backup.Restored replay=restore(c1,old);
  check("D12",replay.notes().imported()==0&&!c1.storage.get("notes").contains("surprise"),"An old backup cannot bring an erased note back");
  DataMap late=new DataMap();late.putString("id",id);late.putString("original","Private thought about a surprise");late.putLong("created",1);late.putString("attempt","x");NoteListener.accept(c1,new DataItem("/pocket/note/"+id,late));
  check("D13",!c1.storage.get("notes").contains("surprise"),"A late watch delivery cannot bring an erased note back");
  // Full backup
  Context from=new Context(),to=new Context();JSONObject text=Notes.newNote(from,"Reunión con el equipo");AudioStore.Clip one=clip(from,2),two=clip(from,3);from.storage.put("audio_source_"+two.id(),"Watch");one.file().setLastModified(1700000000000L);
  byte[] zip=backup(from);Backup.Restored r=restore(to,zip);
  check("D14",r.notes().imported()==1&&r.recordings()==2&&r.failed()==0&&AudioStore.hash(AudioSync.store(to).get(two.id())).equals(AudioStore.hash(two)),"Notes and recordings survive a full round trip byte for byte");
  check("D15",AudioSync.store(to).get(one.id()).created()==1700000000000L&&to.storage.get("audio_source_"+two.id()).equals("Watch")&&Notes.get(to,text.getString("id")).getString("original").equals("Reunión con el equipo"),"Dates, source and accents are preserved");
  Backup.Restored again=restore(to,zip);check("D16",again.recordings()==0&&again.existing()==2&&again.failed()==0&&Notes.all(to).length()==1,"Restoring twice changes nothing");
  Context cut=new Context();Backup.Restored partial=restore(cut,Arrays.copyOf(zip,zip.length*2/3));
  check("D17",partial.notes().imported()==1&&partial.failed()>0&&AudioSync.store(cut).scan().damaged()==0,"A truncated backup still restores notes and reports missing audio");
  ByteArrayOutputStream evil=new ByteArrayOutputStream();try(ZipInputStream zi=new ZipInputStream(new ByteArrayInputStream(zip));ZipOutputStream zo=new ZipOutputStream(evil)){ZipEntry e;while((e=zi.getNextEntry())!=null){byte[] x=zi.readAllBytes();if(e.getName().contains(one.id()))x[100]^=1;zo.putNextEntry(new ZipEntry(e.getName()));zo.write(x);zo.closeEntry();}zo.putNextEntry(new ZipEntry("audio/../../escape.wav"));zo.write(1);zo.closeEntry();}
  Context tampered=new Context();Backup.Restored t=restore(tampered,evil.toByteArray());
  check("D18",t.recordings()==1&&t.failed()==1&&AudioSync.store(tampered).get(one.id())==null,"An altered recording is refused; the others are kept; stray paths ignored");
  check("D19",rejects("hello".getBytes())&&rejects("{}".getBytes())&&rejects(new byte[0]),"Files that are not backups are refused");
  Context legacy=new Context();byte[] v1=new JSONObject().put("version",1).put("notes",Notes.all(from)).toString(2).getBytes("UTF-8");
  check("D20",restore(legacy,v1).notes().imported()==1,"Earlier JSON exports still restore");
  JSONArray many=new JSONArray();for(int i=0;i<500;i++)many.put(Notes.make(UUID.randomUUID().toString(),"word ".repeat(2300),"Phone",System.currentTimeMillis()));
  Context big=new Context(),bigTo=new Context();Notes.mergeDetailed(big,many);byte[] large=Backup.json(big,null);
  check("D21",large.length>5_000_000&&restore(bigTo,large).notes().imported()==500,"Exports above the old 5 MB limit can be restored ("+large.length/1000000+" MB)");
  // Erased means the audio too
  Context gone=new Context();AudioStore.Clip said=clip(gone,9);AudioTranscription.saveText(gone,said,"Something private");byte[] before=backup(gone);
  Notes.update(gone,said.id(),x->Notes.set(x,"deleted",true));AudioSync.delete(gone,said.id());Notes.erase(gone,List.of(said.id()));
  Backup.Restored none=restore(gone,before);check("D26",AudioSync.store(gone).get(said.id())==null&&none.recordings()==0&&none.failed()==0,"An old backup cannot bring back the audio of an erased note");
  Context w2=new Context(true);AudioStore.Clip wc=clip(w2,10);AudioSync.send(w2,wc);until(()->w2.dataClient.sent.size()==1);
  Notes.put(gone,new JSONObject().put("id",wc.id()).put("original","").put("title","").put("deleted",true).put("erased",true));int g=gone.dataClient.sent.size();NoteListener.accept(gone,w2.dataClient.sent.get(0));
  check("D27",gone.dataClient.sent.size()==g+1&&AudioSync.store(gone).get(wc.id())==null,"A watch resend cannot bring back the audio of an erased note");
  // Search and editing
  String hay=NoteSearch.haystack(text);
  check("D22",NoteSearch.matches(hay,"reunion")&&NoteSearch.matches(hay,"EQUIPO reunión")&&!NoteSearch.matches(hay,"equipo dentista")&&NoteSearch.matches(hay,"  "),"Search ignores accents, case and word order");
  Notes.update(from,text.getString("id"),x->TranscriptReview.correct(x,"Reunión con el equipo mañana"));JSONObject fixed=Notes.get(from,text.getString("id"));
  check("D23",TranscriptReview.effective(fixed).endsWith("mañana")&&fixed.getString("original").equals("Reunión con el equipo"),"Editing text keeps the original");
  Notes.update(from,text.getString("id"),x->TranscriptReview.correct(x,"Reunión con el equipo"));check("D24",Notes.get(from,text.getString("id")).getString("corrected").isEmpty(),"Editing back to the original clears the correction");
  // Whisper model install and selection
  Context wp=new Context();OfflineModelStore ms=OfflineTranscription.models(wp);var wl=OfflineModelStore.Language.EN_WHISPER;boolean refused=false;
  try{ms.install(wl,new ByteArrayInputStream(new byte[1000]),1000,null);}catch(IOException e){refused=true;}
  check("D28",refused&&!ms.ready(wl)&&!ms.dir(wl).exists(),"A model file with the wrong contents is never installed");
  File wd=ms.dir(wl);wd.mkdirs();java.nio.file.Files.write(new File(wd,"model.bin").toPath(),new byte[]{1});java.nio.file.Files.write(new File(wd,".pocket-ready").toPath(),wl.sha.getBytes());
  boolean on=OfflineTranscription.ready(wp,wl);OfflineEngine.whisper=false;boolean off=OfflineTranscription.ready(wp,wl);OfflineEngine.whisper=true;
  check("D29",on&&!off&&wl.url().startsWith("https://"),"Whisper is unavailable on processors that cannot run it");
  // Notes that save themselves
  Context k=new Context();String kid=UUID.randomUUID().toString();
  NoteText.draft(k,kid,"","Remember to buy milk");NoteText.recover(k);NoteText.recover(k);JSONObject kn=Notes.get(k,kid);
  check("D30",Notes.all(k).length()==1&&NoteText.body(kn).equals("Remember to buy milk")&&NoteText.title(kn).isEmpty()&&NoteText.drafts(k).getString("text","").isEmpty(),"Typing interrupted by a crash becomes a note once, without an invented title");
  int kc=k.commits;String was=kn.toString();NoteText.save(k,kid,"","Remember to buy milk");
  check("D31",k.commits==kc&&Notes.get(k,kid).toString().equals(was),"Opening and closing a note changes nothing");
  NoteText.save(k,kid,"Shopping","Remember to buy milk and eggs");kn=Notes.get(k,kid);
  check("D32",NoteText.title(kn).equals("Shopping")&&NoteText.body(kn).endsWith("eggs")&&kn.getString("original").equals("Remember to buy milk"),"Edits save with the chosen title; first wording kept");
  NoteText.save(k,kid,"","Remember to buy milk and eggs");check("D33",NoteText.title(Notes.get(k,kid)).isEmpty()&&!Notes.get(k,kid).getString("title").isEmpty(),"Clearing the title is respected");
  NoteText.save(k,kid,"","  ");check("D34",Notes.get(k,kid).getBoolean("deleted")&&NoteText.body(Notes.get(k,kid)).endsWith("eggs"),"Emptying a note moves it to Deleted with its text recoverable");
  String blank=UUID.randomUUID().toString();NoteText.save(k,blank,"","");check("D35",Notes.get(k,blank)==null,"An empty new note is not kept");
  // One item: audio and text together
  Context v=new Context();AudioStore.Clip vc=clip(v,20);String vid=vc.id();
  Items.delete(v,vid,true);boolean gone1=Items.all(v).get(0).deleted();boolean kept=AudioSync.store(v).get(vid)!=null;
  Backup.Restored vr=restore(new Context(),backup(v));Context vto=new Context();restore(vto,backup(v));
  check("D36",gone1&&kept&&vr.recordings()==1&&Items.all(vto).get(0).deleted(),"A deleted recording is recoverable and stays deleted through a backup");
  AudioTranscription.saveText(v,vc,"late words","On-device",true);
  check("D37",Items.all(v).size()==1&&Items.all(v).get(0).deleted(),"Text arriving after deletion does not bring the note back");
  Items.delete(v,vid,false);check("D38",!Items.all(v).get(0).deleted()&&!Items.hidden(v,vid)&&Items.all(v).get(0).clip()!=null,"Undo returns the text and the recording together");
  NoteText.save(v,vid,"","Late words, corrected");JSONObject vn=Notes.get(v,vid);
  check("D39",!vn.getBoolean("transcript_review")&&vn.getString("original").equals("late words")&&NoteText.body(vn).equals("Late words, corrected"),"Correcting a transcript needs no separate confirmation step");
  NoteText.save(v,vid,"","");check("D40",!Notes.get(v,vid).getBoolean("deleted"),"Clearing the words of a voice note never deletes its recording");
  Items.delete(v,vid,true);Items.erase(v,List.of(vid));check("D41",Items.all(v).isEmpty()&&AudioSync.store(v).get(vid)==null&&!v.storage.get("notes").contains("ate words"),"Delete forever removes the words and the audio");
  // Meter
  byte[] loud=new byte[3200],dc=new byte[3200];for(int i=0;i<1600;i++){short s=(short)(4000*Math.sin(i*.09));loud[2*i]=(byte)s;loud[2*i+1]=(byte)(s>>8);dc[2*i+1]=20;}
  check("D25",AudioSignal.level(new byte[3200],3200)==0&&AudioSignal.level(dc,3200)==0&&AudioSignal.level(loud,3200)>70,"Level meter separates speech from silence and a stuck microphone");
  System.err.println("Data safety QA: "+pass+" pass / "+fail+" fail");System.exit(fail==0?0:1);
 }
}
