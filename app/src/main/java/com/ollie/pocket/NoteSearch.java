package com.ollie.pocket;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** All words must match, in any order. Accents and case are ignored, so "reunion" finds "reunión". */
final class NoteSearch {
 private static final Pattern MARKS=Pattern.compile("\\p{M}+"),SPACE=Pattern.compile("\\s+");
 static String fold(String s){
  boolean ascii=true;for(int i=0;i<s.length()&&ascii;i++)ascii=s.charAt(i)<128;
  return (ascii?s:MARKS.matcher(Normalizer.normalize(s,Normalizer.Form.NFD)).replaceAll("")).toLowerCase(Locale.ROOT);
 }
 static String haystack(JSONObject n){return fold(n.optString("title")+" "+n.optString("original")+" "+n.optString("corrected"));}
 static boolean matches(String foldedHaystack,String query){
  String q=fold(query).trim();if(q.isEmpty())return true;
  for(String word:SPACE.split(q))if(!foldedHaystack.contains(word))return false;
  return true;
 }
}
