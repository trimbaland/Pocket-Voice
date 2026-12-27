package com.ollie.pocket;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.app.*;
import android.content.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.*;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

/** Runs the real app on real Android. Emulator audio is not speech and proves nothing about a phone's microphone. */
@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class DeviceTest {
 private static final long WAIT=15000;
 private final Instrumentation in=InstrumentationRegistry.getInstrumentation();
 private final Context c=in.getTargetContext();
 private final UiDevice device=UiDevice.getInstance(in);

 @Before public void clean()throws Exception{
  device.executeShellCommand("pm grant com.ollie.pocket android.permission.RECORD_AUDIO");
  device.wakeUp();device.setOrientationNatural();
  Notes.prefs(c).edit().clear().commit();c.getSharedPreferences("pocket_draft",0).edit().clear().commit();
  for(AudioStore.Clip clip:AudioSync.store(c).list())AudioSync.store(c).delete(clip.id());
 }
 @After public void home()throws Exception{device.setOrientationNatural();device.pressHome();}
 private Activity open(Class<? extends Activity> type){return in.startActivitySync(new Intent(c,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));}
 private static BySelector text(String s){return By.text(Pattern.compile(Pattern.quote(s),Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE));}
 private static BySelector contains(String s){return By.text(Pattern.compile(".*"+Pattern.quote(s)+".*",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE|Pattern.DOTALL));}
 private UiObject2 see(BySelector s){UiObject2 o=device.wait(Until.findObject(s),WAIT);if(o==null){shot("failure");ByteArrayOutputStream d=new ByteArrayOutputStream();try{device.dumpWindowHierarchy(d);}catch(IOException ignored){}Matcher m=Pattern.compile("(?:text|content-desc)=\"([^\"]+)\"").matcher(d.toString());StringBuilder on=new StringBuilder();while(m.find())on.append(m.group(1)).append(" | ");report("Looking for "+s+" but the screen shows: "+on);}assertNotNull("Not on screen: "+s,o);return o;}
 private void report(String line){android.os.Bundle b=new android.os.Bundle();b.putString("stream","\n["+line+"]\n");in.sendStatus(0,b);}
 private void tap(String s){see(text(s)).click();}
 private void shot(String name){File d=c.getExternalFilesDir("shots");device.waitForIdle(1500);device.takeScreenshot(new File(d,name+".png"));}
 private static boolean until(long ms,BooleanSupplier t)throws Exception{long end=System.currentTimeMillis()+ms;while(System.currentTimeMillis()<end){if(t.getAsBoolean())return true;Thread.sleep(100);}return false;}
 private int clips(){try{return AudioSync.store(c).list().size();}catch(IOException e){return -1;}}

 @Test public void t1_typedDraftSurvivesRotationAndClosing()throws Exception{
  Activity a=open(MainActivity.class);see(text("Nothing here yet"));shot("1-empty");
  tap("Type / dictate");tap("Type a note");see(By.clazz("android.widget.EditText").focused(true)).setText("Remember to book the dentist");
  device.setOrientationLeft();device.waitForIdle();see(contains("book the dentist"));
  device.setOrientationNatural();device.waitForIdle();see(contains("book the dentist"));
  in.runOnMainSync(a::finish);device.waitForIdle();
  open(MainActivity.class);tap("Type / dictate");tap("Type a note");see(text("Continue your draft"));see(contains("book the dentist"));shot("2-draft");
  tap("Save");see(text("Book the dentist"));see(contains("1 saved note"));
  assertEquals("Personal",Notes.all(c).getJSONObject(0).getString("category"));shot("3-note");
 }

 @Test public void t2_recordingIsVisibleInTheInbox()throws Exception{
  open(MainActivity.class);see(By.desc("New voice note")).click();see(text("Recording"));Thread.sleep(4500);shot("4-recording");
  tap("Stop & save");see(contains("Voice note · "));see(text("Turn recordings into text"));assertEquals(1,clips());shot("5-recording-in-inbox");
  see(contains("Voice note · ")).click();see(text("Play recording"));shot("6-recording-actions");
 }

 @Test public void t3_rebuiltRecorderNeverTurnsTheMicrophoneOn()throws Exception{
  Activity a=open(RecorderActivity.class);see(text("Recording"));Thread.sleep(1500);
  in.runOnMainSync(a::recreate);assertTrue("Interrupted recording is saved",until(5000,()->clips()==1));
  see(text("Ready"));Thread.sleep(2500);
  File[] parts=new File(c.getFilesDir(),"recordings").listFiles((d,n)->n.endsWith(".part"));
  assertEquals("No new recording was started",0,parts.length);assertEquals(1,clips());
 }

 @Test public void t4_editDeleteRecoverErase()throws Exception{
  String id=Notes.newNote(c,"Call the plumer about the sink").getString("id");
  open(MainActivity.class);see(text("Call the plumer about the sink")).click();
  List<UiObject2> fields=device.wait(Until.findObjects(By.clazz("android.widget.EditText").hasAncestor(By.clazz("android.widget.ScrollView"))),WAIT);
  fields.get(fields.size()-1).setText("Call the plumber about the sink");shot("7-edit");tap("Save");
  assertTrue(until(5000,()->Notes.get(c,id).optString("corrected").contains("plumber")));
  assertEquals("Call the plumer about the sink",Notes.get(c,id).getString("original"));
  see(contains("plumber")).click();tap("Delete");see(contains("0 saved notes"));
  see(By.desc("Settings and backup")).click();shot("8-menu");tap("Recently deleted");tap("Call the plumer about the sink");tap("Restore");see(contains("1 saved note"));
  Notes.update(c,id,n->Notes.set(n,"deleted",true));
  see(By.desc("Settings and backup")).click();tap("Recently deleted");tap("Erase all…");tap("Erase");
  assertTrue(until(5000,()->Notes.get(c,id).optBoolean("erased")));assertFalse(Notes.prefs(c).getString("notes","").contains("sink"));
 }

 @Test public void t5_fullBackupRoundTrip()throws Exception{
  Notes.newNote(c,"Reunión con el equipo mañana");AudioStore.Draft d=AudioSync.store(c).begin();byte[] pcm=new byte[64000];new Random(4).nextBytes(pcm);d.append(pcm,pcm.length);AudioStore.Clip clip=d.finish();String sha=AudioStore.hash(clip);
  ByteArrayOutputStream out=new ByteArrayOutputStream();Backup.write(c,out);clean();assertEquals(0,clips());
  Backup.Restored r=Backup.restore(c,new ByteArrayInputStream(out.toByteArray()));
  assertEquals(1,r.notes().imported());assertEquals(1,r.recordings());assertEquals(0,r.failed());assertEquals(sha,AudioStore.hash(AudioSync.store(c).get(clip.id())));
  assertEquals("Reunión con el equipo mañana",Notes.all(c).getJSONObject(0).getString("original"));
 }

 @Test public void t6_largeInboxStaysResponsive()throws Exception{
  JSONArray many=new JSONArray();long now=System.currentTimeMillis();
  for(int i=0;i<2000;i++)many.put(Notes.make(UUID.randomUUID().toString(),"Thought number "+i+" about the garden and the long list of things to plant this spring","Phone",now-i*60000L));
  assertEquals(2000,Notes.merge(c,many));
  MainActivity a=(MainActivity)open(MainActivity.class);see(contains("2000 saved notes"));
  long[] ms=new long[2];int[] cards=new int[1];
  in.runOnMainSync(()->{long s=System.nanoTime();Notes.all(c);ms[1]=(System.nanoTime()-s)/1000000;s=System.nanoTime();a.refresh();ms[0]=(System.nanoTime()-s)/1000000;cards[0]=a.list.getChildCount();a.search.setText("number 1999");});
  see(text("1 saved note"));report("2000 notes: refresh "+ms[0]+" ms, of which reading storage "+ms[1]+" ms, "+cards[0]+" list rows");
  assertTrue("Only a page of cards is built",cards[0]<200);
 }

 @Test public void t7_twoMinuteLimitIsExplained()throws Exception{
  open(RecorderActivity.class);see(text("Recording"));assertNotNull(device.wait(Until.findObject(contains("seconds left")),125000));
  assertNotNull(device.wait(Until.findObject(text("2-minute limit reached")),40000));see(text("Continue recording"));shot("9-limit");assertEquals(1,clips());
 }

 /** Real engines, real models and the real WorkManager job. CI supplies the assets; skipped without them. */
 @Test public void t8_offlineSpeechVosk()throws Exception{speech(OfflineModelStore.Language.EN,"model.zip","speech.pcm","10-vosk");}
 @Test public void t8_offlineSpeechWhisper()throws Exception{
  assumeTrue(com.ollie.pocket.whisper.WhisperEngine.supported());
  String heard=speech(OfflineModelStore.Language.EN_WHISPER,"whisper.bin","human.pcm","11-whisper").toLowerCase(Locale.ROOT);
  // The same generated sentence Vosk gets in the test above.
  byte[] pcm=asset("speech.pcm");AudioStore.Draft d=AudioSync.store(c).begin();d.append(pcm,pcm.length&~1);
  report("Whisper on the sentence given to Vosk: "+OfflineEngine.transcribe(OfflineTranscription.models(c).dir(OfflineModelStore.Language.EN_WHISPER),d.finish(),()->false));
  assertTrue(heard,heard.contains("ask not what your country can do for you"));
 }
 private byte[] asset(String name)throws IOException{try(InputStream s=in.getContext().getAssets().open(name)){return s.readAllBytes();}}
 private String speech(OfflineModelStore.Language lang,String model,String audio,String shot)throws Exception{
  byte[] pcm;try{pcm=asset(audio);}catch(IOException e){assumeTrue("No speech assets",false);return "";}
  try(InputStream s=in.getContext().getAssets().open(model)){OfflineTranscription.models(c).install(lang,s,-1,null);}
  OfflineTranscription.choose(c,lang,true);
  AudioStore.Draft d=AudioSync.store(c).begin();d.append(pcm,pcm.length&~1);AudioStore.Clip clip=d.finish();open(MainActivity.class);long start=System.currentTimeMillis();AudioSync.process(c,clip);
  assertTrue("Transcribed by the scheduled job. "+TranscriptionQueue.status(c,clip.id()),until(180000,()->Notes.get(c,clip.id())!=null));
  JSONObject n=Notes.get(c,clip.id());report(lang.label+" took "+(System.currentTimeMillis()-start)+" ms for "+clip.seconds()+" s and heard: "+n.getString("original"));
  assertTrue("Machine text waits for review",n.getBoolean("transcript_review"));assertEquals("Inbox",n.getString("category"));see(contains("Review transcript"));shot(shot);return n.getString("original");
 }

 @Test public void t9_everyControlIsBigEnoughToTap()throws Exception{
  Notes.newNote(c,"Call the client tomorrow");Activity a=open(MainActivity.class);see(contains("1 saved note"));
  float dp=c.getResources().getDisplayMetrics().density;List<String> small=new ArrayList<>();
  in.runOnMainSync(()->walk(a.getWindow().getDecorView(),dp,small));
  assertTrue("Smaller than 48dp: "+small,small.isEmpty());
 }
 private static void walk(android.view.View v,float dp,List<String> small){
  if(v.isClickable()&&v.isShown()&&v.getHeight()>0&&v.getHeight()<48*dp-1)small.add(v.getClass().getSimpleName()+" "+(v instanceof android.widget.TextView t?t.getText():v.getContentDescription())+" "+Math.round(v.getHeight()/dp)+"dp");
  if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)walk(g.getChildAt(i),dp,small);
 }
}
