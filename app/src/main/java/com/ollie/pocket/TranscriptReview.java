package com.ollie.pocket;

import android.content.Context;
import org.json.JSONObject;

/** Keep unverified ASR text and original audio immutable; user explicitly confirms/refiles. */
final class TranscriptReview {
 static String effective(JSONObject note){String corrected=note.optString("corrected","").trim();return corrected.isEmpty()?note.optString("original"):corrected;}
 static void pending(JSONObject note){
  Notes.set(note,"transcript_review",true);
  Notes.set(note,"suggested_category",note.optString("category","Inbox"));Notes.set(note,"suggested_kind",note.optString("kind","Note"));
  Notes.set(note,"category","Inbox");Notes.set(note,"kind","Note");Notes.set(note,"review",true);
 }
 static boolean confirm(Context c,String id,String input){
  String raw=input==null?"":input.trim();if(raw.isEmpty()||raw.length()>Notes.MAX_TRANSCRIPT)throw new IllegalArgumentException("Invalid transcript");
  synchronized(Notes.class){
   JSONObject note=Notes.get(c,id);if(note==null||note.optBoolean("deleted"))return false;
   Organizer.Result result=Organizer.organize(raw);
   // Original remains exactly as returned by the recognizer. An explicit confirmation refiles from effective text.
   Notes.set(note,"corrected",raw.equals(note.optString("original"))?"":raw);
   Notes.set(note,"title",result.title());Notes.set(note,"category",result.category());Notes.set(note,"kind",result.kind());
   Notes.set(note,"review",result.review());Notes.set(note,"transcript_review",false);Notes.set(note,"treatment","Edited");
   Notes.set(note,"updated",Math.max(System.currentTimeMillis(),note.optLong("updated")+1));Notes.put(c,note);return true;
  }
 }
}
