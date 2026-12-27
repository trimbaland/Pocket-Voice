package com.ollie.pocket;

import android.app.*;
import android.content.*;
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

/** Phone: your notes, a search bar and one bottom bar. Watch: one microphone button. */
public class MainActivity extends Screen {
 static final int SPEECH=11,NOTE=20;
 boolean watch,listening=false;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);watch=Notes.isWatch(this);
  if(state!=null){view=state.getString("view","");query=state.getString("query","");listening=state.getBoolean("listening");}
  if(watch){getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);watchUi();Notes.retry(this);}
  else{NoteText.recover(this);phoneUi();AiCleanup.pending(this);}
 }
 @Override void changed(){if(watch)watchUi();else refresh();}
 @Override protected void onSaveInstanceState(Bundle s){super.onSaveInstanceState(s);s.putString("view",view);s.putString("query",query);s.putBoolean("listening",listening);}
 @Override public void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);}
 @Override public void onResume(){super.onResume();NoteListener.reconcile(this);AudioSync.retry(this,false);if(watch){Notes.retry(this);watchUi();}else refresh();}
 @Override public void onBackPressed(){
  if(!watch){if(!selected.isEmpty()){select(null);return;}if(!query.isEmpty()){search.setText("");return;}if(!view.isEmpty()){show("");return;}}
  super.onBackPressed();
 }

 // ---- Phone ----
 private static final String ARCHIVE="Archive",DELETED="Deleted";
 private static final int PAGE=60;
 String view="",query="";// view is blank for all notes, otherwise Archive, Deleted or a label
 private int limit=PAGE;
 private FrameLayout frame,top;LinearLayout list;EditText search;private ImageView clear;private View undo;private LinearLayout bottom;
 private List<Items.Item> items=new ArrayList<>();
 private final Map<String,String> haystacks=new HashMap<>();
 private final LinkedHashSet<String> selected=new LinkedHashSet<>();
 private final Runnable renderSoon=this::render;
 private String notice="";

 private void phoneUi(){
  frame=new FrameLayout(this);frame.setBackgroundColor(BG);LinearLayout root=col();
  top=new FrameLayout(this);top.setPadding(dp(12),dp(8),dp(12),dp(4));root.addView(top);
  ScrollView scroll=new ScrollView(this);list=col();list.setPadding(dp(8),dp(4),dp(8),dp(16));scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  bottom=row();bottom.setPadding(dp(12),dp(8),dp(12),dp(12));
  TextView write=button("Write a note",MUTED,PANEL,()->open(""));write.setGravity(Gravity.CENTER_VERTICAL);write.setTextSize(16);write.setPadding(dp(22),0,dp(22),0);write.setBackground(ripple(bg(PANEL,30)));bottom.addView(write,new LinearLayout.LayoutParams(0,dp(60),1));
  ImageView mic=icon(R.drawable.ic_mic,"Record a voice note",BG,this::speak);mic.setBackground(ripple(bg(MINT,30)));mic.setPadding(dp(17),dp(17),dp(17),dp(17));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(60),dp(60));p.leftMargin=dp(10);bottom.addView(mic,p);root.addView(bottom);
  frame.addView(root);setContentView(frame);bar();refresh();
 }
 private void show(String next){view=next;query="";limit=PAGE;selected.clear();bar();render();}

 /** The top strip is one of three things: search, a page title, or actions for the notes you picked. */
 private void bar(){
  top.removeAllViews();LinearLayout l=row();l.setMinimumHeight(dp(52));
  bottom.setVisibility(selected.isEmpty()&&view.isEmpty()?View.VISIBLE:View.GONE);
  if(!selected.isEmpty()){
   l.addView(icon(R.drawable.ic_close,"Cancel selection",TEXT,()->select(null)));TextView n=t(String.valueOf(selected.size()),20,TEXT,true);n.setPadding(dp(8),0,0,0);l.addView(n,fill());
   if(view.equals(DELETED)){l.addView(icon(R.drawable.ic_restore,"Restore",TEXT,()->act("restore")));l.addView(icon(R.drawable.ic_delete,"Delete forever",TEXT,()->forever(new ArrayList<>(selected))));}
   else{
    boolean text=true;for(Items.Item i:items)if(selected.contains(i.id())&&i.note()==null)text=false;
    if(text)l.addView(view.equals(ARCHIVE)?icon(R.drawable.ic_restore,"Move back to notes",TEXT,()->act("unarchive")):icon(R.drawable.ic_archive,"Archive",TEXT,()->act("archive")));
    l.addView(icon(R.drawable.ic_delete,"Delete",TEXT,()->act("delete")));
   }
  }else if(!view.isEmpty()){
   l.addView(icon(R.drawable.ic_back,"Back",TEXT,()->show("")));TextView n=t(view,20,TEXT,true);n.setPadding(dp(8),0,0,0);l.addView(n,fill());
   if(view.equals(DELETED))l.addView(button("Empty",MINT,BG,()->{ArrayList<String> ids=new ArrayList<>();for(Items.Item i:items)if(i.deleted())ids.add(i.id());if(!ids.isEmpty())forever(ids);}));
  }else{
   l.setBackground(bg(PANEL,26));l.addView(icon(R.drawable.ic_menu,"Menu",TEXT,this::menu));
   search=new EditText(this);search.setSingleLine(true);search.setTextSize(16);search.setTextColor(TEXT);search.setHintTextColor(MUTED);search.setHint("Search your notes");search.setBackground(null);search.setPadding(dp(6),0,dp(6),0);search.setMinHeight(dp(52));search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);search.setText(query);
   l.addView(search,new LinearLayout.LayoutParams(0,dp(52),1));clear=icon(R.drawable.ic_close,"Clear search",MUTED,()->search.setText(""));clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);l.addView(clear);
   search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void afterTextChanged(Editable e){}public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);limit=PAGE;search.removeCallbacks(renderSoon);search.postDelayed(renderSoon,120);}});
   // Do not open the keyboard until someone taps search.
   list.setFocusableInTouchMode(true);list.requestFocus();
  }
  top.addView(l);
 }
 void refresh(){
  if(list==null)return;
  try{items=Items.all(this);notice=AudioSync.store(this).scan().damaged()>0?"A recording could not be read. Its file has been kept.":"";}catch(Exception e){notice="Recordings could not be read. Nothing has been deleted.";}
  String storage=Notes.prefs(this).getString("storage_warning","");if(!storage.isEmpty())notice=storage;
  haystacks.clear();Set<String> present=new HashSet<>();for(Items.Item i:items)present.add(i.id());
  if(selected.retainAll(present))bar();render();
 }
 private boolean shown(Items.Item i){
  if(view.equals(DELETED))return i.deleted();if(i.deleted())return false;if(view.equals(ARCHIVE))return i.archived();
  boolean searching=!query.trim().isEmpty();
  if(searching)return i.note()!=null&&NoteSearch.matches(haystacks.computeIfAbsent(i.id(),x->NoteSearch.haystack(i.note())),query);
  return !i.archived()&&(view.isEmpty()||view.equals(i.label()));
 }
 private void render(){
  if(list==null)return;list.removeAllViews();
  List<Items.Item> visible=new ArrayList<>();boolean waiting=false;for(Items.Item i:items){if(shown(i))visible.add(i);if(i.note()==null&&!i.deleted())waiting=true;}
  if(!notice.isEmpty()){TextView w=t(notice,14,AMBER,false);w.setPadding(dp(8),dp(4),dp(8),dp(8));list.addView(w);}
  if(view.isEmpty()&&query.isEmpty()&&waiting&&OfflineTranscription.supported(this)&&TranscriptionQueue.mode(this)==TranscriptionQueue.Mode.NONE){
   LinearLayout tip=option("Turn speech into text","Free, and it stays on this phone",()->startActivity(new Intent(this,OfflineSettingsActivity.class)));tip.setBackground(ripple(bg(0xff203b38,16)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(dp(4),dp(4),dp(4),dp(8));list.addView(tip,p);
  }
  if(visible.isEmpty()){TextView e=t(!query.trim().isEmpty()?"No matching notes":view.equals(DELETED)?"Nothing deleted":view.equals(ARCHIVE)?"Nothing archived":"Tap the microphone and speak",17,MUTED,false);e.setGravity(Gravity.CENTER);e.setPadding(dp(24),dp(140),dp(24),0);list.addView(e);return;}
  int columns=getResources().getConfiguration().screenWidthDp>=600?3:2;LinearLayout grid=row();grid.setGravity(Gravity.TOP);LinearLayout[] cols=new LinearLayout[columns];int[] height=new int[columns];
  for(int k=0;k<columns;k++){cols[k]=col();grid.addView(cols[k],fill());}
  for(Items.Item i:visible.subList(0,Math.min(limit,visible.size()))){
   int at=0;for(int k=1;k<columns;k++)if(height[k]<height[at])at=k;
   LinearLayout card=card(i);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(dp(4),dp(4),dp(4),dp(4));cols[at].addView(card,p);
   int text=i.note()==null?20:NoteText.body(i.note()).length();height[at]+=60+Math.min(10,1+text/20)*20;
  }
  list.addView(grid);
  if(visible.size()>limit){TextView more=button("Show older notes",MINT,BG,()->{limit+=PAGE;render();});list.addView(more);}
 }
 private LinearLayout card(Items.Item i){
  LinearLayout l=col();l.setMinimumHeight(dp(56));l.setPadding(dp(14),dp(12),dp(14),dp(12));boolean picked=selected.contains(i.id());var shape=bg(PANEL,16);if(picked)shape.setStroke(dp(3),MINT);l.setBackground(ripple(shape));l.setSelected(picked);
  if(i.note()!=null){
   String title=NoteText.title(i.note());if(!title.isEmpty()){TextView v=t(title,16,TEXT,true);v.setMaxLines(3);v.setEllipsize(TextUtils.TruncateAt.END);l.addView(v);gap(l,4);}
   TextView v=t(NoteText.body(i.note()),15,TEXT,false);v.setMaxLines(9);v.setEllipsize(TextUtils.TruncateAt.END);l.addView(v);
  }else{l.addView(t("Voice note",16,TEXT,true));gap(l,2);l.addView(t(TranscriptionQueue.status(this,i.id()),14,MUTED,false));}
  if(i.clip()!=null||!i.label().isEmpty()){
   gap(l,8);LinearLayout foot=row();
   if(i.clip()!=null){ImageView p=new ImageView(this);p.setImageResource(R.drawable.ic_play);p.setColorFilter(MINT);foot.addView(p,new LinearLayout.LayoutParams(dp(16),dp(16)));TextView d=t(duration(i.clip()),13,MINT,false);d.setPadding(dp(3),0,dp(10),0);foot.addView(d);}
   if(!i.label().isEmpty())foot.addView(t(i.label(),13,MUTED,false));l.addView(foot);
  }
  l.setFocusable(true);l.setOnLongClickListener(v->{select(i.id());return true;});
  l.setOnClickListener(v->{if(!selected.isEmpty())select(i.id());else if(i.deleted())recover(i);else open(i.id());});return l;
 }
 private void select(String id){if(id==null)selected.clear();else if(!selected.remove(id))selected.add(id);bar();render();}
 private void recover(Items.Item i){
  new AlertDialog.Builder(this).setMessage(i.note()==null?"Voice note · "+duration(i.clip()):NoteText.body(i.note())).setPositiveButton("Restore",(d,w)->{Items.delete(this,i.id(),false);refresh();}).setNegativeButton("Delete forever",(d,w)->forever(List.of(i.id()))).show();
 }
 private void act(String what){ArrayList<String> ids=new ArrayList<>(selected);selected.clear();bar();act(what,ids);}
 private void act(String what,List<String> ids){
  try{for(String id:ids)apply(what,id);}catch(RuntimeException e){toast("Could not save that change. Please try again.");refresh();return;}
  refresh();String back=switch(what){case "delete"->"restore";case "archive"->"unarchive";case "unarchive"->"archive";default->"";};if(back.isEmpty())return;
  offerUndo((ids.size()==1?"Note ":ids.size()+" notes ")+(what.equals("delete")?"deleted":what.equals("archive")?"archived":"moved back"),()->{for(String id:ids)apply(back,id);refresh();});
 }
 private void apply(String what,String id){switch(what){case "delete"->Items.delete(this,id,true);case "restore"->Items.delete(this,id,false);case "archive"->Items.archive(this,id,true);case "unarchive"->Items.archive(this,id,false);default->{}}}
 private void forever(List<String> ids){
  ask(ids.size()==1?"Delete forever?":"Delete "+ids.size()+" notes forever?","The text and recording will be removed from this phone. This can’t be undone. Copies on your watch or in backups are not affected.").setPositiveButton("Delete forever",(d,w)->{
   try{Items.erase(this,ids);}catch(Exception e){toast("Could not delete everything. Please try again.");}selected.clear();bar();refresh();}).show();
 }
 private void offerUndo(String message,Runnable back){
  if(undo!=null)frame.removeView(undo);LinearLayout l=row();l.setPadding(dp(18),dp(4),dp(6),dp(4));l.setBackground(bg(0xff33475f,14));l.addView(t(message,15,TEXT,false),fill());View bar=l;
  l.addView(button("Undo",MINT,0xff33475f,()->{frame.removeView(bar);try{back.run();}catch(RuntimeException e){toast("Could not undo. Look in Deleted or Archive.");}}));
  FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);p.setMargins(dp(12),0,dp(12),dp(88));frame.addView(l,p);undo=l;l.announceForAccessibility(message);l.postDelayed(()->frame.removeView(bar),7000);
 }
 private void menu(){
  Dialog d=new Dialog(this);LinearLayout l=col();l.setPadding(0,dp(12),0,dp(16));l.setBackground(bg(PANEL,24));
  TreeSet<String> labels=new TreeSet<>();for(Items.Item i:items)if(!i.deleted()&&!i.archived()&&!i.label().isEmpty())labels.add(i.label());
  for(String label:labels)l.addView(option(label,"",()->{d.dismiss();show(label);}));
  if(!labels.isEmpty()){View line=new View(this);line.setBackgroundColor(LINE);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(dp(20),dp(6),dp(20),dp(6));l.addView(line,p);}
  l.addView(option(ARCHIVE,"",()->{d.dismiss();show(ARCHIVE);}));l.addView(option(DELETED,"",()->{d.dismiss();show(DELETED);}));l.addView(option("Settings","",()->{d.dismiss();startActivity(new Intent(this,SettingsActivity.class));}));
  d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(l);Window w=d.getWindow();w.setBackgroundDrawable(null);w.setGravity(Gravity.TOP|Gravity.START);WindowManager.LayoutParams p=w.getAttributes();p.width=dp(250);p.x=dp(12);p.y=dp(8);w.setAttributes(p);d.show();
 }
 private void open(String id){startActivityForResult(new Intent(this,NoteActivity.class).putExtra("id",id),NOTE);}
 void speak(){startActivity(new Intent(this,RecorderActivity.class));}

 // ---- Watch ----
 void watchUi(){
  LinearLayout root=col();root.setBackgroundColor(BG);root.setGravity(Gravity.CENTER);root.setPadding(dp(24),dp(12),dp(24),dp(12));ScrollView watchScroll=new ScrollView(this);watchScroll.setFillViewport(true);watchScroll.setBackgroundColor(BG);watchScroll.addView(root);setContentView(watchScroll);
  JSONArray a=Notes.all(this);int waiting=0;JSONObject last=null;for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n==null)continue;if("Waiting for phone".equals(n.optString("sync")))waiting++;if(last==null||n.optLong("created")>last.optLong("created"))last=n;}
  TextView name=t("POCKET",11,MINT,true);name.setGravity(Gravity.CENTER);root.addView(name);
  gap(root,7);
  FrameLayout circle=new FrameLayout(this);circle.setBackground(bg(MINT,100));ImageView image=new ImageView(this);image.setImageResource(R.drawable.ic_mic);image.setColorFilter(BG);FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER);circle.addView(image,params);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(72),dp(72));p.gravity=Gravity.CENTER;root.addView(circle,p);circle.setContentDescription("Record voice note");circle.setOnClickListener(v->speak());circle.setFocusable(true);
  gap(root,6);TextView tap=t("Tap to speak",13,TEXT,true);tap.setGravity(Gravity.CENTER);root.addView(tap);
  gap(root,6);
  int audioWaiting=0,audioTotal=0;try{for(AudioStore.Clip clip:AudioSync.store(this).list()){audioTotal++;if(!AudioSync.delivered(this,clip.id()))audioWaiting++;}}catch(Exception ignored){}
  int pending=waiting+audioWaiting;String captureState=pending>0?pending+" waiting for phone":audioTotal>0?"Audio saved on watch":last!=null?last.optString("sync","Saved"):"Ready to capture";
  TextView status=t(captureState,11,pending>0?AMBER:MUTED,false);status.setGravity(Gravity.CENTER);root.addView(status);
  LinearLayout links=row();TextView recordings=t("Recordings",12,MINT,true);recordings.setGravity(Gravity.CENTER);recordings.setMinHeight(dp(40));recordings.setPadding(0,dp(8),0,dp(8));recordings.setOnClickListener(v->recordings());recordings.setFocusable(true);links.addView(recordings,new LinearLayout.LayoutParams(0,-2,1));TextView quick=t("Dictate",12,MINT,true);quick.setGravity(Gravity.CENTER);quick.setMinHeight(dp(40));quick.setPadding(0,dp(8),0,dp(8));quick.setOnClickListener(v->dictate());quick.setFocusable(true);links.addView(quick,new LinearLayout.LayoutParams(0,-2,1));root.addView(links);
  if(last!=null){TextView history=t("History · "+a.length(),11,MINT,true);history.setGravity(Gravity.CENTER);history.setPadding(0,dp(5),0,0);history.setOnClickListener(v->watchHistory());root.addView(history);}
 
 }
 void watchHistory(){
  JSONArray a=Notes.all(this);ArrayList<JSONObject> recent=new ArrayList<>();for(int i=0;i<a.length();i++){JSONObject n=a.optJSONObject(i);if(n!=null&&!n.optBoolean("deleted"))recent.add(n);}recent.sort((x,y)->Long.compare(y.optLong("created"),x.optLong("created")));
  String[] lines=new String[Math.min(10,recent.size())];for(int i=0;i<lines.length;i++){JSONObject n=recent.get(i);lines[i]=n.optString("title")+" · "+n.optString("sync");}
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Recent notes").setItems(lines,(dialog,i)->new AlertDialog.Builder(this).setMessage(recent.get(i).optString("original")).setPositiveButton("OK",null).show()).setPositiveButton("Retry pending",(x,y)->{Notes.retry(this);Toast.makeText(this,"Retrying pending notes",Toast.LENGTH_SHORT).show();}).setNeutralButton("Resend all",(x,y)->new AlertDialog.Builder(this).setTitle("Restore to phone?").setMessage("Use this after changing phones or reinstalling Pocket. All watch transcripts will be resent; the phone keeps matching notes only once.").setPositiveButton("Resend",(z,w)->Notes.resendHistory(this)).setNegativeButton("Cancel",null).show()).setNegativeButton("Close",null).create();d.show();
 }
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
  try{Notes.saveCapture(this,id,raw.trim());}catch(Exception e){return false;}
  try{watchUi();}catch(Exception ignored){}
  Toast.makeText(this,"Saved · sending to phone",Toast.LENGTH_SHORT).show();return true;
 }
 @Override public void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(request==NOTE){if(result==RESULT_OK&&data!=null){String id=data.getStringExtra("id"),did=data.getStringExtra("did");refresh();offerUndo("deleted".equals(did)?"Note deleted":"Note archived",()->{apply("deleted".equals(did)?"restore":"unarchive",id);refresh();});}return;}
  if(request==SPEECH){listening=false;if(result==RESULT_OK&&data!=null){ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty()&&words.get(0)!=null&&!words.get(0).trim().isEmpty()){String id=UUID.randomUUID().toString();if(!save(words.get(0),id))manual(words.get(0),id);}else Toast.makeText(this,"No speech captured",Toast.LENGTH_SHORT).show();}else Toast.makeText(this,"No note saved",Toast.LENGTH_SHORT).show();return;}
 }
}
