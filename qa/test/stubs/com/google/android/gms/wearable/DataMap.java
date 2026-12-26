package com.google.android.gms.wearable;
import java.util.HashMap;
public class DataMap extends HashMap<String,Object> {public String getString(String k,String def){return (String)getOrDefault(k,def);}public long getLong(String k,long def){Object v=get(k);return v instanceof Number?((Number)v).longValue():def;}public void putString(String k,String v){put(k,v);}public void putLong(String k,long v){put(k,v);}}
