package com.ollie.pocket;

import android.app.*;
import android.media.MediaPlayer;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Watch only: recordings kept on the watch. On the phone, recordings live inside their notes. */
public final class AudioReviewActivity extends Screen {
 private LinearLayout list;private MediaPlayer player;private File playing;
 @Override public void onCreate(Bundle b){
  super.onCreate(b);LinearLayout base=col();base.setPadding(dp(20),dp(10),dp(20),dp(24));TextView h=t("Recordings",19,TEXT,true);h.setGravity(Gravity.CENTER);h.setPadding(0,dp(8),0,dp(8));base.addView(h);list=col();base.addView(list);
  ScrollView s=new ScrollView(this);s.setBackgroundColor(BG);s.addView(base);setContentView(s);
 }
 @Override protected void onResume(){super.onResume();changed();}
 @Override protected void onPause(){stop();super.onPause();}
 private void add(String s,Runnable run){list.addView(button(s,TEXT,PANEL,run));gap(list,6);}
 @Override void changed(){
  if(list==null)return;list.removeAllViews();
  try{
   AudioStore.Scan scan=AudioSync.store(this).scan();if(scan.damaged()>0)list.addView(t(scan.damaged()+" damaged file(s) kept for recovery",13,AMBER,false));
   String error=Notes.prefs(this).getString("audio_store_error","");if(!error.isEmpty())list.addView(t(error,12,AMBER,false));
   if(scan.clips().isEmpty())list.addView(t("No recordings",14,MUTED,false));
   for(AudioStore.Clip c:scan.clips())add(new SimpleDateFormat("d MMM · HH:mm",Locale.UK).format(new Date(c.created()))+" · "+duration(c)+"\n"+(AudioSync.delivered(this,c.id())?"On phone":"Waiting for phone"),()->details(c));
   if(!scan.clips().isEmpty())add("Send all again",()->new AlertDialog.Builder(this).setMessage("Send every recording to the phone again? Matching ones are not duplicated.").setPositiveButton("Send",(d,w)->AudioSync.retry(this,true)).setNegativeButton("Cancel",null).show());
  }catch(Exception e){list.addView(t("Could not read recordings. Nothing was deleted.",14,AMBER,false));}
  add("Back",this::finish);
 }
 private void details(AudioStore.Clip c){
  boolean sent=AudioSync.delivered(this,c.id());ArrayList<String> a=new ArrayList<>(List.of("Play","Delete"));if(!sent)a.add(1,"Send to phone");
  new AlertDialog.Builder(this).setItems(a.toArray(new String[0]),(d,i)->{switch(a.get(i)){
   case "Play"->play(c);case "Send to phone"->AudioSync.send(this,c);
   default->new AlertDialog.Builder(this).setMessage(sent?"Delete the watch copy? The phone keeps its own.":"This has not reached your phone yet. Deleting it loses the recording.").setPositiveButton("Delete",(x,y)->{try{AudioSync.delete(this,c.id());changed();}catch(Exception e){toast("Could not delete");}}).setNegativeButton("Cancel",null).show();
  }}).show();
 }
 private void play(AudioStore.Clip c){
  try{stop();playing=File.createTempFile("pocket-play-",".wav",getCacheDir());try(OutputStream out=new FileOutputStream(playing)){AudioStore.wav(c,out);}
   player=new MediaPlayer();player.setDataSource(playing.getAbsolutePath());AlertDialog d=new AlertDialog.Builder(this).setMessage("Playing").setPositiveButton("Stop",null).create();d.setOnDismissListener(x->stop());player.setOnCompletionListener(p->d.dismiss());player.prepare();player.start();d.show();
  }catch(Exception e){stop();toast("Cannot play recording");}
 }
 private void stop(){if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}if(playing!=null){playing.delete();playing=null;}}
}
