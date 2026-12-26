package com.ollie.pocket;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Private, bounded PCM recordings. A .part file is playable even after process death. */
final class AudioStore {
 static final int RATE=16000, BYTES_PER_SECOND=RATE*2, MAX_SECONDS=120, MAX_BYTES=BYTES_PER_SECOND*MAX_SECONDS;
 private static final Set<String> ACTIVE=new HashSet<>();
 private final File dir;
 record Clip(String id,File file,long bytes,long created) {
  long seconds(){return Math.max(1,(bytes+BYTES_PER_SECOND-1)/BYTES_PER_SECOND);}
 }
 AudioStore(File directory) throws IOException {
  dir=directory;if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create recording folder");
 }
 static boolean validId(String id){return id!=null&&id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
 private File file(String id,String suffix){if(!validId(id))throw new IllegalArgumentException("Invalid audio ID");return new File(dir,id+suffix);}
 private static boolean validLength(long length){return length>0&&length<=MAX_BYTES&&(length&1)==0;}
 static final class Draft implements Closeable {
  final String id;private final AudioStore store;private final FileOutputStream out;
  private long bytes=0,lastSync=0;private boolean closed=false;
  Draft(AudioStore s,String id,FileOutputStream stream){store=s;this.id=id;out=stream;}
  int append(byte[] buffer,int count)throws IOException{
   if(closed||count<0||count>buffer.length||(count&1)!=0)throw new IOException("Invalid PCM write");
   int n=(int)Math.min(count,MAX_BYTES-bytes);if(n==0)return 0;
   out.write(buffer,0,n);bytes+=n;
   if(bytes-lastSync>=BYTES_PER_SECOND){out.getFD().sync();lastSync=bytes;}
   return n;
  }
  long bytes(){return bytes;}
  Clip finish()throws IOException{
   close();
   synchronized(AudioStore.class){return store.recoverOne(id);}
  }
  @Override public void close()throws IOException{
   if(closed)return;closed=true;
   // Keep the draft if fsync or close fails. On next launch recovery can examine it.
   try{try{out.getFD().sync();}finally{out.close();}}finally{synchronized(AudioStore.class){ACTIVE.remove(store.file(id,".part").getAbsolutePath());}}
  }
 }
 Draft begin()throws IOException{
  synchronized(AudioStore.class){
   if(dir.getUsableSpace()<MAX_BYTES+1024*1024L)throw new IOException("Not enough free storage");
   String id=UUID.randomUUID().toString();File target=file(id,".part");
   if(!target.createNewFile())throw new IOException("Recording ID collision");
   FileOutputStream stream=new FileOutputStream(target,true);ACTIVE.add(target.getAbsolutePath());return new Draft(this,id,stream);
  }
 }
 private Clip recoverOne(String id)throws IOException{
  File target=file(id,".pcm"),part=file(id,".part");
  if(ACTIVE.contains(part.getAbsolutePath()))return null;
  if(target.exists())return clip(id,target);
  if(!part.isFile())return null;
  long size=part.length();
  if(size==0){Files.deleteIfExists(part.toPath());return null;}
  if(size>MAX_BYTES)throw new IOException("Recording exceeds supported size; draft retained");
  if((size&1)!=0){try(RandomAccessFile r=new RandomAccessFile(part,"rw")){r.setLength(size-1);r.getFD().sync();}}
  if(part.length()==0){Files.deleteIfExists(part.toPath());return null;}
  // Do not truncate or replace an existing recording. Both files live on the same filesystem.
  Files.move(part.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
  return clip(id,target);
 }
 private Clip clip(String id,File f)throws IOException{
  if(!f.isFile()||!validLength(f.length()))throw new IOException("Invalid recording");
  return new Clip(id,f,f.length(),f.lastModified());
 }
 Clip get(String id)throws IOException{synchronized(AudioStore.class){File f=file(id,".pcm");return f.exists()?clip(id,f):null;}}
 record Scan(List<Clip> clips,int damaged){}
 List<Clip> list()throws IOException{return scan().clips();}
 Scan scan()throws IOException{
  synchronized(AudioStore.class){
   File[] files=dir.listFiles();if(files==null)throw new IOException("Cannot read recordings");
   int damaged=0;
   for(File f:files){String n=f.getName();if(n.endsWith(".part")&&validId(n.substring(0,n.length()-5)))try{recoverOne(n.substring(0,n.length()-5));}catch(IOException e){damaged++;}}
   files=dir.listFiles();if(files==null)throw new IOException("Cannot read recordings");
   List<Clip> clips=new ArrayList<>();for(File f:files){String n=f.getName();if(n.endsWith(".pcm")&&validId(n.substring(0,n.length()-4)))try{clips.add(clip(n.substring(0,n.length()-4),f));}catch(IOException e){damaged++;}}
   clips.sort((a,b)->Long.compare(b.created(),a.created()));return new Scan(clips,damaged);
  }
 }
 static MessageDigest digest()throws IOException{try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}}
 static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
 static String hash(Clip clip)throws IOException{MessageDigest d=digest();try(InputStream in=new FileInputStream(clip.file())){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return hex(d.digest());}
 /** Validate size and content before publishing; replay is idempotent and conflicts never replace audio. */
 Clip receive(String id,long expected,String sha,InputStream in)throws IOException{
  if(!validId(id)||!validLength(expected)||sha==null||!sha.matches("[0-9a-f]{64}"))throw new IOException("Invalid audio envelope");
  File target=file(id,".pcm");File temp=File.createTempFile("incoming-",".tmp",dir);
  try{
   MessageDigest d=digest();long written=0;
   try(FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(n==0)continue;written+=n;if(written>expected)throw new IOException("Audio length mismatch");d.update(b,0,n);out.write(b,0,n);}if(written!=expected||!sha.equals(hex(d.digest())))throw new IOException("Audio integrity mismatch");out.getFD().sync();}
   synchronized(AudioStore.class){
    if(target.exists()){Clip old=clip(id,target);if(old.bytes()!=expected||!sha.equals(hash(old)))throw new IOException("Conflicting audio ID");return old;}
    if(file(id,".part").exists())throw new IOException("Conflicting local draft");
    Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);return clip(id,target);
   }
  }finally{Files.deleteIfExists(temp.toPath());}
 }
 void delete(String id)throws IOException{synchronized(AudioStore.class){Files.deleteIfExists(file(id,".pcm").toPath());}}
 static byte[] header(long bytes)throws IOException{
  if(!validLength(bytes))throw new IOException("Invalid PCM length");
  ByteBuffer b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
  b.put(new byte[]{'R','I','F','F'}).putInt((int)bytes+36).put(new byte[]{'W','A','V','E','f','m','t',' '}).putInt(16).putShort((short)1).putShort((short)1).putInt(RATE).putInt(BYTES_PER_SECOND).putShort((short)2).putShort((short)16).put(new byte[]{'d','a','t','a'}).putInt((int)bytes);return b.array();
 }
 static void wav(Clip c,OutputStream out)throws IOException{
  out.write(header(c.bytes()));try(InputStream in=new FileInputStream(c.file())){byte[] b=new byte[8192];long remaining=c.bytes();while(remaining>0){int n=in.read(b,0,(int)Math.min(remaining,b.length));if(n<0)throw new EOFException("Recording shortened");out.write(b,0,n);remaining-=n;}if(in.read()!=-1)throw new IOException("Recording changed");}
 }
}
