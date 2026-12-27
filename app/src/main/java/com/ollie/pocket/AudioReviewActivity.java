package com.ollie.pocket;

import android.app.*;
import android.content.*;
import android.media.MediaPlayer;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONObject;

/** Recording archive and recovery surface, independent of transcript list. */
public final class AudioReviewActivity extends Activity {
 private LinearLayout list;private boolean watch,registered,openedRecording;private String exportId="";
 private MediaPlayer player;private File playFile;
 private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){refresh();}};
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);watch=Notes.isWatch(this);if(b!=null)exportId=b.getString("exportId","");
  LinearLayout base=new LinearLayout(this);base.setOrientation(LinearLayout.VERTICAL);base.setPadding(dp(watch?20:16),dp(10),dp(watch?20:16),dp(10));base.setBackgroundColor(MainActivity.BG);
  TextView header=label("Recordings",watch?19:26,MainActivity.TEXT);header.setGravity(Gravity.CENTER_HORIZONTAL);base.addView(header);
  list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);base.addView(list);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(MainActivity.BG);scroll.addView(base);setContentView(scroll);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(Notes.ACTION),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,new IntentFilter(Notes.ACTION));registered=true;
 }
 @Override protected void onResume(){super.onResume();if(!watch)AudioSync.retry(this,false);refresh();if(!openedRecording){openedRecording=true;String id=getIntent().getStringExtra("recording_id");if(AudioStore.validId(id))try{AudioStore.Clip clip=AudioSync.store(this).get(id);if(clip!=null)details(clip);}catch(Exception ignored){}}}
 @Override protected void onPause(){stopPlayback();super.onPause();}
 @Override protected void onDestroy(){if(registered)unregisterReceiver(receiver);stopPlayback();super.onDestroy();}
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("exportId",exportId);}
 private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(5),0,dp(5));return t;}
 private Button button(String text,Runnable run){Button b=new Button(this);b.setText(text);b.setOnClickListener(v->run.run());return b;}
 private void refresh(){
  if(list==null)return;list.removeAllViews();
  try{
   AudioStore.Scan scan=AudioSync.store(this).scan();List<AudioStore.Clip> clips=scan.clips();
   if(scan.damaged()>0)list.addView(label(scan.damaged()+" damaged recording file(s) retained for recovery.",13,0xfff4cb87));
   if(!watch&&OfflineTranscription.supported(this)){OfflineModelStore.Language selected=OfflineTranscription.selected(this);boolean ready=OfflineTranscription.ready(this,selected);list.addView(button(ready?"Offline transcription · "+selected.label:"Set up free offline transcription",()->startActivity(new Intent(this,OfflineSettingsActivity.class))));}
   if(clips.isEmpty()){list.addView(label("No saved recordings",14,MainActivity.MUTED));list.addView(button("Back",this::finish));return;}
   list.addView(label(watch?"Recordings stay on watch until you delete them.":"Recordings stay on this phone until you delete them. Tap one to listen, transcribe, or export.",13,MainActivity.MUTED));
   String scheduleError=Notes.prefs(this).getString("audio_schedule_error","");if(!watch&&!scheduleError.isEmpty())list.addView(label(scheduleError,12,0xfff4cb87));
   String error=Notes.prefs(this).getString("audio_store_error","");if(!error.isEmpty())list.addView(label(error,12,0xfff4cb87));
   for(AudioStore.Clip clip:clips){
    JSONObject note=Notes.get(this,clip.id());String state=watch?(AudioSync.delivered(this,clip.id())?"Delivered":"Waiting for phone"):note!=null?(note.optBoolean("deleted")?"Transcript deleted":note.optBoolean("transcript_review")?"Review transcript":"Transcribed"):AudioTranscription.busy(clip.id())?"Transcribing…":(AudioTranscription.failure(this,clip.id()).isEmpty()&&OfflineTranscription.failure(this,clip.id()).isEmpty())?(TranscriptionQueue.mode(this)!=TranscriptionQueue.Mode.NONE?"Waiting for automatic transcription":"Awaiting transcript"):"Needs retry";
    String date=new SimpleDateFormat("d MMM · HH:mm",Locale.UK).format(new Date(clip.created()));
    String title=note==null?"Voice recording":note.optString("title","Voice recording");
    if(!watch&&note==null&&!AudioTranscription.busy(clip.id())){String err=OfflineTranscription.readableFailure(this,clip.id());if(err.isEmpty())err=AudioTranscription.failure(this,clip.id());if(!err.isEmpty())state=err;}
    Button b=button(title+"\n"+date+" · "+clip.seconds()+"s\n"+state,()->details(clip));b.setAllCaps(false);list.addView(b);
   }
   if(!watch&&TranscriptionQueue.mode(this)!=TranscriptionQueue.Mode.NONE)list.addView(button("Check queued recordings",()->{AudioSync.retry(this,false);refresh();}));
   if(watch){list.addView(button("Retry to phone",()->{AudioSync.retry(this,false);Toast.makeText(this,"Retry queued",Toast.LENGTH_SHORT).show();}));list.addView(button("Restore to phone",()->new AlertDialog.Builder(this).setMessage("Resend all recordings to the paired phone? Existing matching recordings will not be duplicated.").setPositiveButton("Resend",(d,w)->AudioSync.retry(this,true)).setNegativeButton("Cancel",null).show()));}
   list.addView(button("Back",this::finish));
  }catch(Exception e){list.addView(label("Could not read recordings. Original files have not been deleted.",14,0xfff4cb87));list.addView(button("Back",this::finish));}
 }
 private void details(AudioStore.Clip clip){
  stopPlayback();JSONObject note=Notes.get(this,clip.id());ArrayList<String> actions=new ArrayList<>();actions.add("Play recording");
  if(!watch&&note==null){if(OfflineTranscription.supported(this)){for(OfflineModelStore.Language lang:OfflineModelStore.Language.values())if(OfflineTranscription.ready(this,lang))actions.add("Transcribe offline · "+lang.label);actions.add("Offline transcription setup");}actions.add("Transcribe with AI");actions.add("Enter transcript manually");}
  if(!watch&&note!=null&&!note.optBoolean("deleted"))actions.add("Review / correct transcript");
  if(!watch)actions.add("Export WAV");
  if(watch&&!AudioSync.delivered(this,clip.id()))actions.add("Retry to phone");
  actions.add("Delete local recording");
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Voice recording · "+clip.seconds()+"s").setItems(actions.toArray(new String[0]),(dialog,i)->{
   String action=actions.get(i);if(action.startsWith("Transcribe offline · ")){for(OfflineModelStore.Language lang:OfflineModelStore.Language.values())if(action.endsWith("· "+lang.label)){OfflineTranscription.maybe(this,clip,lang,true);refresh();return;}}
   switch(action){
    case "Offline transcription setup":startActivity(new Intent(this,OfflineSettingsActivity.class));break;
    case "Play recording":play(clip);break;
    case "Transcribe with AI":
     if(!AiCleanup.hasKey(this)){new AlertDialog.Builder(this).setMessage("Add your OpenAI API key in Pocket settings. The recording is safely stored. You can also enter a transcript manually.").setPositiveButton("OK",null).show();break;}
     new AlertDialog.Builder(this).setMessage("Send this recording to OpenAI for transcription? API usage is billed separately. Do not send sensitive recordings without permission.").setPositiveButton("Transcribe",(a,b)->{AudioTranscription.maybe(this,clip,true);refresh();}).setNegativeButton("Cancel",null).show();break;
    case "Enter transcript manually":manual(clip);break;
    case "Review / correct transcript":correct(clip);break;
    case "Export WAV":exportId=clip.id();try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("audio/wav").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Pocket-recording-"+clip.id()+".wav"),63);}catch(ActivityNotFoundException e){Toast.makeText(this,"File export unavailable",Toast.LENGTH_LONG).show();}break;
    case "Retry to phone":AudioSync.send(this,clip);break;
    case "Delete local recording":new AlertDialog.Builder(this).setTitle("Delete recording?").setMessage(watch?"This removes the watch copy. Any audio already delivered to the phone remains there. Undelivered audio may be lost.":"This permanently removes the local audio. Any saved transcript is kept.").setPositiveButton("Delete",(a,b)->{try{AudioSync.delete(this,clip.id());refresh();}catch(Exception e){Toast.makeText(this,"Could not delete recording",Toast.LENGTH_LONG).show();}}).setNegativeButton("Cancel",null).show();break;
   }
  }).setNegativeButton("Close",null).create();d.show();
 }
 private void correct(AudioStore.Clip clip){
  JSONObject note=Notes.get(this,clip.id());if(note==null||note.optBoolean("deleted"))return;
  EditText field=new EditText(this);field.setMinLines(4);field.setText(TranscriptReview.effective(note));field.setSelection(field.getText().length());
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Confirm or correct transcript").setMessage("Check the words against the recording. Saving will refile this note from the confirmed text. The original recognition and audio are retained.").setView(field).setPositiveButton("Confirm & organise",null).setNeutralButton("Listen",(a,b)->play(clip)).setNegativeButton("Cancel",null).create();
  d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String raw=field.getText().toString();try{if(!TranscriptReview.confirm(this,clip.id(),raw)){field.setError("Note is no longer available");return;}d.dismiss();refresh();}catch(Exception e){field.setError("Enter 1–12,000 characters; recording retained");}}));d.show();
 }
 private void manual(AudioStore.Clip clip){
  EditText field=new EditText(this);field.setMinLines(3);field.setHint("Enter the words from this recording");
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Add transcript").setView(field).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();
  d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String raw=field.getText().toString().trim();if(raw.isEmpty()||raw.length()>Notes.MAX_TRANSCRIPT){field.setError("Enter 1–12,000 characters");return;}try{if(!AudioTranscription.saveText(this,clip,raw))Toast.makeText(this,"Recording unavailable or a transcript already exists",Toast.LENGTH_LONG).show();d.dismiss();refresh();}catch(Exception e){field.setError("Could not save; audio is still here");}}));d.show();
 }
 private void play(AudioStore.Clip clip){
  try{
   stopPlayback();playFile=File.createTempFile("pocket-play-",".wav",getCacheDir());try(OutputStream out=new FileOutputStream(playFile)){AudioStore.wav(clip,out);}
   player=new MediaPlayer();player.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());player.setDataSource(playFile.getAbsolutePath());player.setOnPreparedListener(p->{if(player==p)p.start();});player.setOnCompletionListener(p->stopPlayback());player.setOnErrorListener((p,a,b)->{stopPlayback();Toast.makeText(this,"Playback failed; audio is retained",Toast.LENGTH_LONG).show();return true;});
   AlertDialog d=new AlertDialog.Builder(this).setMessage("Playing your recording").setPositiveButton("Stop",(a,b)->stopPlayback()).create();d.setOnDismissListener(x->stopPlayback());d.show();player.prepareAsync();
  }catch(Exception e){stopPlayback();Toast.makeText(this,"Cannot play recording",Toast.LENGTH_LONG).show();}
 }
 private void stopPlayback(){if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}if(playFile!=null){playFile.delete();playFile=null;}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(request==63&&result==RESULT_OK&&data!=null&&data.getData()!=null&&AudioStore.validId(exportId)){try{AudioStore.Clip clip=AudioSync.store(this).get(exportId);if(clip==null)throw new IOException();try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException();AudioStore.wav(clip,out);}Toast.makeText(this,"Recording exported",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Could not export audio; original retained",Toast.LENGTH_LONG).show();}}exportId="";
 }
}
