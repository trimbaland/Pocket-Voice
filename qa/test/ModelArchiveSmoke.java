package com.ollie.pocket;
import java.io.*;
/** Run the production bounded installer against downloaded real model bytes on desktop. */
public class ModelArchiveSmoke {
 public static void main(String[] args)throws Exception{
  var lang=OfflineModelStore.Language.byId(args[0]);if(lang==null)throw new IllegalArgumentException("Invalid language");
  File archive=new File(args[1]);OfflineModelStore store=new OfflineModelStore(new File(args[2]));
  try(InputStream in=new FileInputStream(archive)){store.install(lang,in,archive.length(),null);}
  if(!store.ready(lang))throw new IOException("Model not ready");
  System.out.println("PASS: verified structured model installed at "+store.dir(lang).getAbsolutePath());
 }
}
