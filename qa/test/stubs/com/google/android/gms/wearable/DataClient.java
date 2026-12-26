package com.google.android.gms.wearable;
import android.net.Uri;
import java.util.*;
public class DataClient {
 public static final int FILTER_LITERAL=0,FILTER_PREFIX=1;
 public final List<DataItem> sent=new java.util.concurrent.CopyOnWriteArrayList<>(),deleted=new java.util.concurrent.CopyOnWriteArrayList<>();public final List<String> deletes=new java.util.concurrent.CopyOnWriteArrayList<>();public final DataItemBuffer pending=new DataItemBuffer();public volatile boolean fail=false;public boolean lastUrgent=false;
 public Task<DataItem> putDataItem(PutDataRequest r){if(fail)return new Task<>(null,new RuntimeException("mock unavailable"));sent.add(r.data);lastUrgent=r.urgent;return new Task<>(r.data,null);}
 public static class GetFdForAssetResponse {private final Asset asset;GetFdForAssetResponse(Asset a){asset=a;}public java.io.InputStream getInputStream(){return new java.io.ByteArrayInputStream(asset.bytes);}public void release(){}}
 public Task<GetFdForAssetResponse> getFdForAsset(Asset a){return new Task<>(new GetFdForAssetResponse(a),null);}
 public Task<DataItemBuffer> getDataItems(Uri u,int filter){return new Task<>(pending,null);}
 public Task<Integer> deleteDataItems(Uri u,int filter){deletes.add(u.toString());return new Task<>(1,null);}
}
