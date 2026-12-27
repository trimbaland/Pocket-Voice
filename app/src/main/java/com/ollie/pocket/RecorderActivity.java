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

/** One-tap foreground microphone, never recording silently in the background. */
public final class RecorderActivity extends Activity {
 private final AtomicBoolean stop=new AtomicBoolean();
 private final Handler ui=new Handler(Looper.getMainLooper());
 private TextView title,status,timer;private Button done,retry,dictate;private ProgressBar meter;
 private volatile boolean recording=false;private boolean started=false,visible=false;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  // Android can rebuild this screen after the app was closed. That must never switch the microphone on.
  super.onCreate(b);started=b!=null;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(MainActivity.BG);getWindow().setNavigationBarColor(MainActivity.BG);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER);root.setPadding(dp(20),dp(10),dp(20),dp(10));root.setBackgroundColor(MainActivity.BG);
  title=new TextView(this);title.setTextColor(MainActivity.TEXT);title.setTextSize(21);title.setGravity(Gravity.CENTER);title.setText("Voice note");root.addView(title);
  timer=new TextView(this);timer.setTextColor(MainActivity.MINT);timer.setTextSize(24);timer.setGravity(Gravity.CENTER);timer.setText("0:00");root.addView(timer);
  meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(100);meter.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);meter.setVisibility(View.INVISIBLE);root.addView(meter,new LinearLayout.LayoutParams(dp(150),dp(16)));
  status=new TextView(this);status.setTextColor(MainActivity.MUTED);status.setTextSize(13);status.setGravity(Gravity.CENTER);status.setText("Preparing microphone…");root.addView(status);
  done=new Button(this);done.setText("Stop & save");done.setEnabled(false);done.setOnClickListener(v->stop(true));root.addView(done);
  retry=new Button(this);retry.setText("Try recording");retry.setVisibility(View.GONE);retry.setOnClickListener(v->checkPermission());root.addView(retry);
  dictate=new Button(this);dictate.setText("Back to dictation");dictate.setVisibility(View.GONE);dictate.setOnClickListener(v->{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();});root.addView(dictate);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root);setContentView(scroll);
 }
 @Override protected void onResume(){super.onResume();visible=true;if(!started){started=true;checkPermission();}else if(!recording&&!done.isEnabled()&&retry.getVisibility()==View.GONE){title.setText("Ready");status.setText("Tap Record to begin.");retry.setText("Record");retry.setVisibility(View.VISIBLE);}}
 @Override protected void onPause(){visible=false;stop(false);super.onPause();}
 private void checkPermission(){
  if(!visible||recording)return;
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},73);return;}
  startRecording();
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==73){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){ui.post(()->{if(visible)startRecording();else status.setText("Tap Try recording to begin.");});retry.setVisibility(View.VISIBLE);}else fail("Microphone permission denied. Dictation is an alternative.");}}
 private void startRecording(){
  if(recording||!visible)return;recording=true;stop.set(false);retry.setVisibility(View.GONE);dictate.setVisibility(View.GONE);done.setEnabled(true);title.setText("Recording");status.setText("Speak, then tap Stop & save");timer.setText("0:00");meter.setProgress(0);meter.setVisibility(View.VISIBLE);
  new Thread(this::record,"pocket-mic").start();
 }
 private void stop(boolean user){if(recording){stop.set(true);done.setEnabled(false);if(user)status.setText("Saving recording…");}}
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
     if(sec!=last){last=sec;long left=AudioStore.MAX_SECONDS-sec;String hint=left<=15?left+" seconds left":!heard&&sec>=3?"Can’t hear anything. Is the microphone covered?":"Speak, then tap Stop & save";ui.post(()->{if(!stop.get()&&recording)status.setText(hint);});String text=String.format(java.util.Locale.ROOT,"%d:%02d",sec/60,sec%60);ui.post(()->timer.setText(text));}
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
   if(isDestroyed()||isFinishing())return;meter.setVisibility(View.INVISIBLE);done.setEnabled(false);
   if(result!=null){
    Toast.makeText(this,message.isEmpty()?"Recording saved":"Partial recording saved",Toast.LENGTH_SHORT).show();
    title.setText("Recording saved");status.setText(message.isEmpty()?"Saved locally. Open Recordings to listen.":message+" Partial audio saved.");retry.setVisibility(View.VISIBLE);retry.setText("Record another");
    // Do not whisk the user away mid-sentence: say that the limit cut them off, and offer to carry on.
    if(limit){title.setText("2-minute limit reached");status.setText("Everything so far is saved. Tap to carry on in a new recording.");retry.setText("Continue recording");timer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);return;}
    if(visible){startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();}
   }else fail(message.isEmpty()?"No audio recorded. Try again.":message);
  });
 }
 private void fail(String msg){title.setText("No recording saved");status.setText(msg);done.setEnabled(false);retry.setVisibility(View.VISIBLE);dictate.setVisibility(View.VISIBLE);}
 @Override public void onBackPressed(){if(recording){stop(true);}else super.onBackPressed();}
}
