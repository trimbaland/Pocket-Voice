package com.ollie.pocket;

import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative, local intent and domain classifier. No dates or actions are generated. */
public final class Organizer {
 public static final String[] GROUPS={"Inbox","Ideas","Work","Personal","Tasks"};
 public record Result(String title,String category,String kind,boolean review){}
 static boolean has(String s,String p){return Pattern.compile(p,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(s).find();}
 private static String words(String s){return s.replace('’','\'').replace('‘','\'').trim().replaceAll("\\s+"," ");}
 private static String display(String input){
  String d=input;
  // Strip capture wrappers, but not the user's meaning. Keep original independently.
  for(int i=0;i<3;i++){
   String next=d.replaceFirst("(?iu)^(?:(?:hey|hi)[ ,]+(?:pocket[ ,]+)?|pocket[ ,]+|(?:um|uh|erm|so|well)[ ,]+)","")
    .replaceFirst("(?iu)^(?:(?:can|could|would) you |please[ ,]+)?(?:make|take|create|add|save|write|jot down) (?:me )?(?:a )?(?:quick )?(?:voice )?(?:note|reminder|idea|task)(?:[ ,:]+(?:that|to|about|saying))?[ ,:]+","")
    .replaceFirst("(?iu)^(?:(?:can|could|would) you |please[ ,]+)?(?:note to self|note for later|remind me|remember)(?:[ ,:]+to)?[ ,:]+","")
    .replaceFirst("(?iu)^(?:apunta(?: que)?|recu[eé]rdame|recordar que|anota(?: que)?|toma nota(?: de que)?)[ ,:]+","");
   if(next.equals(d))break;d=next;
  }
  return d.trim().isEmpty()?input:d.trim();
 }
 // Explicit, prefix-only filing commands override domain inference, not the note's kind.
 // Require a category boundary AND nonempty content. Never match e.g. "file under workload".
 private record Filing(String category,String body){}
 private static final Pattern FILE_EN=Pattern.compile("^(?:file|save|put|add) (?:(?:this note|this|it|a note|the note) )?(?:under|in|to) (?:my )?(inbox|ideas|work|personal|tasks)(?:\\s*[:,;.–-]\\s*|\\s+)(.+)$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 private static final Pattern FILE_ES=Pattern.compile("^(?:guarda|archiva|pon|a[ñn]ade) (?:(?:esta nota|esto|la nota) )?(?:en|bajo) (?:mi )?(bandeja de entrada|ideas|trabajo|personal|tareas)(?:\\s*[:,;.–-]\\s*|\\s+)(.+)$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 private static Filing filing(String d){
  for(Pattern pattern:new Pattern[]{FILE_EN,FILE_ES}){
   var m=pattern.matcher(d);if(!m.matches())continue;
   String body=m.group(2).trim();if(body.isEmpty()||!has(body,"[\\p{L}\\p{N}]"))return null;
   String group=switch(m.group(1).toLowerCase(Locale.ROOT)){
    case "inbox","bandeja de entrada" -> "Inbox";case "ideas" -> "Ideas";
    case "work","trabajo" -> "Work";case "personal" -> "Personal";case "tasks","tareas" -> "Tasks";default -> "";
   };
   if(!group.isEmpty())return new Filing(group,body);
  }
  return null;
 }
 static String explicitCategory(String original){
  if(original==null||original.isBlank())return "";
  String text=words(original);Filing f=filing(text);if(f==null)f=filing(display(text));return f==null?"":f.category();
 }
 // Strong context evidence; generic objects such as a bill or a train ticket are not inherently personal/work.
 private static final String WORK="\\b(?:for work|at work|work (?:task|idea|note|presentation|meeting|metrics)|nota de trabajo|para el trabajo|en el trabajo|clients?|coworkers?|sprints?|stakeholders?|roadmap|product team|managers?|colleagues?|activation|retention|meetings?|reuni[oó]n|quarterly|board|stand[ -]?up|retrospective|team|supplier|proposal|presentation|customer feedback|workplace|office|proyecto de trabajo|equipo|cliente|proveedor|presentaci[oó]n)\\b";
 private static final String PERSONAL="\\b(?:personal|child|children|kid(?:s)?|son|daughter|partner|spouse|husband|wife|sister|brother|parent(?:s)?|mother|father|mum|mom|dad|pet|dog|cat|vet|nursery|school|daycare|family|home|house|shopping|groceries|holiday|dentist|doctor|appointment|gym|workout|bathroom|kitchen|household|birthday|photos from|guarder[ií]a|m[eé]dico|familia|casa|dentista|vacaciones|recoger|hij[oa]|herman[oa]|perro|gato|veterinari[oa]|escuela|colegio)\\b";
 private static final String PROJECT="\\b(?:apps?|applications?|games?|websites?|sites?|projects?|tools?|prototypes?|watch face|planner|guide|extension|plugin|interactive|virtual location|podcast|concept|aplicaci[oó]n|juego|web|prototipo|herramienta)\\b";
 private static final String CREATIVE="\\b(?:make|build|create|design|develop|redesign|invent|prototype|launch|explore|crear|diseñar|desarrollar|hacer|inventar)\\b";
 // An explicit command is different from a noun that happens to refer to a task.
 private static final String ACTION="^(?:(?:please|now)[ ,]+)?(?:follow up|chase|buy|book|call|ring|phone|email|send|check|pay|pick up|order|schedule|cancel|renew|submit|finish|discuss|look into|look up|draft|organise|organize|change|ask|tell|fix|research|work on|get|return|collect|pack|need|reply|write|prepare|review|take|drop off|arrange|set up|contact|sort|replace|update|bring|put|print|visit|find|circulate|forward|clean|complete|confirm|reserve|comprar|llamar|reservar|enviar|pagar|recoger|hacer|avisar|revisar|llevar|preparar|buscar|cambiar)\\b";
 private static final String OBLIGATION="\\b(?:need(?:s)? to|i need\\b|must|have to|has to|got to|ought to|supposed to|should (?:fix|buy|call|send|check|book|pay|get|pick up|email|finish|take|prepare|update|write|review|replace|reply|arrange|renew|return|sort|submit|organise|organize|contact|print|do(?! something))|tengo que|hay que|necesito|debo|deber[ií]a)\\b";
 private static final String REMINDER="\\b(?:remind me|remember to|don't forget|don't let me forget|(?:create|add|save|make|write) (?:me )?(?:a )?(?:task|reminder)|work task|recu[eé]rdame|no olvidar|que no se me olvide)\\b";
 private static final String NEGATED="\\b(?:don't need to|do not need to|no longer need to|doesn't need to|don't have to|do not have to|no hace falta|ya no tengo que|must not|mustn't)\\b";
 private static final String COMPLETED="\\b(?:(?:already|just) (?:did|paid|bought|sent|booked|finished|completed|called|emailed|returned|replied|submitted|renewed|checked|cancelled|canceled)|(?:was|were|has been|have been|is|are) (?:completed|finished|cancelled|canceled|paid|sent|postponed|approved|resolved)|(?:has|have) already (?:happened|ended|been|finished|paid|booked)|ya (?:he|hemos|ha|pag[uú]?[ée]|pagué|envi[eé]|compr[eé]|llam[eé]|termin[eé]|reserv[eé])|se ha (?:cancelado|terminado|completado))\\b";
 private static final String PAST="^(?:i|we|they|he|she|the team) (?:sent|paid|bought|called|finished|completed|emailed|booked|returned|did|replied|submitted|renewed|checked|cancelled|canceled|approved)\\b";
 private static final String ASPIRATION="\\b(?:i want to|i'd love to|i would love to|i'd like to|would like to|i was thinking|i'm thinking|maybe|we could|i could|we should do something|what if|imagine|wouldn't it be|let's try|quiero|me gustar[ií]a|podr[ií]amos|y si)\\b";
 private static final String IDEA="(?:^(?:work |personal )?(?:an? |new |another |quick )?(?:idea|concept|brainwave|prototype)\\b|\\b(?:i have (?:an?|a new) idea|idea for|idea para|new idea|se me ocurre|what if|imagine)\\b)";
 public static Result organize(String original){
  if(original==null||original.trim().isEmpty())throw new IllegalArgumentException("No transcript");
  String text=words(original),d=display(text);
  Filing filing=filing(text);if(filing==null)filing=filing(d);
  if(filing!=null){d=display(filing.body());text=filing.body();}
  String lower=text.toLowerCase(Locale.ROOT);
  boolean work=has(lower,WORK),personal=has(lower,PERSONAL),project=has(lower,PROJECT),creative=has(lower,CREATIVE);
  boolean aspiration=has(lower,ASPIRATION),ideaCue=has(d,IDEA)||has(lower,"\\b(?:se me ocurre|idea para|i have an idea)\\b");
  boolean workExplicit=has(lower,"\\b(?:for work|at work|work (?:task|idea|note)|nota de trabajo|para el trabajo|en el trabajo)\\b")||has(d,"^work[ :,-]*[:,-]");
  boolean personalExplicit=has(lower,"\\b(?:personal (?:note|task|reminder)|for my personal life)\\b")||has(d,"^personal[ :,-]*[:,-]");
  String command=d.replaceFirst("(?iu)^(?:(?:work|personal) (?:task|reminder|note|idea)[ :,-]+|(?:work|personal)\\s*[:,-]\\s*)","")
                  .replaceFirst("(?iu)^(?:can|could|would) you (?:please )?","");
  boolean reminder=has(lower,REMINDER),obligation=has(lower,OBLIGATION),action=has(command,ACTION);
  boolean makeSure=has(lower,"\\b(?:make sure i|make sure we|put something down for me to|don't let me forget)\\b");
  boolean negated=has(lower,NEGATED)||has(command,"^(?:do not|don't|never|no) (?:cancel|send|buy|book|call|pay|renew|delete|submit|enviar|comprar|cancelar|reservar)\\b");
  boolean past=has(command,PAST)||has(lower,COMPLETED);
  boolean explicitTask=reminder||obligation||action||makeSure;
  boolean idea=ideaCue||(!explicitTask&&project&&(creative||aspiration))||(!explicitTask&&work&&aspiration)||(!explicitTask&&aspiration&&creative);
  // A direct creative command that refers to a project, without a deadline or obligation, is a project idea.
  // An imperative 'work on' or 'research' is still a task, even if it mentions a project.
  if(!explicitTask&&project&&creative)idea=true;
  boolean multi=has(lower,"\\b(?:and then|also remind me|another thing|second note|y tambi[eé]n|but now i need to|and i need to|but we need to)\\b");
  String kind=(negated||past)?"Note":explicitTask?"Task":idea?"Idea":"Note";
  // A completed or negated utterance must never become an automatic task.
  boolean projectContext=project&&(creative||idea||has(command,"^(?:work on|research|look into)\\b"));
  boolean conflict=work&&personal&&!workExplicit&&!personalExplicit&&!project;
  String category=workExplicit?"Work":personalExplicit?"Personal":work?"Work":idea||projectContext?"Ideas":personal?"Personal":explicitTask||negated?"Tasks":"Inbox";
  if(past&&!work&&!personal&&!idea&&!negated)category="Inbox";
  if(conflict)category="Inbox";
  boolean review=multi||conflict||category.equals("Inbox")||(!explicitTask&&!idea&&!negated&&!past);
  if(workExplicit&&personalExplicit){category="Inbox";review=true;}
  if(filing!=null){
   category=filing.category();
   // An explicit choice resolves domain ambiguity, but does not invent an action.
   review=multi||("Tasks".equals(category)&&!"Task".equals(kind));
  }
  String title=d.replaceFirst("(?i)^(?:i (?:want|would like|need|have) to|i must|we need to|we should|we could|i've got to|got to)[ ,:]+","");
  title=title.replaceFirst("(?i)^(?:for work|work note|work task|personal note|idea)[ ,:]+","");
  title=title.replaceFirst("[.!?]+$","").trim();if(title.isEmpty())title=d;
  title=Character.toUpperCase(title.charAt(0))+title.substring(1);
  if(title.length()>180){int end=title.lastIndexOf(' ',176);if(end<100)end=176;title=title.substring(0,end)+"…";}
  return new Result(title,category,kind,review);
 }
 /** A remote model may suggest a category, but cannot turn local Note/Idea evidence into a task. */
 static boolean permitsAiKind(String original,String suggested){return !"Task".equals(suggested)||"Task".equals(organize(original).kind());}
 static boolean permitsAiSuggestion(String original,String category,String kind){
  String chosen=explicitCategory(original);
  return permitsAiKind(original,kind)&&(chosen.isEmpty()||chosen.equals(category));
 }
}
