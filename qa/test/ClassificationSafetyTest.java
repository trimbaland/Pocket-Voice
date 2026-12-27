package com.ollie.pocket;
public class ClassificationSafetyTest{
 static int pass,fail;
 static void expect(String raw,String category,String kind,boolean review){
  Organizer.Result r=Organizer.organize(raw);boolean ok=r.category().equals(category)&&r.kind().equals(kind)&&r.review()==review;
  System.out.println((ok?"PASS":"FAIL")+"\t"+raw+"\t"+r.category()+" / "+r.kind()+" / review="+r.review());if(ok)pass++;else fail++;
 }
 static void guard(String raw,String suggestion,boolean permit){
  boolean ok=Organizer.permitsAiKind(raw,suggestion)==permit;System.out.println((ok?"PASS":"FAIL")+"\tAI guard: "+raw+" → "+suggestion);if(ok)pass++;else fail++;
 }
 public static void main(String[] args){
  expect("I sent the email yesterday","Inbox","Note",true);
  expect("The task was completed","Inbox","Note",true);
  expect("Make a note that I already booked a doctor appointment","Personal","Note",false);
  expect("For work I need to call the client","Work","Task",false);
  expect("My partner has a meeting at the office","Inbox","Note",true);
  expect("I want to make a fashion app","Ideas","Idea",false);
  expect("Call the plumber and then book an appointment","Personal","Task",true);
  expect("A wonderful morning","Inbox","Note",true);
  guard("I sent the email yesterday","Task",false);
  guard("I want to make a fashion app","Task",false);
  guard("I need to email the client","Task",true);
  guard("Good morning","Note",true);
  guard("Don't need to book a flight","Task",false);
  System.err.println("Safety cases: "+pass+" pass / "+fail+" fail");if(fail>0)System.exit(1);
 }
}
