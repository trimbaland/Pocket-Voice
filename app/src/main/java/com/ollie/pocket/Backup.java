package com.ollie.pocket;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/**
 * One-file backup: every note plus every recording as a playable WAV.
 * Layout: pocket.json (first entry), then audio/&lt;uuid&gt;.wav. Each recording's SHA-256 is in the
 * manifest and is verified by {@link AudioStore#receive} before it is published on restore.
 */
final class Backup {
 static final int MAX_JSON=32*1024*1024;
 static final String MANIFEST="pocket.json",AUDIO="audio/";
 private static final int WAV_HEADER=44;
 record Saved(int notes,int recordings){}
 record Restored(Notes.MergeResult notes,int recordings,int existing,int failed){
  String summary(){
   StringBuilder s=new StringBuilder(notes.imported()+" notes");
   if(recordings+existing+failed>0)s.append(" and ").append(recordings).append(" recordings");
   s.append(" restored");
   if(existing>0)s.append(" · ").append(existing).append(" recordings already here");
   if(notes.conflicts()>0)s.append(" · ").append(notes.conflicts()).append(" conflicting notes left unchanged");
   if(notes.invalid()>0)s.append(" · ").append(notes.invalid()).append(" invalid notes skipped");
   if(failed>0)s.append(" · ").append(failed).append(" recordings could not be restored");
   return s.toString();
  }
 }

 /** Text only. Permanently erased notes keep an empty marker on this phone, never in a file. */
 static byte[] json(Context c,JSONArray audio)throws IOException{
  try{
   JSONArray notes=new JSONArray(),all=Notes.all(c);
   for(int i=0;i<all.length();i++){JSONObject n=all.optJSONObject(i);if(n!=null&&!n.optBoolean("erased"))notes.put(n);}
   JSONObject root=new JSONObject().put("version",audio==null?1:2).put("notes",notes).put("recovery_raw",Notes.prefs(c).getString("recovery_raw",""));
   if(audio!=null)root.put("audio",audio);
   byte[] bytes=root.toString().getBytes(StandardCharsets.UTF_8);
   // Never hand the user a backup that this app would refuse to restore.
   if(bytes.length>MAX_JSON)throw new IOException("Backup exceeds the size Pocket can restore");
   return bytes;
  }catch(JSONException e){throw new IOException(e);}
 }

 static Saved write(Context c,OutputStream out)throws IOException{
  List<AudioStore.Clip> clips=AudioSync.store(c).list();
  JSONArray audio=new JSONArray();
  try{
   for(AudioStore.Clip clip:clips)audio.put(new JSONObject().put("id",clip.id()).put("bytes",clip.bytes()).put("created",clip.created()).put("sha",AudioStore.hash(clip)).put("source",Notes.prefs(c).getString("audio_source_"+clip.id(),"Phone")).put("deleted",Items.hidden(c,clip.id())));
  }catch(JSONException e){throw new IOException(e);}
  byte[] manifest=json(c,audio);
  ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out,65536));
  zip.setLevel(Deflater.BEST_SPEED);
  zip.putNextEntry(new ZipEntry(MANIFEST));zip.write(manifest);zip.closeEntry();
  for(AudioStore.Clip clip:clips){zip.putNextEntry(new ZipEntry(AUDIO+clip.id()+".wav"));AudioStore.wav(clip,zip);zip.closeEntry();}
  zip.finish();zip.flush();
  int notes=0;JSONArray all=Notes.all(c);for(int i=0;i<all.length();i++){JSONObject n=all.optJSONObject(i);if(n!=null&&!n.optBoolean("deleted"))notes++;}
  return new Saved(notes,clips.size());
 }

 /** Accepts a full ZIP backup or any earlier JSON export. Existing notes and audio are never replaced. */
 static Restored restore(Context c,InputStream raw)throws IOException{
  BufferedInputStream in=new BufferedInputStream(raw,65536);
  in.mark(4);int a=in.read(),b=in.read();in.reset();
  if(a!='P'||b!='K')return new Restored(Notes.mergeDetailed(c,notes(parse(readAll(in,MAX_JSON)))),0,0,0);
  ZipInputStream zip=new ZipInputStream(in);
  ZipEntry first=zip.getNextEntry();
  if(first==null||!MANIFEST.equals(first.getName()))throw new IOException("Not a Pocket backup");
  JSONObject root=parse(readAll(zip,MAX_JSON));
  Map<String,JSONObject> audio=new HashMap<>();JSONArray list=root.optJSONArray("audio");
  if(list!=null)for(int i=0;i<list.length();i++){JSONObject o=list.optJSONObject(i);if(o!=null&&AudioStore.validId(o.optString("id")))audio.put(o.optString("id"),o);}
  // Text first: it is small, and a damaged recording later in the file must not cost the notes.
  Notes.MergeResult merged=Notes.mergeDetailed(c,notes(root));
  AudioStore store=AudioSync.store(c);int added=0,existing=0,failed=0;
  try{
   ZipEntry e;
   while((e=zip.getNextEntry())!=null){
    String name=e.getName();if(!name.startsWith(AUDIO)||!name.endsWith(".wav"))continue;
    JSONObject info=audio.remove(name.substring(AUDIO.length(),name.length()-4));if(info==null)continue;
    if(Notes.erased(c,info.optString("id")))continue;// the user erased this for good
    try{if(recording(c,store,info,zip))added++;else existing++;}
    catch(ZipException|EOFException damaged){throw damaged;}
    catch(IOException|IllegalArgumentException one){failed++;}
   }
  }catch(IOException truncated){failed++;}
  failed+=audio.size();// listed in the manifest but absent from the file
  AudioSync.changed(c);return new Restored(merged,added,existing,failed);
 }
 private static boolean recording(Context c,AudioStore store,JSONObject info,InputStream in)throws IOException{
  String id=info.optString("id");long bytes=info.optLong("bytes");
  boolean known=store.get(id)!=null;
  byte[] header=new byte[WAV_HEADER];
  if(AudioSignal.readBlock(in,header)!=WAV_HEADER||!Arrays.equals(header,AudioStore.header(bytes)))throw new IOException("Unexpected recording format");
  AudioStore.Clip clip=store.receive(id,bytes,info.optString("sha"),in);
  if(known)return false;
  long created=info.optLong("created");if(created>0&&created<=System.currentTimeMillis()+86400000L)clip.file().setLastModified(created);
  if(info.optBoolean("deleted"))Items.delete(c,id,true);
  Notes.prefs(c).edit().putString("audio_source_"+id,"Watch".equals(info.optString("source"))?"Watch":"Phone").remove("audio_deleted_"+id).commit();
  return true;
 }
 private static JSONObject parse(byte[] bytes)throws IOException{try{return new JSONObject(new String(bytes,StandardCharsets.UTF_8));}catch(JSONException e){throw new IOException("Not a Pocket backup",e);}}
 private static JSONArray notes(JSONObject root)throws IOException{JSONArray a=root.optJSONArray("notes");if(a==null)throw new IOException("Not a Pocket backup");return a;}
 private static byte[] readAll(InputStream in,int max)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;
  while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Backup is too large");out.write(b,0,n);}
  return out.toByteArray();
 }
}
