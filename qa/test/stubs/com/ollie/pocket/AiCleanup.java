package com.ollie.pocket;
import android.content.Context;
import org.json.JSONObject;
import java.io.*;
class AiCleanup{
 static void maybe(Context c,JSONObject n){}
 static boolean hasKey(Context c){return c.storage.containsKey("mock_key");}
 static String key(Context c){throw new IllegalStateException("Tests must never access the network");}
 static byte[] read(InputStream in,int max)throws IOException{return in.readNBytes(max);}
}
