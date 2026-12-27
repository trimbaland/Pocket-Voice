package com.ollie.pocket;
public class ExplicitFilingTest {
 static int pass,fail;
 static void expect(String raw,String category,String kind,String title,boolean review){
  var r=Organizer.organize(raw);boolean ok=Organizer.explicitCategory(raw).equals(category)&&r.category().equals(category)&&r.kind().equals(kind)&&r.title().equals(title)&&r.review()==review;
  System.out.println((ok?"PASS":"FAIL")+"\t"+raw+"\t"+r);if(ok)pass++;else fail++;
 }
 static void noRoute(String raw){boolean ok=Organizer.explicitCategory(raw).isEmpty();System.out.println((ok?"PASS":"FAIL")+"\tNo route: "+raw);if(ok)pass++;else fail++;}
 static void ai(String raw,String category,String kind,boolean allowed){boolean ok=Organizer.permitsAiSuggestion(raw,category,kind)==allowed;System.out.println((ok?"PASS":"FAIL")+"\tAI routing guard: "+raw);if(ok)pass++;else fail++;}
 public static void main(String[] args){
  expect("File under Work I need to call the dentist","Work","Task","Call the dentist",false);
  expect("Save in Ideas I want to make a fashion app","Ideas","Idea","Make a fashion app",false);
  expect("Put this in Personal: The client has a meeting","Personal","Note","The client has a meeting",false);
  expect("Save this note in Inbox: a beautiful morning","Inbox","Note","A beautiful morning",false);
  expect("Add to tasks pay the bill","Tasks","Task","Pay the bill",false);
  expect("File under tasks I already paid the bill","Tasks","Note","I already paid the bill",true);
  expect("Save in ideas call the plumber and then book an appointment","Ideas","Task","Call the plumber and then book an appointment",true);
  expect("Make a note that file under work call the client","Work","Task","Call the client",false);
  expect("Guarda en ideas quiero crear una aplicación","Ideas","Idea","Quiero crear una aplicación",false);
  expect("Archiva esta nota en trabajo llamar al dentista","Work","Task","Llamar al dentista",false);
  expect("Pon esto en personal reunión con el cliente","Personal","Note","Reunión con el cliente",false);
  expect("Guarda en bandeja de entrada una mañana bonita","Inbox","Note","Una mañana bonita",false);
  expect("Save under Ideas: I don't need to create an app","Ideas","Note","I don't need to create an app",false);
  expect("Save a note in Ideas: a fashion app","Ideas","Note","A fashion app",false);
  // Whisper punctuates. A full stop after the category must not hide the command.
  expect("File under Work. Call the client on Monday.","Work","Task","Call the client on Monday",false);
  expect("Save in ideas. I want to make a fashion app.","Ideas","Idea","Make a fashion app",false);
  expect("Guarda en ideas. Quiero crear una aplicación.","Ideas","Idea","Quiero crear una aplicación",false);
  ai("File under Work I want to make a fashion app","Ideas","Idea",false);
  ai("File under Work I want to make a fashion app","Work","Idea",true);
  ai("Save in Personal I already booked a doctor appointment","Personal","Task",false);
  noRoute("File under workload details");
  noRoute("Save in ideas");
  noRoute("Save in ideas: ...");
  noRoute("I will file under work the report");
  noRoute("File under shopping call the dentist");
  noRoute("A save in Work phrase");
  System.err.println("Explicit filing: "+pass+" pass / "+fail+" fail");if(fail>0)System.exit(1);
 }
}
