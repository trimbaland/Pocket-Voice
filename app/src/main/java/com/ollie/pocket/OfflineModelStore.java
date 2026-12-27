package com.ollie.pocket;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Only fixed, versioned models are permitted. Installation is bounded and atomic. */
final class OfflineModelStore {
 static final long MAX_ZIP=75L*1024*1024, MAX_EXTRACTED=200L*1024*1024;
 static final int MAX_ENTRIES=1024;
 static final String WHISPER_FILE="model.bin";
 enum Language {
  EN_WHISPER("en-whisper","English (Whisper)","ggml-base.en-q5_1","4baf70dd0d7c4247ba2b81fafd9c01005ac77c2f9ef064e00dcf195d0e2fdd2f"),
  EN("en","English (Vosk)","vosk-model-small-en-us-0.15","30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
  ES("es","Spanish","vosk-model-small-es-0.42","09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f");
  final String id,label,root,sha;
  Language(String id,String label,String root,String sha){this.id=id;this.label=label;this.root=root;this.sha=sha;}
  /** One model file rather than a Vosk archive. */
  boolean whisper(){return this==EN_WHISPER;}
  int megabytes(){return whisper()?60:40;}
  // Fixed revision, and the pinned hash is checked before anything is installed.
  String url(){return whisper()?"https://huggingface.co/ggerganov/whisper.cpp/resolve/f281eb45af861ab5e5297d23694b7d46e090c02c/"+root+".bin":"https://alphacephei.com/vosk/models/"+root+".zip";}
  static Language byId(String id){for(Language l:values())if(l.id.equals(id))return l;return null;}
 }
 interface Progress {void update(long bytes,long expected)throws IOException;}
 private final File base;
 OfflineModelStore(File base)throws IOException{this.base=base;if(!base.isDirectory()&&!base.mkdirs())throw new IOException("Cannot create language model folder");}
 File dir(Language lang){return new File(base,lang.root);}
 boolean ready(Language lang){if(lang==null||lang.sha.isEmpty())return false;File d=dir(lang);File marker=new File(d,".pocket-ready");
  if(!marker.isFile()||marker.length()!=64||!structure(lang,d))return false;
  try(InputStream in=new FileInputStream(marker)){byte[] b=new byte[64];if(AudioSignal.readBlock(in,b)!=64||in.read()!=-1)return false;return lang.sha.equals(new String(b,java.nio.charset.StandardCharsets.US_ASCII));}catch(IOException e){return false;}}
 static boolean structure(Language lang,File d){return lang.whisper()?nonempty(d,WHISPER_FILE):structure(d);}
 static boolean structure(File d){
  return nonempty(d,"am/final.mdl")&&nonempty(d,"conf/model.conf")&&nonempty(d,"conf/mfcc.conf")&&
   ((nonempty(d,"graph/HCLr.fst")&&nonempty(d,"graph/Gr.fst"))||nonempty(d,"graph/HCLG.fst"));
 }
 private static boolean nonempty(File d,String f){File p=new File(d,f);return p.isFile()&&p.length()>0;}
 static void removeTree(File f)throws IOException{
  if(!f.exists())return;
  try(var paths=Files.walk(f.toPath())){for(Path p:paths.sorted(Comparator.reverseOrder()).collect(java.util.stream.Collectors.toList()))Files.deleteIfExists(p);}
 }
 void remove(Language lang)throws IOException{removeTree(dir(lang));}
 /** Never modifies a ready model. Extract into a fresh private staging directory. */
 File install(Language lang,InputStream input,long expected,Progress progress)throws IOException{
  if(ready(lang))return dir(lang);
  if(expected>MAX_ZIP)throw new IOException("Download too large");
  if(base.getUsableSpace()<MAX_ZIP+MAX_EXTRACTED+5L*1024*1024)throw new IOException("Not enough space (allow 280 MB during installation)");
  File stage=Files.createTempDirectory(base.toPath(),"model-install-").toFile();
  try{
   File archive=new File(stage,"model.zip");
   MessageDigest digest=AudioStore.digest();long bytes=0;
   try(FileOutputStream out=new FileOutputStream(archive)){
    byte[] buf=new byte[32768];int n;while((n=input.read(buf))!=-1){if(n==0)continue;bytes+=n;if(bytes>MAX_ZIP)throw new IOException("Download exceeds safe limit");out.write(buf,0,n);digest.update(buf,0,n);if(progress!=null)progress.update(bytes,expected);}
    if(bytes==0||(expected>0&&expected!=bytes))throw new IOException("Incomplete download");
    out.getFD().sync();
   }
   String sha=AudioStore.hex(digest.digest());
   if(lang.sha.isEmpty()||!lang.sha.equals(sha))throw new IOException("Model checksum failed or not pinned");
   File model=new File(stage,"model");if(!model.mkdir())throw new IOException("Cannot create model directory");
   // The hash above already proved these are the exact expected bytes.
   if(lang.whisper())Files.move(archive.toPath(),new File(model,WHISPER_FILE).toPath());else extract(archive,model,lang.root);
   if(!structure(lang,model))throw new IOException("Model files missing or damaged");
   try(FileOutputStream out=new FileOutputStream(new File(model,".pocket-ready"))){out.write(sha.getBytes(java.nio.charset.StandardCharsets.US_ASCII));out.getFD().sync();}
   File target=dir(lang);if(target.exists()){if(ready(lang))return target;throw new IOException("Incomplete model exists; remove it and retry");}
   Files.move(model.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
   return target;
  }finally{removeTree(stage);}
 }
 static void extract(File archive,File model,String root)throws IOException{
  Path destination=model.toPath().toAbsolutePath().normalize();long total=0;int entries=0;
  Set<String> seen=new HashSet<>();
  try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))){
   ZipEntry e;byte[] b=new byte[32768];
   while((e=zip.getNextEntry())!=null){
    if(++entries>MAX_ENTRIES)throw new IOException("Too many model entries");
    String name=e.getName();if(name.equals(root+"/")){if(!e.isDirectory()||zip.read()!=-1)throw new IOException("Invalid root");continue;}
    if(!name.startsWith(root+"/")||name.contains("\\")||name.indexOf(0)>=0)throw new IOException("Unexpected model path");
    String relative=name.substring(root.length()+1);
    // Reject traversal (including paths which normalise back into the target), absolute names and marker injection.
    if(relative.isEmpty()||relative.startsWith("/")||relative.contains(":")||relative.equals(".pocket-ready"))throw new IOException("Invalid model path");
    for(String part:relative.split("/",-1))if(part.equals(".")||part.equals(".."))throw new IOException("Invalid path segment");
    Path target=destination.resolve(relative).normalize();if(!target.startsWith(destination)||target.equals(destination))throw new IOException("Path escapes model");
    if(!seen.add(target.toString()))throw new IOException("Duplicate path");
    if(e.isDirectory()){if(zip.read()!=-1)throw new IOException("Directory contains data");Files.createDirectories(target);continue;}
    if(e.getSize()>MAX_EXTRACTED-total)throw new IOException("Model exceeds size cap");
    Files.createDirectories(target.getParent());
    try(FileOutputStream out=new FileOutputStream(target.toFile())){
     int n;while((n=zip.read(b))!=-1){if(n==0)continue;total+=n;if(total>MAX_EXTRACTED)throw new IOException("Unpacked model exceeds limit");out.write(b,0,n);}out.getFD().sync();
    }
   }
  }
 }
}
