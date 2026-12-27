package com.ollie.pocket;

import android.content.*;
import java.io.IOException;
import org.json.JSONObject;

/** What the note screen shows and how it saves itself. The first captured wording is always kept in "original". */
final class NoteText {
 /** A title someone chose. Blank when Pocket only derived one from the text, so cards do not say everything twice. */
 static String title(JSONObject n){
  String title=n.optString("title");
  if(n.has("titled"))return n.optBoolean("titled")?title:"";
  if("AI".equals(n.optString("treatment")))return title;
  for(String text:new String[]{n.optString("original"),TranscriptReview.effective(n)})if(!text.trim().isEmpty()&&title.equals(Organizer.organize(text).title()))return "";
  return title;
 }
 static String body(JSONObject n){return TranscriptReview.effective(n);}

 /** Merge an edit into the latest record. Opening and closing a note without a change alters nothing. */
 static boolean apply(JSONObject n,String title,String body){
  String text=body.trim(),name=title.trim();if(text.isEmpty()){text=name;name="";}
  if(text.isEmpty())return false;
  boolean words=!text.equals(body(n).trim()),heading=!name.equals(title(n));
  if(!words&&!heading)return false;
  if(words)TranscriptReview.correct(n,text);
  if(name.isEmpty())Notes.set(n,"title",Organizer.organize(text).title());else Notes.set(n,"title",name);
  Notes.set(n,"titled",!name.isEmpty());accepted(n);return true;
 }
 /** Someone has read and changed it, so it is no longer an unchecked machine transcript. */
 static void accepted(JSONObject n){for(String flag:new String[]{"transcript_review","suspect_transcript","review"})Notes.set(n,flag,false);Notes.set(n,"treatment","Edited");}

 /** Create, update or (when emptied) move to Deleted. Safe to repeat with the same input. */
 static void save(Context c,String id,String title,String body)throws IOException{
  synchronized(Notes.class){
   JSONObject n=Notes.get(c,id);AudioStore.Clip clip=AudioSync.store(c).get(id);
   String text=body.trim().isEmpty()?title.trim():body.trim();
   if(text.isEmpty()){if(n!=null&&clip==null&&!n.optBoolean("deleted"))Items.delete(c,id,true);return;}
   if(n!=null&&n.optBoolean("erased"))return;
   if(n==null){
    if(clip!=null){if(!AudioTranscription.saveText(c,clip,text))throw new IOException("Not saved");}
    else AiCleanup.maybe(c,Notes.saveCapture(c,id,text));
    if(body.trim().isEmpty()||title.trim().isEmpty())return;
   }
   JSONObject latest=Notes.get(c,id);
   if(latest!=null&&apply(latest,title,body))Notes.update(c,id,x->apply(x,title,body));
  }
 }

 // Every keystroke goes to a small separate file, so a crash or a killed app cannot lose typing.
 static SharedPreferences drafts(Context c){return c.getSharedPreferences("pocket_draft",Context.MODE_PRIVATE);}
 static void draft(Context c,String id,String title,String body){drafts(c).edit().putString("id",id).putString("title",title).putString("text",body).apply();}
 static void clearDraft(Context c){drafts(c).edit().remove("id").remove("title").remove("text").apply();}
 /** On launch, quietly finish saving anything that was being typed. Drafts from older versions had no ID. */
 static void recover(Context c){
  SharedPreferences d=drafts(c);String title=d.getString("title",""),body=d.getString("text",""),id=d.getString("id","");
  if(title.trim().isEmpty()&&body.trim().isEmpty()){if(!id.isEmpty())clearDraft(c);return;}
  try{save(c,Notes.validId(id)?id:java.util.UUID.randomUUID().toString(),title,body);clearDraft(c);}catch(IOException|RuntimeException e){/* Kept for the next launch. */}
 }
}
