package android.content;
import android.content.res.*;
import java.util.*;
import java.io.*;
import java.nio.file.Files;
import com.google.android.gms.wearable.DataClient;
public class Context {
 public static final int MODE_PRIVATE=0;
 public final DataClient dataClient=new DataClient();
 public final Resources resources=new Resources();
 public final Map<String,String> storage=new java.util.concurrent.ConcurrentHashMap<>();
 public volatile boolean failCommit=false;
 public int broadcasts=0;
 public volatile int commits=0;
 private final File files;
 public Context(boolean watch){resources.config.uiMode=watch?Configuration.UI_MODE_TYPE_WATCH:1;try{files=Files.createTempDirectory("pocket-mock-").toFile();}catch(IOException e){throw new RuntimeException(e);}}
 public Context(){this(false);}
 public Resources getResources(){return resources;}
 public File getFilesDir(){return files;}
 public SharedPreferences getSharedPreferences(String name,int mode){return new SharedPreferences(){
  public String getString(String k,String d){return storage.getOrDefault(k,d);}
  public boolean getBoolean(String k,boolean d){return Boolean.parseBoolean(storage.getOrDefault(k,Boolean.toString(d)));}
  public Editor edit(){return new Editor(){final Map<String,String> writes=new HashMap<>();final Set<String> removals=new HashSet<>();public Editor putString(String k,String v){writes.put(k,v);return this;}public Editor putBoolean(String k,boolean v){return putString(k,Boolean.toString(v));}public Editor remove(String k){removals.add(k);return this;}public boolean commit(){if(failCommit)return false;commits++;for(String k:removals)storage.remove(k);storage.putAll(writes);return true;}public void apply(){commit();}};}
 };}
 public void sendBroadcast(Intent i){broadcasts++;}
 public String getPackageName(){return "com.ollie.pocket";}
 public Context getApplicationContext(){return this;}
}
