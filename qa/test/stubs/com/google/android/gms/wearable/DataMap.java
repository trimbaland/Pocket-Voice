package com.google.android.gms.wearable;
import java.util.HashMap;
public class DataMap extends HashMap<String,Object> {public String getString(String k,String def){return (String)getOrDefault(k,def);}public long getLong(String k,long def){Object v=get(k);return v instanceof Number?((Number)v).longValue():def;}public Asset getAsset(String k){return (Asset)get(k);}public void putAsset(String k,Asset a){put(k,a);}public void putString(String k,String v){put(k,v);}public void putLong(String k,long v){put(k,v);}}
