package com.ollie.pocket;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;
import java.io.*;

/** Three things most people need, then everything optional under Advanced. */
public final class SettingsActivity extends Screen {
 private static final int EXPORT=12,IMPORT=13,BACKUP=14;private boolean advanced;
 @Override public void onCreate(Bundle b){super.onCreate(b);advanced=b!=null&&b.getBoolean("advanced");draw();}
 @Override protected void onSaveInstanceState(Bundle s){super.onSaveInstanceState(s);s.putBoolean("advanced",advanced);}
 @Override protected void onResume(){super.onResume();draw();}
 @Override void changed(){draw();}
 private void draw(){
  LinearLayout l=page("Settings");
  OfflineModelStore.Language lang=OfflineTranscription.selected(this);boolean on=OfflineTranscription.preferred(this)&&lang!=null;
  l.addView(option("Speech to text",on?lang.label+(OfflineTranscription.ready(this,lang)?", on this phone":", download needed"):AudioTranscription.auto(this)?"OpenAI":"Off",()->startActivity(new Intent(this,OfflineSettingsActivity.class))));
  l.addView(option("Back up","Save all notes and recordings to one file",()->create("application/zip","Pocket-backup-"+new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date())+".zip",BACKUP)));
  l.addView(option("Restore","Add notes from a backup file",()->pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),IMPORT)));
  if(!advanced){l.addView(option("Advanced","",()->{advanced=true;draw();}));return;}
  TextView head=t("Advanced",14,MINT,true);head.setPadding(dp(20),dp(20),dp(20),dp(4));l.addView(head);
  l.addView(option("Using a watch","How notes reach this phone",()->new AlertDialog.Builder(this).setTitle("Using a watch").setMessage("Install Pocket on your watch from the same build as this phone. Tap the microphone on the watch and speak. The note appears here once the watch is connected.\n\nFor faster recording, add the Capture widget or the Quick Settings tile.").setPositiveButton("OK",null).show()));
  l.addView(option("OpenAI",AiCleanup.hasKey(this)?"Key added":"Off. Needs your own paid key",this::aiSettings));
  l.addView(option("Export text only","JSON file, without recordings",()->create("application/json","Pocket-notes.json",EXPORT)));
  l.addView(option("Web inbox",Notes.prefs(this).getString("web_inbox_url","").isEmpty()?"Not set up":"Open",this::openWebInbox));
  if(!Notes.prefs(this).getString("web_inbox_url","").isEmpty())l.addView(option("Change web inbox address","",this::configureWebInbox));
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
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("OpenAI").setView(scroll).setNegativeButton("Cancel",null).setNeutralButton("Remove key",(d,w)->{try{AiCleanup.save(this,"");}catch(Exception ignored){}}).setPositiveButton("Save",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
   if(!key.getText().toString().trim().isEmpty())AiCleanup.save(this,key.getText().toString());
   if((cleanup.isChecked()||audio.isChecked())&&!AiCleanup.hasKey(this)){key.setError("Enter an API key first");return;}
   if(!Notes.prefs(this).edit().putBoolean("ai_cleanup_enabled",cleanup.isChecked()).putBoolean("audio_auto",audio.isChecked()).commit())throw new IOException("Settings could not be saved");
   AiCleanup.pending(this);AudioSync.retry(this,false);dialog.dismiss();
  }catch(Exception e){key.setError("Could not save settings");}}));dialog.show();
 }
 @Override public void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
  if(result==RESULT_OK&&data!=null&&data.getData()!=null)files(request,data.getData());
 }
}
