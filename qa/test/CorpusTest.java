package com.ollie.pocket;
import java.nio.file.*;
import java.util.*;
public class CorpusTest {
 static String csv(String s){return "\""+s.replace("\"","{}\"" ).replace("{}\"","\"\"")+"\"";}
 public static void main(String[] args)throws Exception{
  var rows=Files.readAllLines(Path.of(args[0]));
  System.out.println("id,segment,transcript,expected_category,actual_category,category_pass,expected_kind,actual_kind,kind_pass,expected_title,actual_title,title_pass,both_pass");
  int total=0,category=0,kind=0,both=0,title=0,titleN=0;
  Map<String,int[]> segments=new LinkedHashMap<>();
  for(String line:rows.subList(1,rows.size())){
   if(line.isBlank())continue;
   String[] r=line.split("\t",-1);
   if(r.length!=6)throw new IllegalArgumentException(Arrays.toString(r));
   var got=Organizer.organize(r[2]);boolean c=r[3].equals(got.category()),k=r[4].equals(got.kind()),t=r[5].isEmpty()||r[5].equals(got.title());
   total++;if(c)category++;if(k)kind++;if(c&&k)both++;if(!r[5].isEmpty()){titleN++;if(t)title++;}
   int[] s=segments.computeIfAbsent(r[1],key->new int[4]);s[0]++;if(c)s[1]++;if(k)s[2]++;if(c&&k)s[3]++;
   String[] result={r[0],r[1],r[2],r[3],got.category(),""+c,r[4],got.kind(),""+k,r[5],got.title(),r[5].isEmpty()?"n/a":""+t,""+(c&&k)};
   System.out.println(String.join(",",Arrays.stream(result).map(CorpusTest::csv).toList()));
  }
  System.err.printf("TOTAL %d category=%d kind=%d both=%d exact-title=%d/%d%n",total,category,kind,both,title,titleN);
  segments.forEach((name,s)->System.err.printf("%s: n=%d category=%d kind=%d both=%d%n",name,s[0],s[1],s[2],s[3]));
 }
}
