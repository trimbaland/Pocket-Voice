package com.ollie.pocket;
import java.util.Locale;
import java.util.regex.Pattern;
public final class Organizer {
 public static final String[] GROUPS={"Inbox","Ideas","Work","Personal","Tasks"};
 public record Result(String title,String category,String kind,boolean review){}
 static boolean has(String s,String p){return Pattern.compile(p,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(s).find();}
 public static Result organize(String original){
  if(original==null||original.trim().isEmpty())throw new IllegalArgumentException("No transcript");
  String text=original.trim().replaceAll("\\s+"," ");
  String display=text.replaceFirst("(?i)^(?:hey[ ,]+(?:pocket[ ,]+)?|pocket[ ,]+|um[ ,]+|uh[ ,]+|erm[ ,]+)","")
   .replaceFirst("(?i)^(?:please[ ,]+)?(?:make|take|create|add|save) (?:me )?(?:a )?(?:quick )?(?:voice )?(?:note|reminder|idea|task)(?:[ ,:]+(?:that|to|about|saying))?[ ,:]+","")
   .replaceFirst("(?i)^(?:note to self|note for later|remind me|remember)(?:[ ,:]+to)?[ ,:]+","")
   .replaceFirst("(?iu)^(?:apunta(?: que)?|recu[eé]rdame|recordar que|anota(?: que)?)[ ,:]+","");
  if(display.trim().isEmpty())display=text;
  String lower=text.toLowerCase(Locale.ROOT);
  boolean work=has(lower,"\\b(?:for work|at work|work (?:task|idea|note|presentation|meeting|metrics)|nota de trabajo|para el trabajo|en el trabajo|client|coworker|sprint|stakeholder|roadmap|product team|manager|colleague|activation|retention|meeting|reuni[oó]n)\\b");
  boolean personal=has(lower,"\\b(?:personal|child|partner|spouse|sister|brother|parent|pet|nursery|family|home|house|shopping|groceries|holiday|dentist|doctor|appointment|gym|workout|bathroom|photos from|guarder[ií]a|m[eé]dico|familia|casa|dentista|vacaciones|recoger)\\b");
  boolean explicitIdea=has(lower,"\\b(?:idea|concept|prototype|app idea|idea para|se me ocurre)\\b");
  boolean project=has(lower,"\\b(?:app|application|game|website|site|project|tool|prototype|watch face|planner|guide|aplicaci[oó]n|juego|web)\\b");
  boolean aspirational=has(lower,"\\b(?:i want to|i'd love to|i would love to|i'd like to|would like to|i was thinking|maybe|we could|we should do something|quiero|me gustar[ií]a)\\b");
  boolean creative=has(lower,"\\b(?:make|build|create|design|develop|redesign|crear|diseñar|desarrollar|hacer)\\b");
  boolean negated=has(lower,"\\b(?:don't need to|do not need to|no longer need to|doesn't need to|already (?:did|paid|bought|sent|booked|finished|completed|called|emailed)|don't have to|no hace falta|ya no tengo que)\\b");
  boolean reminder=has(lower,"\\b(?:remind me|remember to|don't forget|(?:create|add|save|make) (?:me )?(?:a )?task|work task|recu[eé]rdame|no olvidar)\\b");
  boolean obligation=has(lower,"\\b(?:need(?:s)? to|i need\\b|must|have to|has to|got to|should (?:fix|buy|call|send|check|book|pay|get|pick up|email|finish)|tengo que|hay que|necesito)\\b");
  boolean action=has(display,"^(?:please[ ,]+)?(?:follow up|chase|buy|book|call|ring|email|send|check|pay|pick up|order|schedule|cancel|renew|submit|finish|discuss|look into|draft|organise|organize|change|ask|tell|fix|research|work on|get|return|collect|pack|buy|need|comprar|llamar|reservar|enviar|pagar|recoger|hacer|avisar|revisar)\\b");
  boolean explicitTask=reminder||obligation||action||has(lower,"\\b(?:make sure i|make sure we|put something down for me to|don't forget to)\\b");
  // "Make a note" is a capture directive, not a task; don't make an aspiration a task.
  boolean idea=explicitIdea||(!explicitTask&&project&&(creative||aspirational))||(!explicitTask&&work&&aspirational&&has(lower,"\\b(?:activation|retention|funnel)\\b"));
  boolean past=has(display,"(?i)^(?:i|we|they|he|she|the team) (?:sent|paid|bought|called|finished|completed|emailed|booked|returned|did)\\b");
  String kind=(negated||past)?"Note":explicitTask&&!explicitIdea?"Task":idea?"Idea":explicitTask?"Task":"Note";
  boolean workExplicit=has(lower,"\\b(?:for work|at work|work (?:task|idea|note)|nota de trabajo|para el trabajo)\\b");
  boolean personalExplicit=has(lower,"\\b(?:personal (?:note|task)|for my personal life|personal reminder)\\b");
  String category=work?"Work":(idea||(project&&creative)||has(lower,"\\b(?:fashion app|virtual location|watch face)\\b"))?"Ideas":personal?"Personal":explicitTask||negated?"Tasks":"Inbox";
  // A project mention alone is not permission to turn a concrete work task into an idea.
  if(kind.equals("Task")&&!work&&project&&creative&&!idea)category="Ideas";
  if(personalExplicit&&!workExplicit)category="Personal";
  boolean multiple=has(lower,"\\b(?:and then|also remind me|another thing|second note|y tambi[eé]n)\\b");
  boolean conflict=work&&personal&&!workExplicit&&!personalExplicit&&!project;
  boolean review=multiple||conflict||category.equals("Inbox")||(!explicitTask&&!idea&&!negated&&!past);
  if(conflict){category="Inbox";review=true;}
  if(past&&!work&&!personal&&!idea)category="Inbox";
  String title=display.replaceFirst("(?i)^(?:i (?:want|would like|need|have) to|i must|we need to|we should|we could|i've got to|got to)[ ,:]+","");
  title=title.replaceFirst("(?i)^(?:for work|work note|work task|personal note|idea)[ ,:]+","");
  title=title.replaceFirst("[.!?]+$","").trim();
  if(title.isEmpty())title=display;
  title=Character.toUpperCase(title.charAt(0))+title.substring(1);
  if(title.length()>180){int end=title.lastIndexOf(' ',176);if(end<100)end=176;title=title.substring(0,end)+"…";}
  return new Result(title,category,kind,review);
 }
}
