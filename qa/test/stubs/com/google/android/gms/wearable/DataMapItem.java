package com.google.android.gms.wearable;
public class DataMapItem {private final DataItem item;private DataMapItem(DataItem i){item=i;}public static DataMapItem fromDataItem(DataItem i){return new DataMapItem(i);}public DataMap getDataMap(){return item.map;}}
