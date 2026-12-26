package com.google.android.gms.wearable;
import android.net.Uri;
import java.util.*;
public class DataClient {
 public static final int FILTER_LITERAL=0,FILTER_PREFIX=1;
 public final List<DataItem> sent=new ArrayList<>(),deleted=new ArrayList<>();public final List<String> deletes=new ArrayList<>();public final DataItemBuffer pending=new DataItemBuffer();public boolean fail=false;public boolean lastUrgent=false;
 public Task<DataItem> putDataItem(PutDataRequest r){if(fail)return new Task<>(null,new RuntimeException("mock unavailable"));sent.add(r.data);lastUrgent=r.urgent;return new Task<>(r.data,null);}
 public Task<DataItemBuffer> getDataItems(Uri u,int filter){return new Task<>(pending,null);}
 public Task<Integer> deleteDataItems(Uri u,int filter){deletes.add(u.toString());return new Task<>(1,null);}
}
