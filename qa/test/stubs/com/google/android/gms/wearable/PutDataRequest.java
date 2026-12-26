package com.google.android.gms.wearable;
public class PutDataRequest{final DataItem data;public boolean urgent;PutDataRequest(DataItem i){data=i;}public PutDataRequest setUrgent(){urgent=true;return this;}}
