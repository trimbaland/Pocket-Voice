package com.ollie.pocket;
public class OrganizerTest {
 public static void main(String[] args) {
  check("make a note that I want to make a fashion app","Ideas","Idea","Make a fashion app");
  check("remind me to email the manager about the roadmap","Work","Task","Email the manager about the roadmap");
  check("I need to buy milk","Tasks","Task","Buy milk");
  check("remember to book a child's nursery appointment","Personal","Task","Book a child's nursery appointment");
  check("a photo of the sunset was lovely","Inbox","Note","A photo of the sunset was lovely");
  check("for work I want to build an onboarding prototype","Work","Idea",null);
  check("note to self create an app for the watch","Ideas","Idea",null);
  System.out.println("PASS 7 organizer cases");
 }
 static void check(String s,String cat,String kind,String title){Organizer.Result r=Organizer.organize(s);if(!r.category().equals(cat)||!r.kind().equals(kind)||(title!=null&&!r.title().equals(title)))throw new AssertionError(s+" -> "+r);}
}
