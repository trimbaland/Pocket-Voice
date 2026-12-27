package com.ollie.pocket;

import java.text.Normalizer;
import java.util.Locale;
import org.json.JSONObject;

/** All words must match, in any order. Accents and case are ignored, so "reunion" finds "reunión". */
final class NoteSearch {
 static String fold(String s){
  return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
 }
 static String haystack(JSONObject n){return fold(n.optString("title")+" "+n.optString("original")+" "+n.optString("corrected"));}
 static boolean matches(String foldedHaystack,String query){
  String q=fold(query).trim();if(q.isEmpty())return true;
  for(String word:q.split("\\s+"))if(!foldedHaystack.contains(word))return false;
  return true;
 }
}
