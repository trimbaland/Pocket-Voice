package android.content;
import android.content.res.*;
import java.util.*;
import com.google.android.gms.wearable.DataClient;
public class Context {
 public static final int MODE_PRIVATE=0;
 public final DataClient dataClient=new DataClient();
 public final Resources resources=new Resources();
 public final Map<String,String> storage=new HashMap<>();
 public boolean failCommit=false;
 public int broadcasts=0;
 public Context(boolean watch){resources.config.uiMode=watch?Configuration.UI_MODE_TYPE_WATCH:1;}
 public Context(){this(false);}
 public Resources getResources(){return resources;}
 public SharedPreferences getSharedPreferences(String name,int mode){return new SharedPreferences(){
  public String getString(String k,String d){return storage.getOrDefault(k,d);}
  public Editor edit(){return new Editor(){final Map<String,String> writes=new HashMap<>();public Editor putString(String k,String v){writes.put(k,v);return this;}public boolean commit(){if(failCommit)return false;storage.putAll(writes);return true;}};}
 };}
 public void sendBroadcast(Intent i){broadcasts++;}
 public String getPackageName(){return "com.ollie.pocket";}
 public Context getApplicationContext(){return this;}
}
