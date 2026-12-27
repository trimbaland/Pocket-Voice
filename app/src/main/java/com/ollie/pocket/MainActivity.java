package com.ollie.pocket;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;
import java.io.*;

public class MainActivity extends Activity {
 static final int BG=0xff0b101b,PANEL=0xff172435,LINE=0xff29384b,TEXT=0xfff2f5fb,MUTED=0xffa8b8cd,MINT=0xff95f2ce;
 static final int SPEECH=11,EXPORT=12,IMPORT=13;
 boolean watch, listening=false,registered=false;
 String filter="All",query="";
 boolean completed=false;
 LinearLayout root, list;
 EditText search; TextView recordingsButton;
 BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){if(watch)watchUi();else if(list!=null)refresh();}};
 int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);watch=Notes.isWatch(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  if(watch){getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);watchUi();Notes.retry(this);}
  else {phoneUi();AiCleanup.pending(this);}
  if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(Notes.ACTION),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,new IntentFilter(Notes.ACTION));registered=true;

 }
 @Override public void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);}
 @Override public void onResume(){super.onResume();NoteListener.reconcile(this);AudioSync.retry(this,false);if(watch){Notes.retry(this);watchUi();}else if(list!=null)refresh();}
 @Override public void onDestroy(){if(registered)unregisterReceiver(receiver);super.onDestroy();}
 GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView t(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
 TextView button(String s,int color,int fill,Runnable run){TextView v=t(s,15,color,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(13),dp(11),dp(13),dp(11));v.setBackground(bg(fill,18));v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->run.run());return v;}
 void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
 void marginAdd(LinearLayout l,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);l.addView(v,p);}
 void base(){root=col();root.setBackgroundColor(BG);setContentView(root);}
 void watchUi(){
  root=col();root.setBackgroundColor(BG);root.setGravity(Gravity.CENTER);root.setPadding(dp(24),dp(12),dp(24),dp(12));ScrollView watchScroll=new ScrollView(this);watchScroll.setFillViewport(true);watchScroll.setBackgroundColor(BG);watchScroll.addView(root);setContentView(watchScroll);
  JSONArray a=Notes.all(this);int waiting=0;JSONObject last=null;for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n==null)continue;if("Waiting for phone".equals(n.optString("sync")))waiting++;if(last==null||n.optLong("created")>last.optLong("created"))last=n;}
  TextView name=t("POCKET",11,MINT,true);name.setGravity(Gravity.CENTER);root.addView(name);
  gap(root,7);
  FrameLayout circle=new FrameLayout(this);circle.setBackground(bg(MINT,100));ImageView image=new ImageView(this);image.setImageResource(R.drawable.ic_mic);image.setColorFilter(BG);FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER);circle.addView(image,params);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(72),dp(72));p.gravity=Gravity.CENTER;root.addView(circle,p);circle.setContentDescription("Record voice note");circle.setOnClickListener(v->speak());circle.setFocusable(true);
  gap(root,6);TextView tap=t("Tap to speak",13,TEXT,true);tap.setGravity(Gravity.CENTER);root.addView(tap);
  gap(root,6);
  int audioWaiting=0,audioTotal=0;try{for(AudioStore.Clip clip:AudioSync.store(this).list()){audioTotal++;if(!AudioSync.delivered(this,clip.id()))audioWaiting++;}}catch(Exception ignored){}
  int pending=waiting+audioWaiting;String captureState=pending>0?pending+" waiting for phone":audioTotal>0?"Audio saved on watch":last!=null?last.optString("sync","Saved"):"Ready to capture";
  TextView status=t(captureState,11,pending>0?0xfff4cb87:MUTED,false);status.setGravity(Gravity.CENTER);root.addView(status);
  LinearLayout links=row();TextView recordings=t("Recordings",12,MINT,true);recordings.setGravity(Gravity.CENTER);recordings.setMinHeight(dp(40));recordings.setPadding(0,dp(8),0,dp(8));recordings.setOnClickListener(v->recordings());recordings.setFocusable(true);links.addView(recordings,new LinearLayout.LayoutParams(0,-2,1));TextView quick=t("Dictate",12,MINT,true);quick.setGravity(Gravity.CENTER);quick.setMinHeight(dp(40));quick.setPadding(0,dp(8),0,dp(8));quick.setOnClickListener(v->dictate());quick.setFocusable(true);links.addView(quick,new LinearLayout.LayoutParams(0,-2,1));root.addView(links);
  if(last!=null){TextView history=t("History · "+a.length(),11,MINT,true);history.setGravity(Gravity.CENTER);history.setPadding(0,dp(5),0,0);history.setOnClickListener(v->watchHistory());root.addView(history);}
 
 }
 void watchHistory(){
  JSONArray a=Notes.all(this);ArrayList<JSONObject> recent=new ArrayList<>();for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n!=null&&!n.optBoolean("deleted"))recent.add(n);}recent.sort((x,y)->Long.compare(y.optLong("created"),x.optLong("created")));
  String[] lines=new String[Math.min(10,recent.size())];for(int i=0;i<lines.length;i++){JSONObject n=recent.get(i);lines[i]=n.optString("title")+" · "+n.optString("sync");}
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Recent notes").setItems(lines,(dialog,i)->new AlertDialog.Builder(this).setMessage(recent.get(i).optString("original")).setPositiveButton("OK",null).show()).setPositiveButton("Retry pending",(x,y)->{Notes.retry(this);Toast.makeText(this,"Retrying pending notes",Toast.LENGTH_SHORT).show();}).setNeutralButton("Resend all",(x,y)->new AlertDialog.Builder(this).setTitle("Restore to phone?").setMessage("Use this after changing phones or reinstalling Pocket. All watch transcripts will be resent; the phone keeps matching notes only once.").setPositiveButton("Resend",(z,w)->Notes.resendHistory(this)).setNegativeButton("Cancel",null).show()).setNegativeButton("Close",null).create();d.show();
 }
 void phoneUi(){
  base();root.setPadding(dp(20),dp(14),dp(20),dp(10));
  LinearLayout header=row();LinearLayout heading=col();heading.addView(t("Pocket",32,TEXT,true));heading.addView(t("Capture it. Clear your mind.",14,MUTED,false));header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));header.addView(button("⋯",TEXT,PANEL,this::settings));root.addView(header);
  gap(root,20);
  LinearLayout hero=row();hero.setPadding(dp(15),dp(15),dp(15),dp(15));hero.setBackground(bg(PANEL,24));
  FrameLayout circle=new FrameLayout(this);circle.setBackground(bg(MINT,50));ImageView mic=new ImageView(this);mic.setImageResource(R.drawable.ic_mic);mic.setColorFilter(BG);circle.addView(mic,new FrameLayout.LayoutParams(dp(27),dp(27),Gravity.CENTER));hero.addView(circle,new LinearLayout.LayoutParams(dp(62),dp(62)));
  LinearLayout copy=col();copy.setPadding(dp(14),0,0,0);copy.addView(t("New voice note",19,TEXT,true));copy.addView(t("Record now. Transcribe when ready.",13,MUTED,false));hero.addView(copy,new LinearLayout.LayoutParams(0,-2,1));hero.setOnClickListener(v->speak());hero.setContentDescription("New voice note");hero.setFocusable(true);root.addView(hero);
  gap(root,9);LinearLayout actions=row();TextView type=button("Type / dictate",MINT,PANEL,()->new AlertDialog.Builder(this).setItems(new String[]{"Type a note","Quick dictation (no audio backup)"},(d,i)->{if(i==0)manual();else dictate();}).show());actions.addView(type,new LinearLayout.LayoutParams(0,-2,1));TextView archive=button("Show completed",MUTED,PANEL,()->{completed=!completed;phoneUi();});archive.setText(completed?"Show active":"Show completed");LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,-2,1);ap.leftMargin=dp(8);actions.addView(archive,ap);root.addView(actions);
  recordingsButton=button("Recordings",MINT,PANEL,this::recordings);marginAdd(root,recordingsButton,8);
  gap(root,18);
  search=new EditText(this);search.setSingleLine(true);search.setTextColor(TEXT);search.setHintTextColor(MUTED);search.setTextSize(15);search.setPadding(dp(14),dp(9),dp(14),dp(9));search.setBackground(bg(PANEL,14));search.setHint("Search notes");search.setText(query);root.addView(search,new LinearLayout.LayoutParams(-1,-2));
  gap(root,12);
  HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout filters=row();ArrayList<String> fs=new ArrayList<>();fs.add("All");fs.addAll(Arrays.asList(Organizer.GROUPS));for(String f:fs){TextView chip=button(f,filter.equals(f)?BG:MUTED,filter.equals(f)?MINT:PANEL,()->{filter=f;phoneUi();});LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.rightMargin=dp(7);filters.addView(chip,cp);}hs.addView(filters);root.addView(hs);gap(root,12);
  ScrollView sv=new ScrollView(this);sv.setFillViewport(true);list=col();sv.addView(list);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){query=s.toString();refresh();}public void afterTextChanged(Editable e){}});
  root.setFocusableInTouchMode(true);root.requestFocus();refresh();
 }
 void refresh(){
  if(list==null)return;list.removeAllViews();JSONArray a=Notes.all(this);ArrayList<JSONObject> notes=new ArrayList<>();
  if(recordingsButton!=null){try{HashSet<String> ids=new HashSet<>();for(int i=0;i<a.length();i++){JSONObject item=a.optJSONObject(i);if(item!=null)ids.add(item.optString("id"));}AudioStore.Scan scan=AudioSync.store(this).scan();int pendingAudio=0;for(AudioStore.Clip c:scan.clips())if(!ids.contains(c.id()))pendingAudio++;recordingsButton.setText(pendingAudio>0?"Recordings · "+pendingAudio+" awaiting transcript":"Recordings · "+scan.clips().size()+" saved");if(scan.damaged()>0)recordingsButton.setText("Recordings · check saved audio");}catch(Exception e){recordingsButton.setText("Recordings · check saved audio");}}
  for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n==null||n.optBoolean("deleted")||n.optBoolean("done")!=completed)continue;if(!filter.equals("All")&&!filter.equals(n.optString("category"))&&!(filter.equals("Ideas")&&n.optString("kind").equals("Idea"))&&!(filter.equals("Tasks")&&n.optString("kind").equals("Task")))continue;String hay=(n.optString("title")+" "+n.optString("original")+" "+n.optString("corrected")).toLowerCase(Locale.ROOT);if(!hay.contains(query.toLowerCase(Locale.ROOT).trim()))continue;notes.add(n);}
  notes.sort((a1,b)->Long.compare(b.optLong("created"),a1.optLong("created")));
  String warning=Notes.prefs(this).getString("storage_warning","");if(!warning.isEmpty()){list.addView(t(warning,13,0xfff4cb87,true));gap(list,8);}TextView count=t(notes.size()+" "+(completed?"completed":"saved")+(notes.size()==1?" note":" notes"),14,MUTED,true);list.addView(count);gap(list,8);
  if(notes.isEmpty()){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(36),dp(16),dp(30));empty.addView(t(completed?"Nothing completed yet":"A little room for ideas",20,TEXT,true));gap(empty,8);TextView sub=t(query.isEmpty()?"Your captured thoughts will appear here.":"No matching notes.",14,MUTED,false);sub.setGravity(Gravity.CENTER);empty.addView(sub);list.addView(empty);return;}
  for(JSONObject n:notes){
   LinearLayout card=col();card.setPadding(dp(15),dp(14),dp(15),dp(14));card.setBackground(bg(PANEL,18));
   LinearLayout top=row();String cat=n.optString("category","Inbox");TextView label=t(cat.toUpperCase(Locale.ROOT)+"  ·  "+n.optString("kind","Note"),11,catColor(cat),true);top.addView(label,new LinearLayout.LayoutParams(0,-2,1));String date=new SimpleDateFormat("d MMM · HH:mm",Locale.UK).format(new Date(n.optLong("created")));top.addView(t(date,11,MUTED,false));card.addView(top);if(n.optBoolean("transcript_review"))card.addView(t(n.optBoolean("suspect_transcript")?"Check transcript · unusually long or repetitive":"Review transcript · suggested "+n.optString("suggested_category","Inbox"),11,0xfff4cb87,true));else if(n.optBoolean("review"))card.addView(t("Check category",11,0xfff4cb87,true));gap(card,7);
   TextView title=t(n.optString("title"),18,TEXT,true);card.addView(title);
   String raw=TranscriptReview.effective(n);if(!raw.equalsIgnoreCase(n.optString("title"))){gap(card,5);TextView original=t(raw,13,MUTED,false);original.setMaxLines(2);original.setEllipsize(TextUtils.TruncateAt.END);card.addView(original);}
   gap(card,11);LinearLayout footer=row();footer.addView(t(n.optString("source")+"  ·  "+("AI".equals(n.optString("treatment"))?"AI organised":"AI review".equals(n.optString("treatment"))?"AI suggestion withheld":"Saved"),12,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));footer.addView(button(n.optBoolean("transcript_review")?"Review":completed?"Restore":"Done",MINT,0xff24374a,()->{if(n.optBoolean("transcript_review"))reviewTranscript(n);else{Notes.update(this,n.optString("id"),latest->Notes.set(latest,"done",!completed));refresh();}}));card.addView(footer);
   card.setOnClickListener(v->{if(n.optBoolean("transcript_review"))reviewTranscript(n);else edit(n);});card.setFocusable(true);list.addView(card);gap(list,9);
  }
 }
 int catColor(String c){return switch(c){case "Ideas"->0xffc4b3ff;case "Work"->0xff8ecbff;case "Personal"->0xfff4b7cf;case "Tasks"->0xfff4cb87;default->MINT;};}
 void speak(){startActivity(new Intent(this,RecorderActivity.class));}
 void recordings(){startActivity(new Intent(this,AudioReviewActivity.class));}
 void dictate(){
  if(listening)return;Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Pocket · say your note");i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
  try{listening=true;startActivityForResult(i,SPEECH);}catch(ActivityNotFoundException e){listening=false;Toast.makeText(this,"Speech service unavailable. Type your note instead.",Toast.LENGTH_LONG).show();manual();}
 }
 void manual(){manual("",null);}
 void manual(String raw,String existingId){
  EditText input=new EditText(this);input.setHint("What’s on your mind?");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);input.setMinLines(watch?2:4);input.setText(raw);
  String[] draft={existingId==null?UUID.randomUUID().toString():existingId,raw.trim()};
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("New note").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String text=input.getText().toString().trim();if(text.isEmpty()||text.length()>Notes.MAX_TRANSCRIPT){input.setError("Enter 1–12,000 characters");return;}
   if(!text.equals(draft[1])){draft[0]=UUID.randomUUID().toString();draft[1]=text;}
   if(save(text,draft[0]))dialog.dismiss();else input.setError("Not saved. Your text is still here; retry.");
  }));dialog.show();if(existingId!=null)input.setError("Not saved. Your text is still here; retry.");
 }
 boolean save(String raw,String id){
  if(raw==null||raw.trim().isEmpty()||raw.length()>Notes.MAX_TRANSCRIPT)return false;
  JSONObject n;try{n=Notes.saveCapture(this,id,raw.trim());}catch(Exception e){return false;}
  // Once persisted, a failed UI refresh or optional AI setup cannot imply the capture failed.
  try{if(!watch){AiCleanup.maybe(this,n);filter="All";query="";completed=false;phoneUi();}else watchUi();}
  catch(Exception ignored){}
  Toast.makeText(this,watch?"Saved · sending to phone":"Saved to "+n.optString("category"),Toast.LENGTH_SHORT).show();return true;
 }
 void reviewTranscript(JSONObject n){
  EditText field=new EditText(this);field.setMinLines(4);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);field.setText(TranscriptReview.effective(n));
  boolean audio=false;try{audio=AudioSync.store(this).get(n.optString("id"))!=null;}catch(Exception ignored){}
  AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle("Review transcript").setMessage(audio?"Check the recognised words. Confirming will organise the note. Original recognition and recording are retained.":"Local audio is unavailable. Correct or confirm text only if you know what was said. The original recognition is retained.").setView(field).setPositiveButton("Confirm & organise",null).setNegativeButton("Cancel",null);
  if(audio)builder.setNeutralButton("Listen",(a,b)->startActivity(new Intent(this,AudioReviewActivity.class).putExtra("recording_id",n.optString("id"))));
  AlertDialog dialog=builder.create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{if(!TranscriptReview.confirm(this,n.optString("id"),field.getText().toString())){field.setError("Note no longer available");return;}dialog.dismiss();refresh();}catch(Exception e){field.setError("Enter 1–12,000 characters; original retained");}}));dialog.show();
 }
 void edit(JSONObject n){
  final AlertDialog[] holder={null};
  LinearLayout content=col();content.setPadding(dp(18),dp(4),dp(18),dp(8));content.addView(t("Title",13,MUTED,true));EditText title=new EditText(this);title.setText(n.optString("title"));content.addView(title);gap(content,8);
  content.addView(t("Category",13,MUTED,true));Spinner group=new Spinner(this);ArrayAdapter<String> cats=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Organizer.GROUPS);group.setAdapter(cats);group.setSelection(Math.max(0,Arrays.asList(Organizer.GROUPS).indexOf(n.optString("category"))));content.addView(group);gap(content,7);
  content.addView(t("Type",13,MUTED,true));String[] kinds={"Note","Idea","Task"};Spinner kind=new Spinner(this);kind.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,kinds));kind.setSelection(Math.max(0,Arrays.asList(kinds).indexOf(n.optString("kind"))));content.addView(kind);gap(content,8);content.addView(t("Transcript",13,MUTED,true));TextView raw=t(TranscriptReview.effective(n),15,TEXT,false);raw.setTextIsSelectable(true);content.addView(raw);if(!n.optString("corrected").isEmpty()){content.addView(t("Original recognition (retained)",12,MUTED,true));content.addView(t(n.optString("original"),13,MUTED,false));}
  try{if(AudioSync.store(this).get(n.optString("id"))!=null)content.addView(button("Listen / review transcript",MINT,PANEL,()->{if(holder[0]!=null)holder[0].dismiss();startActivity(new Intent(this,AudioReviewActivity.class).putExtra("recording_id",n.optString("id")));}));}catch(Exception ignored){}
  ScrollView sc=new ScrollView(this);sc.addView(content);holder[0]=new AlertDialog.Builder(this).setTitle("Edit note").setView(sc).setPositiveButton("Save",(a,b)->{Notes.update(this,n.optString("id"),latest->{Notes.set(latest,"title",title.getText().toString().trim().isEmpty()?latest.optString("title"):title.getText().toString().trim());Notes.set(latest,"category",group.getSelectedItem().toString());Notes.set(latest,"kind",kind.getSelectedItem().toString());Notes.set(latest,"treatment","Edited");Notes.set(latest,"review",latest.optBoolean("transcript_review"));});}).setNeutralButton("Delete",(a,b)->new AlertDialog.Builder(this).setMessage("Delete this note?").setPositiveButton("Delete",(c,d)->{Notes.update(this,n.optString("id"),latest->Notes.set(latest,"deleted",true));}).setNegativeButton("Cancel",null).show()).setNegativeButton("Cancel",null).show();
 }
 void settings(){
  String web="Export transcripts (JSON)";String[] options={"AI & transcription settings",web,"Import notes (JSON)","Open web inbox","Configure web inbox","Capture & sync help","Offline transcription"};
  new AlertDialog.Builder(this).setTitle("Pocket settings").setItems(options,(d,i)->{if(i==0)aiSettings();if(i==1){Intent file=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Pocket-notes.json");startActivityForResult(file,EXPORT);}if(i==2){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE),IMPORT);}if(i==3)openWebInbox();if(i==4)configureWebInbox();if(i==6)startActivity(new Intent(this,OfflineSettingsActivity.class));if(i==5)new AlertDialog.Builder(this).setTitle("Watch & phone").setMessage("Install the phone build on your phone and watch build on your watch. Both must use the same signing certificate. Set up offline transcription on your phone, then open Pocket on your Wear OS watch and tap the microphone. Notes queue on the watch until the phone receives them. The phone inbox is local. Add the Capture widget or Quick Settings tile for faster recording. To choose a category, say “File under Work, call the client” or “Save in Ideas, make a fashion app.” Confirm on-device transcripts before filing.").setPositiveButton("OK",null).show();}).show();
 }
 void openWebInbox(){
  String url=Notes.prefs(this).getString("web_inbox_url","");
  if(url.isEmpty()){configureWebInbox();return;}
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException e){Toast.makeText(this,"No browser available",Toast.LENGTH_LONG).show();}
 }
 void configureWebInbox(){
  EditText field=new EditText(this);field.setSingleLine(true);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);field.setHint("https://your-web-inbox.example");field.setText(Notes.prefs(this).getString("web_inbox_url",""));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Web inbox address").setMessage("Optional HTTPS address. Notes are not uploaded automatically. Use JSON export and import for now.").setView(field).setPositiveButton("Save",null).setNeutralButton("Clear",(d,w)->Notes.prefs(this).edit().remove("web_inbox_url").apply()).setNegativeButton("Cancel",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String url=field.getText().toString().trim();try{
    java.net.URI parsed=new java.net.URI(url);
    if(!"https".equalsIgnoreCase(parsed.getScheme())||parsed.getHost()==null||parsed.getUserInfo()!=null)throw new IllegalArgumentException();
    Notes.prefs(this).edit().putString("web_inbox_url",url).apply();dialog.dismiss();
   }catch(Exception e){field.setError("Enter a valid HTTPS address");}
  }));dialog.show();
 }
 void aiSettings(){
  LinearLayout panel=col();panel.setPadding(dp(20),0,dp(20),0);
  EditText key=new EditText(this);key.setHint(AiCleanup.hasKey(this)?"API key stored (leave blank to keep)":"Your OpenAI API key");key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);panel.addView(key);
  CheckBox cleanup=new CheckBox(this);cleanup.setText("AI tidy-up of transcripts (including previous offline notes)");cleanup.setChecked(AiCleanup.enabled(this));panel.addView(cleanup);
  CheckBox audio=new CheckBox(this);audio.setText("Automatically upload saved recordings for AI transcription");audio.setChecked(AudioTranscription.auto(this));panel.addView(audio);
  panel.addView(t("Neither feature is required to record or type. Enabling either sends the selected content to OpenAI using your separately billed API key. Avoid sending confidential material. Automatic cloud transcription also applies to existing untranscribed recordings when offline transcription is not selected. Uploads already started cannot be recalled.",13,TEXT,false));
  ScrollView scroll=new ScrollView(this);scroll.addView(panel);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Optional AI").setView(scroll).setNegativeButton("Cancel",null).setNeutralButton("Remove key",(d,w)->{try{AiCleanup.save(this,"");}catch(Exception ignored){}}).setPositiveButton("Save",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
   if(!key.getText().toString().trim().isEmpty())AiCleanup.save(this,key.getText().toString());
   if((cleanup.isChecked()||audio.isChecked())&&!AiCleanup.hasKey(this)){key.setError("Enter an API key first");return;}
   if(!Notes.prefs(this).edit().putBoolean("ai_cleanup_enabled",cleanup.isChecked()).putBoolean("audio_auto",audio.isChecked()).commit())throw new IOException("Settings could not be saved");
   AiCleanup.pending(this);AudioSync.retry(this,false);dialog.dismiss();
  }catch(Exception e){key.setError("Could not save settings");}}));dialog.show();
 }
 @Override public void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(request==SPEECH){listening=false;if(result==RESULT_OK&&data!=null){ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty()&&words.get(0)!=null&&!words.get(0).trim().isEmpty()){String id=UUID.randomUUID().toString();if(!save(words.get(0),id))manual(words.get(0),id);}else Toast.makeText(this,"No speech captured",Toast.LENGTH_SHORT).show();}else Toast.makeText(this,"No note saved",Toast.LENGTH_SHORT).show();return;}
  if(result!=RESULT_OK||data==null||data.getData()==null)return;
  try{
   if(request==EXPORT){try(OutputStream o=getContentResolver().openOutputStream(data.getData())){o.write(new JSONObject().put("version",1).put("notes",Notes.all(this)).put("recovery_raw",Notes.prefs(this).getString("recovery_raw","")).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));}Toast.makeText(this,"Transcript backup exported (audio is separate)",Toast.LENGTH_LONG).show();}
   if(request==IMPORT){String json;try(InputStream in=getContentResolver().openInputStream(data.getData())){byte[] b=AiCleanup.read(in,5_000_001);if(b.length>5_000_000)throw new IOException("Too large");json=new String(b,java.nio.charset.StandardCharsets.UTF_8);}JSONArray a=new JSONObject(json).getJSONArray("notes");Notes.MergeResult outcome=Notes.mergeDetailed(this,a);refresh();Toast.makeText(this,outcome.imported()+" imported · "+outcome.invalid()+" invalid · "+outcome.conflicts()+" conflicts kept unchanged",Toast.LENGTH_LONG).show();}
  }catch(Exception e){Toast.makeText(this,"Could not read or write backup",Toast.LENGTH_LONG).show();}
 }
}
