package com.google.android.gms.wearable;
public class DataEvent {public static final int TYPE_CHANGED=1;private final DataItem item;private final int type;public DataEvent(DataItem i,int t){item=i;type=t;}public int getType(){return type;}public DataItem getDataItem(){return item;}}
