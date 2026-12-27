package com.ollie.pocket;

import android.app.*;
import android.content.*;
import android.media.MediaPlayer;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONObject;

/** One note, full screen: recording and words together. There is no Save button; leaving saves. */
public final class NoteActivity extends Screen {
 private static final int EXPORT=63;
 private String id;private boolean gone,binding,failed;
 private String savedTitle="",savedBody="";
 private EditText title,body;private LinearLayout audio;private TextView date,elapsed;private ImageView play;private ProgressBar bar;
 private JSONObject note;private AudioStore.Clip clip;
 private MediaPlayer player;private File playing;private final Handler clock=new Handler(Looper.getMainLooper());

 @Override public void onCreate(Bundle b){
  super.onCreate(b);String asked=getIntent().getStringExtra("id");boolean fresh=asked==null||!Notes.validId(asked);
  id=b!=null?b.getString("id"):fresh?UUID.randomUUID().toString():asked;
  LinearLayout root=col();root.setBackgroundColor(BG);LinearLayout top=row();top.setPadding(dp(4),dp(4),dp(4),dp(4));
  top.addView(icon(R.drawable.ic_back,"Back",TEXT,this::onBackPressed));top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
  top.addView(icon(R.drawable.ic_archive,"Archive",TEXT,this::archive));top.addView(icon(R.drawable.ic_delete,"Delete",TEXT,this::delete));ImageView more=icon(R.drawable.ic_more,"More",TEXT,()->{});more.setOnClickListener(this::more);top.addView(more);root.addView(top);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout page=col();page.setPadding(dp(20),dp(4),dp(20),dp(20));
  audio=col();page.addView(audio);
  title=field("Title",22,200);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));page.addView(title);
  body=field("Note",17,Notes.MAX_TRANSCRIPT);body.setGravity(Gravity.TOP);body.setLineSpacing(0,1.2f);body.setMinHeight(dp(200));page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  date=t("",13,MUTED,false);date.setPadding(0,dp(12),0,0);page.addView(date);
  scroll.addView(page);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
  if(!load()){finish();return;}
  if(b!=null){binding=true;title.setText(b.getString("title"));body.setText(b.getString("body"));binding=false;}
  if(fresh&&b==null){body.requestFocus();getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
  else{page.setFocusableInTouchMode(true);page.requestFocus();}
 }
 private EditText field(String hint,int size,int max){
  EditText e=new EditText(this);e.setHint(hint);e.setHintTextColor(MUTED);e.setTextColor(TEXT);e.setTextSize(size);e.setBackground(null);e.setPadding(0,dp(10),0,dp(10));
  e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_AUTO_CORRECT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
  e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}public void afterTextChanged(Editable s){
   if(binding||gone)return;NoteText.draft(NoteActivity.this,id,title.getText().toString(),body.getText().toString());if(s.length()==max)toast("This note is full");}});
  return e;
 }
 private boolean dirty(){return !title.getText().toString().trim().equals(savedTitle)||!body.getText().toString().trim().equals(savedBody);}
 /** Returns false when the note no longer exists as something to edit. */
 private boolean load(){
  note=Notes.get(this,id);try{clip=AudioSync.store(this).get(id);}catch(IOException e){clip=null;}
  if(note!=null&&note.optBoolean("deleted"))return false;
  String t=note==null?"":NoteText.title(note).trim(),b=note==null?"":NoteText.body(note).trim();
  // Words arriving from the recogniser fill an untouched note. They never replace something being typed.
  if(!dirty()&&(!t.equals(savedTitle)||!b.equals(savedBody))){binding=true;title.setText(t);body.setText(b);binding=false;savedTitle=t;savedBody=b;}
  drawAudio();
  long when=note!=null?note.optLong("created"):clip!=null?clip.created():0;
  date.setText(when==0?"":new SimpleDateFormat("d MMM yyyy, HH:mm",Locale.UK).format(new Date(when))+("Watch".equals(note==null?"":note.optString("source"))?" · from your watch":""));
  return true;
 }
 @Override void changed(){if(!gone&&!isFinishing()&&!load())finish();}

 private void drawAudio(){
  if(player!=null)return;audio.removeAllViews();if(clip==null){body.setHint("Note");return;}
  LinearLayout l=row();l.setPadding(dp(4),dp(4),dp(16),dp(4));l.setBackground(bg(PANEL,28));play=icon(R.drawable.ic_play,"Play recording",MINT,this::toggle);l.addView(play);
  bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(16),1);p.setMargins(dp(6),0,dp(12),0);l.addView(bar,p);
  elapsed=t(duration(clip),14,TEXT,false);l.addView(elapsed);audio.addView(l);
  body.setHint(note==null?"Add your own words, or wait for the text":"Note");if(note!=null)return;
  boolean off=TranscriptionQueue.mode(this)==TranscriptionQueue.Mode.NONE,stuck=!OfflineTranscription.failure(this,id).isEmpty()||!AudioTranscription.failure(this,id).isEmpty();
  LinearLayout s=row();s.setPadding(dp(4),dp(6),0,0);s.addView(t(TranscriptionQueue.status(this,id),14,MUTED,false),fill());
  if(!AudioTranscription.busy(id)){
   if(off&&OfflineTranscription.supported(this))s.addView(button("Get text",MINT,BG,()->startActivity(new Intent(this,OfflineSettingsActivity.class))));
   else if(stuck&&OfflineTranscription.ready(this,OfflineTranscription.selected(this)))s.addView(button("Try again",MINT,BG,()->{OfflineTranscription.maybe(this,clip,OfflineTranscription.selected(this),true);load();}));
  }
  audio.addView(s);
 }
 /** Saves only real changes. On failure the typed text stays on screen and in the draft. */
 private boolean flush(){
  if(gone)return true;String t=title.getText().toString().trim(),b=body.getText().toString().trim();
  if(!dirty()){NoteText.clearDraft(this);return true;}
  try{NoteText.save(this,id,t,b);savedTitle=t;savedBody=b;failed=false;NoteText.clearDraft(this);return true;}
  catch(IOException|RuntimeException e){NoteText.draft(this,id,t,b);if(!failed)toast("Not saved yet. Your text is still here.");failed=true;return false;}
 }
 @Override protected void onPause(){stopPlayback();if(!flush())toast("Pocket will try saving this again when you reopen it.");super.onPause();}
 @Override protected void onSaveInstanceState(Bundle s){super.onSaveInstanceState(s);s.putString("id",id);s.putString("title",title.getText().toString());s.putString("body",body.getText().toString());}
 @Override public void onBackPressed(){
  if(!flush())return;
  JSONObject now=Notes.get(this,id);if(now!=null&&now.optBoolean("deleted")){leave("deleted");return;}// emptied
  super.onBackPressed();
 }
 private void leave(String did){gone=true;stopPlayback();NoteText.clearDraft(this);setResult(RESULT_OK,new Intent().putExtra("id",id).putExtra("did",did));finish();}
 private void delete(){
  boolean blank=title.getText().toString().trim().isEmpty()&&body.getText().toString().trim().isEmpty();
  if(blank&&Notes.get(this,id)==null&&clip==null){gone=true;NoteText.clearDraft(this);finish();return;}
  if(!flush())return;
  try{Items.delete(this,id,true);leave("deleted");}catch(RuntimeException e){toast("Could not delete. Please try again.");}
 }
 private void archive(){
  if(!flush())return;JSONObject now=Notes.get(this,id);if(now==null){toast(clip==null?"Nothing to archive yet":"Archive works once this note has text");return;}
  try{boolean done=now.optBoolean("done");gone=true;Items.archive(this,id,!done);if(done){finish();return;}leave("archived");}catch(RuntimeException e){gone=false;toast("Could not archive. Please try again.");}
 }
 private void more(View anchor){
  if(!flush())return;load();PopupMenu m=new PopupMenu(this,anchor);LinkedHashMap<String,Runnable> a=new LinkedHashMap<>();
  if(note!=null){a.put("Label",this::label);a.put("Share",this::share);if(!note.optString("corrected").isEmpty())a.put("Show original words",()->new AlertDialog.Builder(this).setTitle("Original words").setMessage(note.optString("original")).setPositiveButton("OK",null).show());}
  if(clip!=null){a.put("Save audio file",()->{try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("audio/wav").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Pocket-"+new SimpleDateFormat("yyyy-MM-dd-HHmm",Locale.ROOT).format(new Date(clip.created()))+".wav"),EXPORT);}catch(ActivityNotFoundException e){toast("No file picker available");}});
   if(note==null&&AiCleanup.hasKey(this)&&!AudioTranscription.busy(id))a.put("Get text with OpenAI",()->ask("Send this recording to OpenAI?","It is billed to your own OpenAI account. Don’t send anything confidential.").setPositiveButton("Send",(d,w)->{AudioTranscription.maybe(this,clip,true);load();}).show());}
  if(a.isEmpty())return;for(String s:a.keySet())m.getMenu().add(s);m.setOnMenuItemClickListener(i->{a.get(i.getTitle().toString()).run();return true;});m.show();
 }
 private void label(){
  String[] names=Organizer.GROUPS.clone(),shown=names.clone();shown[0]="No label";int at=Math.max(0,Arrays.asList(names).indexOf(note.optString("category","Inbox")));
  new AlertDialog.Builder(this).setTitle("Label").setSingleChoiceItems(shown,at,(d,i)->{try{Notes.update(this,id,n->{Notes.set(n,"category",names[i]);NoteText.accepted(n);});d.dismiss();}catch(RuntimeException e){toast("Could not save the label");}}).show();
 }
 private void share(){
  String t=NoteText.title(note),b=NoteText.body(note);startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,t.isEmpty()?b:t+"\n\n"+b),"Share note"));
 }

 private void toggle(){
  if(player!=null){try{if(player.isPlaying()){player.pause();face(false);}else{player.start();face(true);tick();}}catch(IllegalStateException e){stopPlayback();}return;}
  try{
   playing=File.createTempFile("pocket-play-",".wav",getCacheDir());try(OutputStream out=new FileOutputStream(playing)){AudioStore.wav(clip,out);}
   player=new MediaPlayer();player.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());player.setDataSource(playing.getAbsolutePath());
   player.setOnCompletionListener(p->stopPlayback());player.setOnErrorListener((p,a,b)->{stopPlayback();toast("Could not play this. The recording is still saved.");return true;});player.prepare();player.start();face(true);tick();
  }catch(Exception e){stopPlayback();toast("Could not play this. The recording is still saved.");}
 }
 private void face(boolean on){play.setImageResource(on?R.drawable.ic_pause:R.drawable.ic_play);play.setContentDescription(on?"Pause":"Play recording");}
 private void tick(){if(player==null)return;try{int at=player.getCurrentPosition(),all=Math.max(1,player.getDuration());bar.setProgress(at*1000/all);elapsed.setText(String.format(Locale.ROOT,"%d:%02d",at/60000,at/1000%60));if(player.isPlaying())clock.postDelayed(this::tick,100);}catch(IllegalStateException ignored){}}
 private void stopPlayback(){clock.removeCallbacksAndMessages(null);if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}if(playing!=null){playing.delete();playing=null;}if(play!=null&&clip!=null){face(false);bar.setProgress(0);elapsed.setText(duration(clip));}}
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(request!=EXPORT||result!=RESULT_OK||data==null||data.getData()==null)return;
  try{AudioStore.Clip c=AudioSync.store(this).get(id);if(c==null)throw new IOException();try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){if(out==null)throw new IOException();AudioStore.wav(c,out);}toast("Audio file saved");}catch(Exception e){toast("Could not save the file. The recording is still here.");}
 }
}
