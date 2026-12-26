package com.google.android.gms.wearable;
public class Asset { public final byte[] bytes;private Asset(byte[] b){bytes=b.clone();}public static Asset createFromBytes(byte[] b){return new Asset(b);} }
