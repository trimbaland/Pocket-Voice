package com.ollie.pocket;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One button. The microphone runs only while this screen is open. */
public final class RecorderActivity extends Screen {
 private final AtomicBoolean stop=new AtomicBoolean();
 private final Handler ui=new Handler(Looper.getMainLooper());
 private TextView title,status,timer,retry,dictate;private ImageView done;private ProgressBar meter;
 private volatile boolean recording=false;private boolean started=false,visible=false;
 @Override public void onCreate(Bundle b){
  // Android can rebuild this screen after the app was closed. That must never switch the microphone on.
  super.onCreate(b);started=b!=null;boolean watch=Notes.isWatch(this);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  LinearLayout root=col();root.setGravity(Gravity.CENTER);root.setPadding(dp(24),dp(10),dp(24),dp(10));root.setBackgroundColor(BG);
  title=t("",watch?15:20,TEXT,true);title.setGravity(Gravity.CENTER);root.addView(title);
  timer=t("0:00",watch?26:56,MINT,false);timer.setGravity(Gravity.CENTER);root.addView(timer);
  meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(100);meter.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);meter.setVisibility(View.INVISIBLE);root.addView(meter,new LinearLayout.LayoutParams(dp(watch?100:180),dp(16)));
  status=t("",watch?12:15,MUTED,false);status.setGravity(Gravity.CENTER);status.setMinLines(watch?1:2);status.setPadding(0,dp(watch?2:12),0,dp(watch?4:28));root.addView(status);
  int size=watch?56:96;done=icon(R.drawable.ic_stop,"Stop and save",BG,()->stop(true));done.setBackground(ripple(bg(MINT,size/2f)));int pad=dp(size*.28f);done.setPadding(pad,pad,pad,pad);root.addView(done,new LinearLayout.LayoutParams(dp(size),dp(size)));busy(false);
  retry=button("Record",BG,MINT,this::checkPermission);retry.setVisibility(View.GONE);root.addView(retry,new LinearLayout.LayoutParams(-2,-2));
  dictate=button("Dictate instead",MINT,BG,()->{home();});dictate.setVisibility(View.GONE);root.addView(dictate,new LinearLayout.LayoutParams(-2,-2));
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root);setContentView(scroll);
 }
 private void busy(boolean on){done.setEnabled(on);done.setVisibility(on?View.VISIBLE:View.GONE);}
 private void home(){startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();}
 @Override protected void onResume(){super.onResume();visible=true;if(!started){started=true;checkPermission();}else if(!recording&&!done.isEnabled()&&retry.getVisibility()==View.GONE){title.setText("Ready");status.setText("");retry.setText("Record");retry.setVisibility(View.VISIBLE);}}
 @Override protected void onPause(){visible=false;stop(false);super.onPause();}
 private void checkPermission(){
  if(!visible||recording)return;
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},73);return;}
  startRecording();
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==73){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){ui.post(()->{if(visible)startRecording();else status.setText("");});retry.setVisibility(View.VISIBLE);}else fail("Pocket needs the microphone to record. You can allow it in your phone’s settings.");}}
 private void startRecording(){
  if(recording||!visible)return;recording=true;stop.set(false);retry.setVisibility(View.GONE);dictate.setVisibility(View.GONE);busy(true);title.setText("Listening");status.setText("");timer.setText("0:00");meter.setProgress(0);meter.setVisibility(View.VISIBLE);
  new Thread(this::record,"pocket-mic").start();
 }
 private void stop(boolean user){if(recording){stop.set(true);done.setEnabled(false);if(user)status.setText("Saving…");}}
 private void record(){
  boolean full=false;AudioRecord mic=null;AudioStore.Draft draft=null;AudioStore.Clip clip=null;String error="";
  try{
   int min=AudioRecord.getMinBufferSize(AudioStore.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
   if(min<=0)throw new IOException("Microphone format unavailable");
   mic=new AudioRecord(MediaRecorder.AudioSource.MIC,AudioStore.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,8192));
   if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone unavailable");
   draft=AudioSync.store(this).begin();
   if(!stop.get()){
    mic.startRecording();if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Microphone unavailable");
    byte[] buffer=new byte[3200];long last=-1;int zero=0;boolean heard=false;
    while(!stop.get()&&draft.bytes()<AudioStore.MAX_BYTES){
     int n=mic.read(buffer,0,buffer.length);
     if(n<0)throw new IOException("Microphone interrupted");
     if(n==0){if(++zero>25)throw new IOException("No microphone data");Thread.sleep(20);continue;}zero=0;
     draft.append(buffer,n&~1);
     long sec=draft.bytes()/AudioStore.BYTES_PER_SECOND;
     int level=AudioSignal.level(buffer,n);heard|=level>=AudioSignal.QUIET_LEVEL;ui.post(()->meter.setProgress(level));
     if(sec!=last){last=sec;long left=AudioStore.MAX_SECONDS-sec;String hint=left<=15?left+" seconds left":!heard&&sec>=3?"Can’t hear anything. Is the microphone covered?":"";ui.post(()->{if(!stop.get()&&recording)status.setText(hint);});String text=String.format(java.util.Locale.ROOT,"%d:%02d",sec/60,sec%60);ui.post(()->timer.setText(text));}
    }
   }
   full=draft.bytes()>=AudioStore.MAX_BYTES;
  }catch(Exception e){error="Recording interrupted.";}
  finally{
   if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
   if(draft!=null)try{clip=draft.finish();}catch(Exception e){error="Could not finalise recording. Saved draft will be recovered if possible.";}
   recording=false;
  }
  if(clip!=null)AudioSync.process(getApplicationContext(),clip);
  final boolean limit=full;final AudioStore.Clip result=clip;final String message=error;
  ui.post(()->{
   if(isDestroyed()||isFinishing())return;meter.setVisibility(View.INVISIBLE);busy(false);
   if(result!=null){
    if(!message.isEmpty())toast("Recording was interrupted. The part before that is saved.");
    title.setText("Saved");status.setText("");retry.setVisibility(View.VISIBLE);retry.setText("Record another");
    // Do not whisk the user away mid-sentence: say that the limit cut them off, and offer to carry on.
    if(limit){title.setText("2-minute limit reached");status.setText("Everything so far is saved.");retry.setText("Keep recording");timer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);return;}
    if(visible)home();
   }else fail(message.isEmpty()?"No audio recorded. Try again.":message);
  });
 }
 private void fail(String msg){title.setText("Not recorded");status.setText(msg);busy(false);retry.setText("Try again");retry.setVisibility(View.VISIBLE);if(Notes.isWatch(this))dictate.setVisibility(View.VISIBLE);}
 @Override public void onBackPressed(){if(recording){stop(true);}else super.onBackPressed();}
}
