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
 static final int BG=0xff0b101b,PANEL=0xff172435,LINE=0xff29384b,TEXT=0xfff2f5fb,MUTED=0xffa8b8cd,MINT=0xff95f2ce,AMBER=0xfff4cb87;
 static final int SPEECH=11,EXPORT=12,IMPORT=13,BACKUP=14;
 boolean watch, listening=false,registered=false;
 String filter="All",query="";
 boolean completed=false;
 LinearLayout root, list;
 EditText search; TextView recordingsButton;
 BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){if(watch)watchUi();else if(list!=null)refresh();}};
 int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);if(state!=null){filter=state.getString("filter","All");query=state.getString("query","");completed=state.getBoolean("completed");listening=state.getBoolean("listening");}watch=Notes.isWatch(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  if(watch){getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);watchUi();Notes.retry(this);}
  else {phoneUi();AiCleanup.pending(this);}
  if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(Notes.ACTION),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,new IntentFilter(Notes.ACTION));registered=true;

 }
 @Override protected void onSaveInstanceState(Bundle s){super.onSaveInstanceState(s);s.putString("filter",filter);s.putString("query",query);s.putBoolean("completed",completed);s.putBoolean("listening",listening);}
 @Override public void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);}
 @Override public void onResume(){super.onResume();NoteListener.reconcile(this);AudioSync.retry(this,false);if(watch){Notes.retry(this);watchUi();}else if(list!=null)refresh();}
 @Override public void onDestroy(){if(registered)unregisterReceiver(receiver);super.onDestroy();}
 GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView t(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
 TextView button(String s,int color,int fill,Runnable run){TextView v=t(s,15,color,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(13),dp(11),dp(13),dp(11));v.setBackground(bg(fill,18));v.setMinHeight(dp(48));v.setMinWidth(dp(48));v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->run.run());return v;}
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
  LinearLayout header=row();LinearLayout heading=col();heading.addView(t("Pocket",32,TEXT,true));heading.addView(t("Capture it. Clear your mind.",14,MUTED,false));header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));TextView more=button("⋯",TEXT,PANEL,this::settings);more.setContentDescription("Settings and backup");header.addView(more);root.addView(header);
  gap(root,20);
  LinearLayout hero=row();hero.setPadding(dp(15),dp(15),dp(15),dp(15));hero.setBackground(bg(PANEL,24));
  FrameLayout circle=new FrameLayout(this);circle.setBackground(bg(MINT,50));ImageView mic=new ImageView(this);mic.setImageResource(R.drawable.ic_mic);mic.setColorFilter(BG);circle.addView(mic,new FrameLayout.LayoutParams(dp(27),dp(27),Gravity.CENTER));hero.addView(circle,new LinearLayout.LayoutParams(dp(62),dp(62)));
  LinearLayout copy=col();copy.setPadding(dp(14),0,0,0);copy.addView(t("New voice note",19,TEXT,true));copy.addView(t("Record now. Transcribe when ready.",13,MUTED,false));hero.addView(copy,new LinearLayout.LayoutParams(0,-2,1));hero.setOnClickListener(v->speak());hero.setContentDescription("New voice note");hero.setFocusable(true);root.addView(hero);
  gap(root,9);LinearLayout actions=row();TextView type=button("Type / dictate",MINT,PANEL,()->new AlertDialog.Builder(this).setItems(new String[]{"Type a note","Quick dictation (no audio backup)"},(d,i)->{if(i==0)manual();else dictate();}).show());actions.addView(type,new LinearLayout.LayoutParams(0,-2,1));TextView archive=button("Show completed",MUTED,PANEL,()->{completed=!completed;limit=PAGE;phoneUi();});archive.setText(completed?"Show active":"Show completed");LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,-2,1);ap.leftMargin=dp(8);actions.addView(archive,ap);root.addView(actions);
  recordingsButton=button("Recordings",MINT,PANEL,this::recordings);marginAdd(root,recordingsButton,8);
  gap(root,18);
  search=new EditText(this);search.setSingleLine(true);search.setMinHeight(dp(48));search.setTextColor(TEXT);search.setHintTextColor(MUTED);search.setTextSize(15);search.setPadding(dp(14),dp(9),dp(14),dp(9));search.setBackground(bg(PANEL,14));search.setHint("Search notes");search.setText(query);root.addView(search,new LinearLayout.LayoutParams(-1,-2));
  gap(root,12);
  HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout filters=row();ArrayList<String> fs=new ArrayList<>();fs.add("All");fs.addAll(Arrays.asList(Organizer.GROUPS));for(String f:fs){TextView chip=button(f,filter.equals(f)?BG:MUTED,filter.equals(f)?MINT:PANEL,()->{filter=f;limit=PAGE;phoneUi();});LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.rightMargin=dp(7);filters.addView(chip,cp);}hs.addView(filters);root.addView(hs);gap(root,12);
  ScrollView sv=new ScrollView(this);sv.setFillViewport(true);list=col();sv.addView(list);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){query=s.toString();limit=PAGE;search.removeCallbacks(renderSoon);search.postDelayed(renderSoon,120);}public void afterTextChanged(Editable e){}});
  root.setFocusableInTouchMode(true);root.requestFocus();refresh();
 }

 /** Load once per change. Typing in search only re-filters what is already in memory. */
 private static final class Item{final JSONObject note;private String haystack;Item(JSONObject n){note=n;}String haystack(){if(haystack==null)haystack=NoteSearch.haystack(note);return haystack;}}
 private final ArrayList<Item> items=new ArrayList<>();
 private final ArrayList<AudioStore.Clip> untranscribed=new ArrayList<>();
 private static final int PAGE=60;private int limit=PAGE;
 private final Runnable renderSoon=this::render;
 void refresh(){
  if(list==null)return;
  items.clear();untranscribed.clear();HashSet<String> ids=new HashSet<>();JSONArray a=Notes.all(this);
  for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n==null)continue;ids.add(n.optString("id"));if(!n.optBoolean("deleted"))items.add(new Item(n));}
  items.sort((x,y)->Long.compare(y.note.optLong("created"),x.note.optLong("created")));
  try{AudioStore.Scan scan=AudioSync.store(this).scan();for(AudioStore.Clip c:scan.clips())if(!ids.contains(c.id()))untranscribed.add(c);
   recordingsButton.setText(scan.damaged()>0?"Recordings · check saved audio":"Recordings · "+scan.clips().size());
  }catch(Exception e){recordingsButton.setText("Recordings · check saved audio");}
  render();
 }
 private boolean shown(JSONObject n){
  if(n.optBoolean("done")!=completed)return false;
  return filter.equals("All")||filter.equals(n.optString("category"))||(filter.equals("Ideas")&&n.optString("kind").equals("Idea"))||(filter.equals("Tasks")&&n.optString("kind").equals("Task"));
 }
 private void render(){
  if(list==null)return;list.removeAllViews();
  ArrayList<JSONObject> notes=new ArrayList<>();boolean searching=!query.trim().isEmpty();for(Item i:items)if(shown(i.note)&&(!searching||NoteSearch.matches(i.haystack(),query)))notes.add(i.note);
  // A recording is a captured thought even before it has words, so it belongs in the inbox.
  boolean audio=!completed&&query.trim().isEmpty()&&(filter.equals("All")||filter.equals("Inbox"));
  String warning=Notes.prefs(this).getString("storage_warning","");if(!warning.isEmpty()){list.addView(t(warning,13,AMBER,true));gap(list,8);}
  if(audio&&!untranscribed.isEmpty()){
   if(OfflineTranscription.supported(this)&&TranscriptionQueue.mode(this)==TranscriptionQueue.Mode.NONE){
    LinearLayout tip=col();tip.setPadding(dp(15),dp(13),dp(15),dp(13));tip.setBackground(bg(0xff203b38,18));tip.addView(t("Turn recordings into text",16,MINT,true));tip.addView(t("Free, and on this phone only. One download of about 40 MB.",13,TEXT,false));tip.setFocusable(true);tip.setOnClickListener(v->startActivity(new Intent(this,OfflineSettingsActivity.class)));list.addView(tip);gap(list,9);
   }
   int shownAudio=0;for(AudioStore.Clip c:untranscribed){if(shownAudio++==5){list.addView(button((untranscribed.size()-5)+" more recordings",MINT,PANEL,this::recordings));gap(list,9);break;}list.addView(recordingCard(c));gap(list,9);}
  }
  TextView count=t(notes.size()+" "+(completed?"completed":"saved")+(notes.size()==1?" note":" notes"),14,MUTED,true);list.addView(count);gap(list,8);
  if(notes.isEmpty()){
   if(audio&&!untranscribed.isEmpty())return;
   LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(36),dp(16),dp(30));empty.addView(t(!query.trim().isEmpty()?"No matching notes":completed?"Nothing completed yet":"Nothing here yet",20,TEXT,true));gap(empty,8);TextView sub=t(!query.trim().isEmpty()?"Try fewer words, or check another category.":completed?"Notes you mark as done appear here.":"Tap New voice note to capture your first thought.",14,MUTED,false);sub.setGravity(Gravity.CENTER);empty.addView(sub);list.addView(empty);return;
  }
  for(JSONObject n:notes.subList(0,Math.min(limit,notes.size()))){list.addView(noteCard(n));gap(list,9);}
  if(notes.size()>limit)list.addView(button("Show more · "+(notes.size()-limit)+" older notes",MINT,PANEL,()->{limit+=PAGE;render();}));
 }
 private String when(long time){return new SimpleDateFormat("d MMM · HH:mm",Locale.UK).format(new Date(time));}
 private LinearLayout recordingCard(AudioStore.Clip c){
  LinearLayout card=col();card.setPadding(dp(15),dp(14),dp(15),dp(14));card.setBackground(bg(PANEL,18));
  LinearLayout top=row();top.addView(t("RECORDING",11,MINT,true),new LinearLayout.LayoutParams(0,-2,1));top.addView(t(when(c.created()),11,MUTED,false));card.addView(top);gap(card,7);
  card.addView(t(String.format(Locale.ROOT,"Voice note · %d:%02d",c.seconds()/60,c.seconds()%60),18,TEXT,true));gap(card,5);
  card.addView(t(TranscriptionQueue.status(this,c.id()),13,MUTED,false));
  card.setFocusable(true);card.setOnClickListener(v->startActivity(new Intent(this,AudioReviewActivity.class).putExtra("recording_id",c.id())));return card;
 }
 private LinearLayout noteCard(JSONObject n){
  boolean review=n.optBoolean("transcript_review");LinearLayout card=col();card.setPadding(dp(15),dp(14),dp(15),dp(14));card.setBackground(bg(PANEL,18));
  LinearLayout top=row();String cat=n.optString("category","Inbox");top.addView(t(cat.toUpperCase(Locale.ROOT)+"  ·  "+n.optString("kind","Note"),11,catColor(cat),true),new LinearLayout.LayoutParams(0,-2,1));top.addView(t(when(n.optLong("created")),11,MUTED,false));card.addView(top);
  if(review)card.addView(t(n.optBoolean("suspect_transcript")?"Check transcript · unusually long or repetitive":"Review transcript · suggested "+n.optString("suggested_category","Inbox"),11,AMBER,true));else if(n.optBoolean("review"))card.addView(t("Check category",11,AMBER,true));gap(card,7);
  TextView title=t(n.optString("title"),18,TEXT,true);title.setMaxLines(3);title.setEllipsize(TextUtils.TruncateAt.END);card.addView(title);
  String raw=TranscriptReview.effective(n);if(!raw.equalsIgnoreCase(n.optString("title"))){gap(card,5);TextView original=t(raw,13,MUTED,false);original.setMaxLines(2);original.setEllipsize(TextUtils.TruncateAt.END);card.addView(original);}
  gap(card,11);LinearLayout footer=row();footer.addView(t(n.optString("source")+"  ·  "+("AI".equals(n.optString("treatment"))?"AI organised":"AI review".equals(n.optString("treatment"))?"AI suggestion withheld":"Saved"),12,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));
  boolean done=n.optBoolean("done");footer.addView(button(review?"Review":done?"Restore":"Done",MINT,0xff24374a,()->{if(review)reviewTranscript(n);else Notes.update(this,n.optString("id"),latest->Notes.set(latest,"done",!done));}));card.addView(footer);
  card.setOnClickListener(v->{if(review)reviewTranscript(n);else edit(n);});card.setFocusable(true);return card;
 }
 int catColor(String c){return switch(c){case "Ideas"->0xffc4b3ff;case "Work"->0xff8ecbff;case "Personal"->0xfff4b7cf;case "Tasks"->0xfff4cb87;default->MINT;};}
 void speak(){startActivity(new Intent(this,RecorderActivity.class));}
 void recordings(){startActivity(new Intent(this,AudioReviewActivity.class));}
 void dictate(){
  if(listening)return;Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Pocket · say your note");i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
  try{listening=true;startActivityForResult(i,SPEECH);}catch(ActivityNotFoundException e){listening=false;Toast.makeText(this,"Speech service unavailable. Type your note instead.",Toast.LENGTH_LONG).show();manual();}
 }
 void manual(){manual("",null);}

 /** Typed text is kept in its own small file as it is typed: closing, rotating or a process kill cannot lose it. */
 private SharedPreferences drafts(){return getSharedPreferences("pocket_draft",MODE_PRIVATE);}
 void manual(String raw,String existingId){
  EditText input=new EditText(this);input.setHint("What’s on your mind?");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(watch?2:4);
  if(existingId!=null)drafts().edit().putString("text",raw).apply();
  String start=existingId==null&&raw.isEmpty()?drafts().getString("text",""):raw;input.setText(start);input.setSelection(input.length());
  input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}public void afterTextChanged(Editable e){drafts().edit().putString("text",e.toString()).apply();}});
  String[] draft={existingId==null?UUID.randomUUID().toString():existingId,start.trim()};
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(start.isEmpty()||existingId!=null?"New note":"Continue your draft").setView(input).setNegativeButton("Discard",(d,w)->drafts().edit().clear().apply()).setPositiveButton("Save",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String text=input.getText().toString().trim();if(text.isEmpty()||text.length()>Notes.MAX_TRANSCRIPT){input.setError("Enter 1–12,000 characters");return;}
   if(!text.equals(draft[1])){draft[0]=UUID.randomUUID().toString();draft[1]=text;}
   if(save(text,draft[0])){drafts().edit().clear().apply();dialog.dismiss();}else input.setError("Not saved. Your text is still here; retry.");
  }));dialog.setOnCancelListener(d->{if(!input.getText().toString().trim().isEmpty())Toast.makeText(this,"Draft kept. Open Type / dictate to continue.",Toast.LENGTH_SHORT).show();});
  // Ready to type immediately: cursor in the field and keyboard up.
  input.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  dialog.show();if(existingId!=null)input.setError("Not saved. Your text is still here; retry.");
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
  AlertDialog dialog=builder.create();dialog.setCanceledOnTouchOutside(false);dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{if(!TranscriptReview.confirm(this,n.optString("id"),field.getText().toString())){field.setError("Note no longer available");return;}dialog.dismiss();refresh();}catch(Exception e){field.setError("Enter 1–12,000 characters; original retained");}}));dialog.show();
 }

 void edit(JSONObject n){
  String id=n.optString("id"),before=TranscriptReview.effective(n);final AlertDialog[] holder={null};
  LinearLayout content=col();content.setPadding(dp(18),dp(4),dp(18),dp(8));
  content.addView(t("Title",13,MUTED,true));EditText title=new EditText(this);title.setText(n.optString("title"));content.addView(title);gap(content,8);
  content.addView(t("Text",13,MUTED,true));EditText body=new EditText(this);body.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);body.setMaxLines(8);body.setTextSize(15);body.setText(before);content.addView(body);
  if(!n.optString("corrected").isEmpty()){content.addView(t("Originally captured (kept)",12,MUTED,true));TextView raw=t(n.optString("original"),13,MUTED,false);raw.setTextIsSelectable(true);content.addView(raw);}gap(content,8);
  content.addView(t("Category",13,MUTED,true));Spinner group=new Spinner(this);group.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Organizer.GROUPS));group.setSelection(Math.max(0,Arrays.asList(Organizer.GROUPS).indexOf(n.optString("category"))));group.setMinimumHeight(dp(48));content.addView(group);gap(content,7);
  content.addView(t("Type",13,MUTED,true));String[] kinds={"Note","Idea","Task"};Spinner kind=new Spinner(this);kind.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,kinds));kind.setSelection(Math.max(0,Arrays.asList(kinds).indexOf(n.optString("kind"))));kind.setMinimumHeight(dp(48));content.addView(kind);gap(content,8);
  content.addView(button("Share",MINT,PANEL,()->share(title.getText().toString().trim(),body.getText().toString().trim())));
  try{if(AudioSync.store(this).get(id)!=null){gap(content,8);content.addView(button("Listen to recording",MINT,PANEL,()->{holder[0].cancel();startActivity(new Intent(this,AudioReviewActivity.class).putExtra("recording_id",id));}));}}catch(Exception ignored){}
  ScrollView sc=new ScrollView(this);sc.addView(content);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Edit note").setView(sc).setPositiveButton("Save",null).setNeutralButton("Delete",(a,b)->{Notes.update(this,id,latest->Notes.set(latest,"deleted",true));Toast.makeText(this,"Deleted. Recover it from ⋯ → Recently deleted.",Toast.LENGTH_LONG).show();}).setNegativeButton("Cancel",null).create();
  holder[0]=dialog;dialog.setCanceledOnTouchOutside(false);
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String text=body.getText().toString().trim(),name=title.getText().toString().trim();if(text.isEmpty()||text.length()>Notes.MAX_TRANSCRIPT){body.setError("Enter 1–12,000 characters");return;}
   try{Notes.update(this,id,latest->{
     if(!name.isEmpty())Notes.set(latest,"title",name);if(!text.equals(before.trim()))TranscriptReview.correct(latest,text);
     Notes.set(latest,"category",group.getSelectedItem().toString());Notes.set(latest,"kind",kind.getSelectedItem().toString());Notes.set(latest,"treatment","Edited");Notes.set(latest,"review",latest.optBoolean("transcript_review"));});
    dialog.dismiss();
   }catch(Exception e){body.setError("Could not save. Your changes are still here; retry.");}
  }));dialog.show();
 }
 private void share(String title,String text){
  String body=title.isEmpty()||text.toLowerCase(Locale.ROOT).startsWith(title.toLowerCase(Locale.ROOT))?text:title+"\n\n"+text;
  startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,body),"Share note"));
 }
 void trash(){
  List<JSONObject> deleted=Notes.trash(this);
  if(deleted.isEmpty()){new AlertDialog.Builder(this).setTitle("Recently deleted").setMessage("Nothing here. Deleted notes stay recoverable until you erase them.").setPositiveButton("OK",null).show();return;}
  String[] lines=new String[deleted.size()];for(int i=0;i<lines.length;i++)lines[i]=deleted.get(i).optString("title");
  new AlertDialog.Builder(this).setTitle("Recently deleted").setItems(lines,(d,i)->{
   JSONObject n=deleted.get(i);String id=n.optString("id");
   new AlertDialog.Builder(this).setTitle(n.optString("title")).setMessage(TranscriptReview.effective(n)).setPositiveButton("Restore",(a,b)->Notes.update(this,id,latest->{if(!latest.optBoolean("erased"))Notes.set(latest,"deleted",false);})).setNeutralButton("Erase…",(a,b)->confirmErase(List.of(id))).setNegativeButton("Close",null).show();
  }).setNeutralButton("Erase all…",(d,w)->{ArrayList<String> ids=new ArrayList<>();for(JSONObject n:deleted)ids.add(n.optString("id"));confirmErase(ids);}).setNegativeButton("Close",null).show();
 }
 private void confirmErase(List<String> ids){
  new AlertDialog.Builder(this).setTitle(ids.size()==1?"Erase this note?":"Erase "+ids.size()+" notes?").setMessage("The text and any recording are removed from this phone for good. Copies on your watch, in backup files, or already sent to a service are not affected.").setPositiveButton("Erase",(d,w)->{
   try{for(String id:ids)if(AudioSync.store(this).get(id)!=null)AudioSync.delete(this,id);Notes.erase(this,ids);Toast.makeText(this,"Erased",Toast.LENGTH_SHORT).show();}
   catch(Exception e){Toast.makeText(this,"Could not erase everything. Please try again.",Toast.LENGTH_LONG).show();}
  }).setNegativeButton("Cancel",null).show();
 }

 void settings(){
  LinkedHashMap<String,Runnable> menu=new LinkedHashMap<>();
  menu.put("Offline transcription",()->startActivity(new Intent(this,OfflineSettingsActivity.class)));
  menu.put("Optional AI",this::aiSettings);
  menu.put("Recently deleted",this::trash);
  menu.put("Back up everything",()->create("application/zip","Pocket-backup-"+new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date())+".zip",BACKUP));
  menu.put("Export text only (JSON)",()->create("application/json","Pocket-notes.json",EXPORT));
  menu.put("Restore from backup",()->pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),IMPORT));
  menu.put("Open web inbox",this::openWebInbox);menu.put("Configure web inbox",this::configureWebInbox);
  menu.put("Capture & sync help",()->new AlertDialog.Builder(this).setTitle("Watch & phone").setMessage("Install the phone build on your phone and the watch build on your watch. Both must use the same signing certificate.\n\nSet up offline transcription on your phone, then open Pocket on your watch and tap the microphone. Notes wait on the watch until the phone receives them.\n\nAdd the Capture widget or Quick Settings tile for faster recording.\n\nTo choose a category, say “File under Work, call the client” or “Save in Ideas, make a fashion app”. Confirm on-device transcripts before filing.").setPositiveButton("OK",null).show());
  String[] names=menu.keySet().toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Pocket").setItems(names,(d,i)->menu.get(names[i]).run()).show();
 }
 private void create(String type,String name,int request){pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name),request);}
 private void pick(Intent i,int request){try{startActivityForResult(i,request);}catch(ActivityNotFoundException e){Toast.makeText(this,"No file picker available on this device",Toast.LENGTH_LONG).show();}}
 private static final java.util.concurrent.ExecutorService FILES=java.util.concurrent.Executors.newSingleThreadExecutor();
 /** Backups can be hundreds of megabytes, so never on the UI thread, and independent of this screen. */
 private void files(int request,Uri uri){
  Context c=getApplicationContext();Handler ui=new Handler(Looper.getMainLooper());
  Toast.makeText(c,request==IMPORT?"Restoring…":"Saving backup…",Toast.LENGTH_SHORT).show();
  FILES.execute(()->{
   String message;
   try{
    if(request==IMPORT){try(InputStream in=c.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();message=Backup.restore(c,in).summary();}AudioSync.retry(c,false);}
    // "wt" truncates: replacing a longer, older backup must not leave its tail in the file.
    else try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException();
     if(request==BACKUP){Backup.Saved s=Backup.write(c,out);message="Backup saved · "+s.notes()+" notes and "+s.recordings()+" recordings";}
     else{out.write(Backup.json(c,null));message="Text exported. Recordings are not included.";}
    }
   }catch(Exception|OutOfMemoryError e){
    if(request!=IMPORT)try{android.provider.DocumentsContract.deleteDocument(c.getContentResolver(),uri);}catch(Exception ignored){}
    message=request==IMPORT?"Could not read that backup.":"Backup failed and the incomplete file was removed. Check free space and try again.";
   }
   String shown=message;ui.post(()->Toast.makeText(c,shown,Toast.LENGTH_LONG).show());
  });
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
  files(request,data.getData());
 }
}
