package android.net;
public class Uri {public final String raw;private Uri(String s){raw=s;}public static Uri parse(String r){return new Uri(r);}public String getPath(){int i=raw.indexOf("://");int p=raw.indexOf('/',i<0?0:i+3);return p<0?"":raw.substring(p);} public String toString(){return raw;}}
