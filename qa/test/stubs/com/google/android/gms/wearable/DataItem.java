package com.google.android.gms.wearable;
import android.net.Uri;
public class DataItem {public final Uri uri;public final DataMap map;public DataItem(String path,DataMap m){uri=Uri.parse("wear://mock"+path);map=m;}public Uri getUri(){return uri;}}
