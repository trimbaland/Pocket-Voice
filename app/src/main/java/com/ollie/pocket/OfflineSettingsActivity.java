package com.ollie.pocket;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

/** Phone-only, optional one-time language setup. */
public final class OfflineSettingsActivity extends Activity {
 private LinearLayout list;private boolean registered;
 private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){refresh();}};
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().setStatusBarColor(MainActivity.BG);getWindow().setNavigationBarColor(MainActivity.BG);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(MainActivity.BG);
  list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(20),dp(16),dp(20),dp(20));scroll.addView(list);setContentView(scroll);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(Notes.ACTION),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,new IntentFilter(Notes.ACTION));registered=true;refresh();
 }
 @Override protected void onResume(){super.onResume();refresh();}
 @Override protected void onDestroy(){if(registered)unregisterReceiver(receiver);super.onDestroy();}
 private TextView label(String t,int size,int color){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(9),0,dp(9));return v;}
 private Button button(String text,Runnable run){Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setMinHeight(dp(48));b.setOnClickListener(v->run.run());return b;}
 private void refresh(){
  if(list==null)return;list.removeAllViews();list.addView(label("Offline transcription",26,MainActivity.TEXT));
  if(!OfflineTranscription.supported(this)){list.addView(label("Use the phone build to install a speech language. The watch only captures and transfers audio.",15,MainActivity.MUTED));list.addView(button("Back",this::finish));return;}
  list.addView(label("Experimental free transcription. Download one language to transcribe your phone and watch recordings offline. No API key or audio upload. Review the words before Pocket files the note.",15,MainActivity.TEXT));
  list.addView(label("In early synthetic tests recognition was unreliable. English (Whisper) is a trial of a more accurate engine: it adds punctuation, but uses more memory and battery and can take several seconds per note. Allow 280 MB free while installing. English and Spanish are separate models; mixed-language recordings may be inaccurate. Optional cloud AI tidy-up is controlled separately.",13,MainActivity.MUTED));
  if(!OfflineTranscription.status().isEmpty())list.addView(label(OfflineTranscription.status(),14,MainActivity.MINT));
  if(OfflineTranscription.installing()){list.addView(button("Cancel download",OfflineTranscription::cancelDownload));}
  OfflineModelStore.Language selected=OfflineTranscription.selected(this);
  for(OfflineModelStore.Language lang:OfflineModelStore.Language.values()){
   if(!OfflineTranscription.offered(this,lang)){list.addView(label(lang.label+"\nThis phone’s processor is too old for this engine.",14,MainActivity.MUTED));continue;}
   boolean ready=OfflineTranscription.ready(this,lang),active=selected==lang&&OfflineTranscription.preferred(this);
   list.addView(label(lang.label+(active?" · selected":ready?" · installed":""),18,MainActivity.TEXT));
   if(!ready){Button install=button("Download & use "+lang.label+" · "+lang.megabytes()+" MB",()->new AlertDialog.Builder(this).setTitle("Download "+lang.label+"?").setMessage("Download the speech model from its official provider (about "+lang.megabytes()+" MB) and automatically transcribe pending and new recordings locally. No audio is uploaded by this engine. Use Wi-Fi if possible.").setPositiveButton("Download & use",(d,w)->OfflineTranscription.download(this,lang)).setNegativeButton("Cancel",null).show());install.setEnabled(!OfflineTranscription.installing()&&!OfflineTranscription.present(this,lang));list.addView(install);if(OfflineTranscription.present(this,lang)){list.addView(label("Incomplete or outdated model. Remove it before downloading again.",13,0xfff4cb87));Button clear=button("Remove incomplete "+lang.label,()->OfflineTranscription.remove(this,lang));clear.setEnabled(!OfflineTranscription.installing());list.addView(clear);}}
   else{
    Button enable=button(active?"Retry pending with "+lang.label:"Use "+lang.label+" offline",()->{try{OfflineTranscription.choose(this,lang,true);refresh();}catch(IOException e){Toast.makeText(this,"Could not activate language",Toast.LENGTH_LONG).show();}});enable.setEnabled(!OfflineTranscription.installing());list.addView(enable);
    Button remove=button("Remove "+lang.label+" model",()->new AlertDialog.Builder(this).setMessage("Remove this downloaded model? Recordings and transcripts are kept. If it was selected, automatic transcription stays offline and waits for a model rather than uploading audio.").setPositiveButton("Remove",(d,w)->OfflineTranscription.remove(this,lang)).setNegativeButton("Cancel",null).show());remove.setEnabled(!OfflineTranscription.installing());list.addView(remove);
   }
  }
  if(OfflineTranscription.preferred(this))list.addView(button("Turn off automatic offline transcription",()->{
   new AlertDialog.Builder(this).setMessage("Turn off offline automatic transcription? If you separately enabled automatic cloud audio transcription, that setting can then apply to pending recordings.").setPositiveButton("Turn off",(d,w)->{try{OfflineTranscription.disable(this);refresh();}catch(IOException e){Toast.makeText(this,"Could not save setting",Toast.LENGTH_LONG).show();}}).setNegativeButton("Cancel",null).show();
  }));
  list.addView(button("Back",this::finish));
 }
}
