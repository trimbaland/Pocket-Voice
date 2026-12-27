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

 private void back(){see(By.desc("Back")).click();}
 private void menu(String item){see(By.desc("Menu")).click();tap(item);}

 @Test public void t1_writingSavesItself()throws Exception{
  Activity a=open(MainActivity.class);see(text("Tap the microphone and speak"));preview("empty",a);
  tap("Write a note");UiObject2 body=see(By.clazz("android.widget.EditText").focused(true));body.setText("Remember to book the dentist");
  device.setOrientationLeft();device.waitForIdle();see(contains("book the dentist"));device.setOrientationNatural();device.waitForIdle();see(contains("book the dentist"));
  back();see(text("Write a note"));see(text("Remember to book the dentist"));assertEquals(1,Notes.all(c).length());
  // As if the phone died mid-sentence.
  in.runOnMainSync(a::finish);NoteText.drafts(c).edit().putString("id",UUID.randomUUID().toString()).putString("title","").putString("text","Half a thou").commit();
  open(MainActivity.class);see(text("Half a thou"));assertEquals(2,Notes.all(c).length());
  tap("Write a note");see(By.clazz("android.widget.EditText").focused(true));back();see(text("Write a note"));assertEquals("Empty notes are not kept",2,Notes.all(c).length());
 }

 @Test public void t2_speakAndSeeIt()throws Exception{
  open(MainActivity.class);see(By.desc("Record a voice note")).click();see(text("Listening"));Thread.sleep(3500);
  see(By.desc("Stop and save")).click();see(text("Voice note"));see(text("Turn speech into text"));assertEquals(1,clips());
  see(text("Voice note")).click();see(By.desc("Play recording")).click();see(By.desc("Pause"));see(By.desc("Delete")).click();
  see(text("Note deleted"));tap("Undo");see(text("Voice note"));assertEquals(1,clips());
 }

 @Test public void t3_rebuiltRecorderNeverTurnsTheMicrophoneOn()throws Exception{
  Activity a=open(RecorderActivity.class);see(text("Listening"));Thread.sleep(1500);
  in.runOnMainSync(a::recreate);assertTrue("Interrupted recording is saved",until(5000,()->clips()==1));
  see(text("Ready"));Thread.sleep(2500);
  File[] parts=new File(c.getFilesDir(),"recordings").listFiles((d,n)->n.endsWith(".part"));
  assertEquals("No new recording was started",0,parts.length);assertEquals(1,clips());
 }

 @Test public void t4_editDeleteUndoAndDeleteForever()throws Exception{
  String id=Notes.newNote(c,"Call the plumer about the sink").getString("id"),other=Notes.newNote(c,"Another thought").getString("id");
  open(MainActivity.class);see(text("Call the plumer about the sink")).click();see(By.clazz("android.widget.EditText").text(Pattern.compile(".*plumer.*"))).setText("Call the plumber about the sink");back();
  see(text("Call the plumber about the sink"));assertEquals("Call the plumer about the sink",Notes.get(c,id).getString("original"));
  see(contains("plumber")).click();see(By.desc("Delete")).click();see(text("Note deleted"));tap("Undo");see(contains("plumber"));
  // Press and hold two notes, delete both.
  see(contains("plumber")).longClick();see(text("1"));tap("Another thought");see(text("2"));see(By.desc("Delete")).click();see(text("2 notes deleted"));
  menu("Deleted");see(text("Another thought")).click();tap("Restore");assertTrue(until(5000,()->!Notes.get(c,other).optBoolean("deleted")));
  see(contains("plumber")).click();tap("Delete forever");see(text("Delete forever?"));tap("Delete forever");
  assertTrue(until(5000,()->Notes.get(c,id).optBoolean("erased")));assertFalse(Notes.prefs(c).getString("notes","").contains("sink"));
  see(text("Nothing deleted"));back();see(text("Another thought"));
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
  MainActivity a=(MainActivity)open(MainActivity.class);see(contains("Thought number 0 "));
  long[] ms=new long[2];int[] cards=new int[1];
  in.runOnMainSync(()->{long s=System.nanoTime();Notes.all(c);ms[1]=(System.nanoTime()-s)/1000000;s=System.nanoTime();a.refresh();ms[0]=(System.nanoTime()-s)/1000000;android.view.ViewGroup g=(android.view.ViewGroup)a.list.getChildAt(0);for(int i=0;i<g.getChildCount();i++)cards[0]+=((android.view.ViewGroup)g.getChildAt(i)).getChildCount();a.search.setText("number 1999");});
  see(contains("Thought number 1999 "));report("2000 notes: refresh "+ms[0]+" ms, of which reading storage "+ms[1]+" ms, "+cards[0]+" cards");
  assertEquals("Only a page of cards is built",60,cards[0]);
 }

 @Test public void t7_twoMinuteLimitIsExplained()throws Exception{
  open(RecorderActivity.class);see(text("Listening"));assertNotNull(device.wait(Until.findObject(contains("seconds left")),125000));
  assertNotNull(device.wait(Until.findObject(text("2-minute limit reached")),40000));see(text("Keep recording"));shot("9-limit");assertEquals(1,clips());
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
  assertTrue("Machine text stays marked as unchecked",n.getBoolean("transcript_review"));assertEquals("Not filed without a person","Inbox",n.getString("category"));see(text(n.getString("original")));shot(shot);return n.getString("original");
 }

 @Test public void t9_everyScreenFitsAndIsTappable()throws Exception{
  long now=System.currentTimeMillis();String[] sample={"Ask Sam about the train times for Friday","Gift idea: a proper umbrella","Dentist said to come back in six months. Bring the old X-rays and ask about the night guard, and whether the insurance form can be sent by email this time","Tomatoes, basil, olive oil, bread","The new shelf needs 6 mm screws"};
  JSONArray a=new JSONArray();for(int i=0;i<sample.length;i++)a.put(Notes.make(UUID.randomUUID().toString(),sample[i],"Phone",now-i*3600000L-60000));Notes.set(a.getJSONObject(3),"title","Shopping");Notes.set(a.getJSONObject(3),"titled",true);Notes.merge(c,a);
  AudioStore.Draft d=AudioSync.store(c).begin();d.append(new byte[384000],384000);AudioStore.Clip clip=d.finish();
  AudioTranscription.saveText(c,clip,"Move the plants off the balcony before the wind gets up tonight","On-device",true);
  AudioStore.Draft e=AudioSync.store(c).begin();e.append(new byte[256000],256000);e.finish();
  List<String> small=new ArrayList<>();
  MainActivity home=(MainActivity)open(MainActivity.class);see(contains("Move the plants"));check("home",home,small);
  see(contains("Gift idea")).longClick();see(text("1"));check("selected",home,small);see(By.desc("Cancel selection")).click();
  check("note",in.startActivitySync(new Intent(c,NoteActivity.class).putExtra("id",clip.id()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)),small);
  Activity settings=open(SettingsActivity.class);see(text("Back up"));check("settings",settings,small);tap("Advanced");see(text("Web inbox"));check("advanced",settings,small);
  Activity speech=open(OfflineSettingsActivity.class);see(text("English"));check("speech",speech,small);
  Activity recorder=open(RecorderActivity.class);see(text("Listening"));Thread.sleep(1500);check("recorder",recorder,small);see(By.desc("Stop and save")).click();
  assertTrue("Smaller than 48dp: "+small,small.isEmpty());
 }
 private void check(String name,Activity a,List<String> small)throws Exception{device.waitForIdle(1500);float dp=c.getResources().getDisplayMetrics().density;in.runOnMainSync(()->walk(a.getWindow().getDecorView(),dp,small));preview(name,a);shot(name);}
 /** Fictional sample screens written to the test log as geometry, so layout can be reviewed from the log alone. */
 private void preview(String name,Activity a)throws Exception{
  JSONArray out=new JSONArray();float dp=c.getResources().getDisplayMetrics().density;
  in.runOnMainSync(()->{try{describe(a.getWindow().getDecorView(),dp,out);}catch(JSONException e){throw new IllegalStateException(e);}});report("PREVIEW "+name+" "+out);
 }
 private static void describe(android.view.View v,float dp,JSONArray out)throws JSONException{
  if(!v.isShown()||v.getWidth()==0||v.getHeight()==0)return;int[] at=new int[2];v.getLocationOnScreen(at);android.graphics.Rect clip=new android.graphics.Rect();if(!v.getGlobalVisibleRect(clip))return;
  android.graphics.drawable.Drawable b=v.getBackground();if(b instanceof android.graphics.drawable.LayerDrawable l&&l.getNumberOfLayers()>0)b=l.getDrawable(0);
  JSONObject o=new JSONObject().put("b",new JSONArray(new int[]{Math.round(at[0]/dp),Math.round(at[1]/dp),Math.round(v.getWidth()/dp),Math.round(v.getHeight()/dp)}));boolean show=false;
  if(b instanceof android.graphics.drawable.GradientDrawable g&&g.getColor()!=null){o.put("bg",String.format("%08x",g.getColor().getDefaultColor())).put("r",Math.round(g.getCornerRadius()/dp));show=true;}
  if(v.isSelected())o.put("sel",true);
  if(v instanceof android.widget.TextView t){CharSequence s=t.getText().length()>0?t.getText():t.getHint();if(s!=null&&s.length()>0){android.text.Layout w=t.getLayout();StringBuilder lines=new StringBuilder();if(w!=null&&t.getText().length()>0)for(int i=0;i<Math.min(w.getLineCount(),t.getMaxLines());i++)lines.append(i>0?"\n":"").append(w.getText().subSequence(w.getLineStart(i),w.getLineVisibleEnd(i)));else lines.append(s);
    o.put("t",lines).put("s",Math.round(t.getTextSize()/dp)).put("c",String.format("%08x",t.getText().length()>0?t.getCurrentTextColor():t.getCurrentHintTextColor())).put("g",t.getGravity()).put("p",new JSONArray(new int[]{Math.round(t.getTotalPaddingLeft()/dp),Math.round(t.getTotalPaddingTop()/dp)})).put("w",t.getTypeface()!=null&&t.getTypeface().getWeight()>=500);show=true;}}
  else if(v instanceof android.widget.ImageView){o.put("i",String.valueOf(v.getContentDescription()));show=true;}
  if(show)out.put(o);
  if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)describe(g.getChildAt(i),dp,out);
 }
 private static void walk(android.view.View v,float dp,List<String> small){
  if(v.isClickable()&&v.isShown()&&v.getHeight()>0&&v.getHeight()<48*dp-1)small.add(v.getClass().getSimpleName()+" "+(v instanceof android.widget.TextView t?t.getText():v.getContentDescription())+" "+Math.round(v.getHeight()/dp)+"dp");
  if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)walk(g.getChildAt(i),dp,small);
 }
}
