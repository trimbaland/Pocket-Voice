package com.ollie.pocket;

import android.app.*;
import android.os.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;

/** Pick the language you speak. Everything else follows from that. */
public final class OfflineSettingsActivity extends Screen {
 private LinearLayout list;
 @Override public void onCreate(Bundle b){super.onCreate(b);list=page("Speech to text");changed();}
 @Override protected void onResume(){super.onResume();changed();}
 @Override void changed(){
  if(list==null)return;list.removeAllViews();
  if(!OfflineTranscription.supported(this)){list.addView(option("Set this up on your phone","The watch only records and sends.",null));return;}
  TextView intro=t("Which language do you speak in your notes? Your voice stays on this phone.",15,MUTED,false);intro.setPadding(dp(20),dp(4),dp(20),dp(12));list.addView(intro);
  OfflineModelStore.Language selected=OfflineTranscription.selected(this);boolean on=OfflineTranscription.preferred(this);
  for(OfflineModelStore.Language lang:OfflineModelStore.Language.values()){
   boolean ready=OfflineTranscription.ready(this,lang),present=OfflineTranscription.present(this,lang);if(!OfflineTranscription.offered(this,lang))continue;
   // The older English engine appears only where the better one cannot run, or if already installed.
   if(lang==OfflineModelStore.Language.EN&&!present&&OfflineTranscription.offered(this,OfflineModelStore.Language.EN_WHISPER))continue;
   choice(lang.label,on&&selected==lang,ready?"Ready":present?"Download did not finish. Tap to clear it.":lang.megabytes()+" MB download",()->pick(lang,ready,present));
  }
  choice("Off",!on,"Keep recordings without text",()->{if(OfflineTranscription.preferred(this))off();});
  if(!OfflineTranscription.status().isEmpty()){TextView s=t(OfflineTranscription.status(),15,MINT,false);s.setPadding(dp(20),dp(16),dp(20),dp(8));list.addView(s);}
  if(OfflineTranscription.installing()){list.addView(option("Cancel download","",OfflineTranscription::cancelDownload));return;}
  List<OfflineModelStore.Language> installed=new ArrayList<>();for(OfflineModelStore.Language l:OfflineModelStore.Language.values())if(OfflineTranscription.ready(this,l))installed.add(l);
  if(!installed.isEmpty())list.addView(option("Remove a download","Free up space",()->{String[] names=new String[installed.size()];for(int i=0;i<names.length;i++)names[i]=installed.get(i).label;new AlertDialog.Builder(this).setTitle("Remove a download").setItems(names,(d,i)->OfflineTranscription.remove(this,installed.get(i))).setNegativeButton("Cancel",null).show();}));
 }
 private void choice(String name,boolean chosen,String detail,Runnable run){
  LinearLayout l=option(name,detail,null),r=row();r.addView(l,fill());RadioButton b=new RadioButton(this);b.setChecked(chosen);b.setClickable(false);b.setFocusable(false);b.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);r.addView(b);r.setPadding(0,0,dp(16),0);
  r.setBackground(ripple(bg(0,0)));r.setFocusable(true);r.setSelected(chosen);r.setContentDescription(name+", "+detail+(chosen?", selected":""));r.setOnClickListener(v->run.run());list.addView(r);
 }
 private void pick(OfflineModelStore.Language lang,boolean ready,boolean present){
  if(OfflineTranscription.installing()){toast("Wait for the current download to finish, or cancel it.");return;}
  if(ready){try{OfflineTranscription.choose(this,lang,true);}catch(IOException e){toast("Could not switch language. Please try again.");}changed();return;}
  if(present){OfflineTranscription.remove(this,lang);return;}
  ask("Download "+lang.label+"?","About "+lang.megabytes()+" MB, best on Wi-Fi. Voice notes you already recorded will be turned into text too.").setPositiveButton("Download",(d,w)->{OfflineTranscription.download(this,lang);changed();}).show();
 }
 private void off(){
  Runnable go=()->{try{OfflineTranscription.disable(this);changed();}catch(IOException e){toast("Could not save that. Please try again.");}};
  // Turning this off must not silently start uploads.
  if(AudioTranscription.auto(this))ask("Turn off?","You allowed automatic OpenAI transcription. With this off, waiting recordings will be sent to OpenAI.").setPositiveButton("Turn off",(d,w)->go.run()).show();else go.run();
 }
}
