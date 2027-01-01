package app.katman.notes;

import org.json.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/**
 * İngilizce sesle plan: "tomorrow at 7 I have a meeting, I need to finish the report by the 23rd" → görevler ve notlar. PlanTalk'ın İngilizcesi.
 * İngilizcede iş, cümlenin başındaki sözlerden belli olur ("I have to", "remind me to", "buy"); gün ve saat sözleri DateEn'dedir.
 * Konuşma tanıma noktalama koymayabilir; koyduysa cümle sonları da kullanılır. Android'e bağlı değildir.
 */
final class PlanEn {
    private PlanEn(){}
    private static final class Part{List<DateEn.Word> w=new ArrayList<>();List<DateEn.Mark> marks=new ArrayList<>();List<Integer> at=new ArrayList<>();boolean note,fix,again;
        boolean has(String k){for(DateEn.Mark m:marks)if(m.kind.equals(k))return true;return false;}
        boolean dated(){return has("DATE")||has("REPEAT");}
        boolean timed(){for(DateEn.Mark m:marks)if(m.kind.equals("TIME"))return true;return false;}
        int part(){for(DateEn.Mark m:marks)if(m.part>0)return m.part;return 0;}
        boolean clock(){for(DateEn.Mark m:marks)if(m.hour>=0||m.time!=null||m.later!=null)return true;return false;}
        String f(int i){return DateEn.f(w,i);}
        int content(){int n=0;for(DateEn.Word x:w)if(!FILLER.contains(x.f)&&!LINK.contains(x.f))n++;return n;}}
    private static Set<String> set(String s){return new HashSet<>(Arrays.asList(s.split(" ")));}
    private static final Set<String> FILLER=set("um uh umm uhh erm hmm okay ok so well yeah yes basically actually like alright oh please just"),
        LINK=set("and then also next plus afterwards finally first firstly secondly thirdly lastly after that too"),
        // Cümle başında işi başlatan fiiller. AMBIG: ad da olabilir, ardından nesne gelmesi aranır.
        VERBS=set("buy call email pay send pick finish clean wash take get go visit write submit make bring fix meet ask tell check prepare cook bake feed walk drop return renew cancel schedule reserve register sign print pack order book water study read practice practise learn review update upload download install charge replace repair vacuum iron fold do start complete turn put throw collect deliver post mail ship talk speak see watch attend join apply create design build plan organize organise move change charge find search look research order refill withdraw deposit transfer reply respond text message remind give lend borrow sell test try train exercise run catch lock unlock grade translate compare choose pass hang hide unpack assemble babysit contact consult apologize congratulate thank greet rent lease subscribe unsubscribe log register vote donate shave shower bathe brush floss decorate wrap unwrap mount tighten inflate recharge refuel park tidy sort scan photocopy fax staple label archive publish upgrade reinstall restart reset configure debug deploy merge cash exchange negotiate hire train supervise approve reject revise proofread rewrite summarize memorize revisit rehearse perform sew knit crochet trim prune plant rake shovel harvest slice chop peel boil fry grill roast freeze thaw swim hit stretch meditate pray sleep wake leave arrive drive travel fly set hang mow cut trim sweep mop dust empty fill backup back edit record draw paint solder assemble discuss present celebrate invite confirm follow grab stop work play help listen add remove delete share save measure weigh defrost marinate stop rest relax help"),
        AMBIG=set("book order text plan water report work play study clean present change test post mail message move look call walk run train exercise record plant park sort label rent lock catch pass scan vote train shower brush slice return review hit design check set cut back sign wash dust repair share rest sleep present practice practise visit drop drive stop play start finish help pack paint research search transfer deposit watch measure talk fly pick feed meet cook draw show drink fix mix mop iron fold stretch swim travel celebrate complete email pray listen water clean"),
        OBJECT=set("the a an my our his her their this that these those some mom mum dad him them it me us all more new to for with about everyone everybody grandma grandpa up out on off down back in at"),
        PREP=set("to for with about up out on off down back in at"),
        NOVERB=set("to a an the my our your his her their this that for of with in on at by from some any no every each new old good big small free about or is are was were be very more quick long short first second next last as not never");
    private static final Pattern MODAL=Pattern.compile("have|need|must|should|will|want|gotta|got|am|'m|wanna|could|might|plan|also|really|still|definitely|probably|can't|cannot|won't|don't|didn't|can|had|was|went|would|forgot|bought|finished|think|know|promised|owe|lost|spent|paid|feel|are|were|made|did|left|saw|met|ate|ran|took|gave|called|sent|told|got|keep|love|like|hate|hope|wish|found|used|use|put|left|parked"),
        IS=Pattern.compile("is|are|was|were|starts|start|ends|end|expires|expire|will|has|comes|arrives|needs|begins|opens|closes|leaves|departs|lands|broke|costs|cost|works|finishes|turns|gets|goes|isn't|aren't|wasn't|'s|arrived|called|said|says|wants|makes|keeps|sounds|smells|looks|feels|runs|worked|stopped|died|fell");
    private static final Pattern LEAD=Pattern.compile("(?i)^(?:(?:and|then|also|next|so|plus|but|okay|ok|well|um|uh|finally|lastly|please|first|firstly|secondly|thirdly|second|third|afterwards|after that|first of all|by the way|one more thing|oh|yeah|too|just|hey|another thing is|the other thing is|one is|the first one is|the second one is|the third one is|number (?:one|two|three|four))\\b[\\s,]*)+"),
        DUTY=Pattern.compile("(?i)^(?:(?:i|we) (?:told|promised) (?:[\\w']+ ){1,2}?(?:that )?(?:i|we)(?:'d| would|'ll| will)|(?:i|we)(?:'m| am|'re| are)? (?:also |really |still |definitely |probably |just )*(?:have got to|have to|need to|must|should|gotta|got to|ought to|want to|wanna|would like to|plan to|planning to|supposed to|going to|gonna|will|have promised to|promised to|might|could|can)|(?:i|we)'(?:ve got to|ll|d like to|m going to|m gonna|re going to|re gonna|m supposed to|m planning to|ve to)|(?:can you |could you |please )?remind me (?:to|that|about|of)|(?:i |we )?(?:don't|do not|can't|cannot|mustn't|must not) (?:let me )?forget(?: to| about| that)?|(?:i |we )?(?:need to |have to |must )?(?:remember|make sure|be sure)(?: to| that)?(?= )|(?:also |just )?(?:have to|need to|must|should|gotta|got to|want to|gonna)|let's|it's time to|time to|i've to|there is a need to)\\s+(?:also |just |then |really |probably |definitely )*"),
        OWN=Pattern.compile("(?i)^(?:(?:i|we) (?:also |still )?(?:have got|have|got)|(?:i|we)'ve(?: also)? got|there's|there is|there are|there will be|there'll be|it's|it is)(?: also| going to be)?\\s+(?:(?:a|an|the|my|our|this|some)\\s+)?"),
        NEED=Pattern.compile("(?i)^(?:i|we) (?:also |still |really )?need\\s+(?=\\S)"),
        NOW=Pattern.compile("(?i)^(?:i|we)(?:'m|'re| am| are)\\s+(?:also |probably |definitely )?(\\w+ing)\\b"),
        NO=Pattern.compile("(?i)^(?:(?:i|we) (?:also )?(?:don't|do not|won't|will not|can't|cannot|am not|'m not|couldn't|didn't|never|haven't)|(?:i'm|we're) not|i won't)\\b"),
        PAST=Pattern.compile("(?i)^(?:(?:i|we|he|she|they|it|my \\w+|our \\w+|the (?:\\w+ ){1,3}?|this \\w+|that \\w+) ?(?:just |already |also |finally )?(?:was|were|went|had|bought|finished|broke|cost|did|made|paid|spent|lost|found|forgot|saw|met|ate|ran|took|gave|called|sent|told|said|left|died|fell|stopped|got|arrived|used|put|parked|heard|read|wrote|thought|felt|came|won|[a-z]{2,}(?<!ne)ed))\\b|^(?:i|we)(?:'ve| have) (?:just |already )?(?!to\\b|got\\b|a\\b|an\\b)(?:been|[a-z]+ed|done|bought|paid|sent|made|lost|found|seen|met)\\b"),
        STATE=Pattern.compile("(?i)\\b(?:is|are|was|were|got|been|has been|'s) (?:now |already |all |completely )?(?:closed|cancell?ed|broken|sold out|off|postponed|out of stock|over|not (?:working|coming|open|available))\\b|\\b(?:isn't|aren't|doesn't|don't|won't|can't) (?:work|working|come|coming|open|available|happen|happening|start)\\b"),
        HEADER=Pattern.compile("(?i)^(?:(?:please )?(?:don't|do not) forget(?: it| that| this)?|(?:here(?:'s| is| are)|this is|these are)? ?(?:my|the|our)? ?(?:plans?|schedule|list|to ?do(?: list)?|agenda|tasks?|things?)(?: (?:to do|i (?:have|need) to do))?(?: (?:is|are|for|looks like this|will be))*|(?:i|we)(?:'ve| have)?(?: got| have| need)? (?:to )?(?:do )?(?:a few|some|several|a lot of|lots of|the following|a couple of|many|two|three|four|five)?(?: important)? ?(?:things?|tasks?|errands|stuff|jobs|plans)?(?: to do| to take care of| going on)?(?: first| today| tomorrow)?|(?:i|we) (?:have|need) to do the following(?: things)?|what (?:i|we) (?:have|need) to do(?: is| are)?|there(?:'s| is| are) (?:a few|some|two|three|four|a couple of|several) (?:things?|tasks?)(?: to do)?|let's see|let me see|(?:is |it's )?going to be (?:a |an |really |very |so |pretty )*\\w+(?: day| one)?|it(?:'s| is) (?:a )?busy(?: day)?)$"),
        NOTE=Pattern.compile("^(?:(?:take|make|add|write) (?:a |down a )?note(?: that| of| to self| saying)?|note(?: to self)?(?: that)?|write (?:this |that )?down(?: that)?|jot down(?: that)?|for the record|just so i remember|keep in mind(?: that)?)\\b"),
        NOTED=Pattern.compile("(?i)[\\s,]*(?:and )?(?:(?:take|make) (?:a )?note of (?:that|this|it)|(?:note|write|jot) (?:that|this|it) down|save (?:that|this) as a note|keep (?:that|this) in mind)$"),
        DOWN=Pattern.compile("^(?:(?:note|write|jot) (?:that|this|it) down|(?:take|make) (?:a )?note of (?:that|this|it)|save (?:that|this) as a note|keep (?:that|this) in mind)\\b"),
        BEFORE=Pattern.compile("(?i)\\s*(?:\\bon )?\\bthe (?:day|night|evening) before$"),AFTER=Pattern.compile("(?i)[\\s,]*\\b(?:right |straight |just )?(?:after that|afterwards|after|later)$"),
        FIX=Pattern.compile("^(?:sorry|i mean|no wait|wait no|scratch that|make (?:that|it)|correction|or rather|actually|no sorry|i meant|wait)\\b(?: no| make (?:that|it)| it's)?");

    private static boolean contraction(String s){return s.matches("(?:i|we)'(?:m|ll|ve|d|re)");}
    /** i'de yeni bir cümle başlıyor mu? 2: kesin ("I have to", "remind me"), 1: fiille başlayan iş ("call mom"), 0: hayır. */
    private static int starts(List<DateEn.Word> w,int i){
        String s=DateEn.f(w,i),n=DateEn.f(w,i+1),o=DateEn.f(w,i+2),b=DateEn.f(w,i-1);
        if(contraction(s)&&!rest(w,Math.max(0,i-4),Math.min(4,i)).matches("(?:.* )?(?:told|promised) (?:[\\w']+ ?){1,2}"))return b.matches("when|where|if|because|before|after|what|until|while|since|so|as|how|who|think|know|hope|say|said"+(DateEn.f(w,i-2).equals("after")?"":"|that"))?0:2;
        if(b.equals("that")&&DateEn.f(w,i-2).equals("after"))b="then";
        if(s.matches("i|we|i'd|i'll|we'll|we'd")&&rest(w,Math.max(0,i-4),Math.min(4,i)).matches("(?:.* )?(?:told|promised) (?:[\\w']+ ?){1,2}"))return 0;   // "I told Lisa I would ..."
        if(s.matches("i|we")&&MODAL.matcher(n).matches())return b.matches("when|where|that|if|because|before|after|what|until|while|since|as|how|who|think|know|hope|things|thing|stuff|everything|book|books")?0:2;
        if(s.equals("remind")&&n.equals("me")&&!b.matches("to|you"))return 2;
        if((s.equals("don't")||s.equals("do")&&n.equals("not"))&&(n.equals("forget")||o.equals("forget"))&&!b.matches("i|we"))return 2;
        if(s.equals("don't")&&n.matches("[a-z]+")&&!b.matches("i|we|you|they|who|that|people|kids|and|if|but|because|really|still|just"))return 1;
        if(s.equals("make")&&n.equals("sure")&&!b.matches("to|and"))return 2;if(s.equals("remember")&&n.equals("to")&&!b.matches("to|and"))return 2;
        if(s.equals("let's"))return 2;if(s.matches("there's|there'll")||s.equals("there")&&n.matches("is|are|will"))return b.matches("if|when|that|because|where|see")?0:2;
        if(NOTE.matcher(rest(w,i,5)).find()&&!b.matches("to|a|the")&&(!s.equals("note")||n.matches("that|to")&&(n.equals("that")||o.equals("self"))||i==0||w.get(i).gap!=' '))return 2;
        if(s.matches("my|our|the|his|her|their|this")&&!b.matches("to|with|for|at|of|from|call|tell|that|buy|if|because|when|what|and|or|in|on|by|about|see|visit|meet|ask|email|text|pay|finish|clean|wash|take|get|check|send|bring|before|after|watch|is|are|was|like|into|up|out|off|over|until|till|where|how|than|and|pick|feed|walk|fix|do|make|have|has|need|needs|read|write|submit|print|give|find|cook|return|renew|cancel|drop|put|leave|attend|see|celebrate"))
            for(int k=i+2;k<=i+5&&k<w.size()&&w.get(k).gap==' ';k++){String x=DateEn.f(w,k);if(IS.matcher(x).matches())return 2;if(VERBS.contains(x)&&!AMBIG.contains(x)||x.matches("i|we|and|to|with|for|at|that"))break;if(x.endsWith("'s")&&k==i+2&&DateEn.f(w,k+1).matches("[a-z]+ing"))return 2;}
        // "and then X the ...": bilinmeyen bir fiil de olsa yeni bir iştir
        if(b.equals("then")&&n.matches("the|a|an|my|our|his|her|their|some")&&s.matches("[a-z]{3,}")&&!s.matches("there|with|for|from|into|onto|after|before|when|that|the|maybe"))return 1;
        if(!VERBS.contains(s))return 0;
        boolean free=w.get(i).gap!=' '||b.isEmpty()||b.matches("and|then|also|next|plus|please|afterwards|finally|lastly|first|firstly|secondly|thirdly");
        if(AMBIG.contains(s)&&!(OBJECT.contains(n)&&(!PREP.contains(n)||s.matches("work|talk|look|listen|go|check|pick|drop|move|turn"))||i+1<w.size()&&Character.isUpperCase(w.get(i+1).raw.charAt(0))&&!n.equals("i")||free&&!n.isEmpty()&&!n.matches("is|was|at|and|on|starts")))return 0;
        if(free)return 1;
        return NOVERB.contains(b)||VERBS.contains(b)&&!AMBIG.contains(b)||b.endsWith("'s")||b.matches("will|should|must|can|could|would|might|don't|i|we|you|they|he|she|help|let|make|who|and|let's|going|gotta|wanna|gonna|i'll|we'll")?0:1;
    }
    /** Yapılacak bir iş değil, bir bilgi: "the car makes a strange noise", "note that ...". */
    static boolean info(String s){
        s=LEAD.matcher(s).replaceFirst("").trim();if(NOTE.matcher(s.toLowerCase(Locale.ROOT)).find())return true;if(DUTY.matcher(s).find()||NEED.matcher(s).find()||OWN.matcher(s).find()||NOW.matcher(s).find())return false;
        return PAST.matcher(s).find()||STATE.matcher(s).find()||FACT.matcher(s).find();}
    private static final Pattern LOOSE=Pattern.compile("(?i)\\b(?:this week|this month|this year|soon|some ?day|sometime|at some point|eventually|one of these days)\\b");
    private static final Pattern STAYS=Pattern.compile("(?i)\\b(?:expires?|ends?|starts?|opens?|closes?|comes?|turns?)$");
    private static final Pattern FACT=Pattern.compile("(?i)\\b(?:is|are|costs?|was|were|'s|has|have|works?|weighs?|takes?|lives?|likes?|said|says)\\b|^(?:my|our|the|his|her|their|this) (?:[\\w']+ ){1,3}(?:makes|needs|wants|keeps|loves|hates|drinks|eats|sleeps|smells|looks|sounds|feels|runs|goes|gets|uses|opens?|closes?|starts|ends)\\b");
    private static String rest(List<DateEn.Word> w,int i,int n){StringBuilder b=new StringBuilder();for(int k=i;k<w.size()&&k<i+n;k++)b.append(k>i?" ":"").append(w.get(k).f);return b.toString();}
    /** Söylenenin içinde fiil ve nesnesi var mı? "go get milk" bölünmez, "buy milk call mom" bölünür. */
    private static boolean whole(Part p){
        int v=-1;for(int i=0;i<p.w.size();i++)if(VERBS.contains(p.f(i))&&(i==0||!p.f(i-1).matches("a|an|the|my|this"))){v=i;break;}
        if(v<0)return p.content()>0&&!p.marks.isEmpty();
        for(int i=v+1;i<p.w.size();i++)if(!p.f(i).matches("to|the|a|an|my|our|and|up|out|off|for|with|some|his|her"))return true;
        return v<p.w.size()-1&&false||!p.marks.isEmpty();
    }

    // ---------- bölme ----------
    private static List<Part> split(List<DateEn.Word> w,LocalDateTime now){
        List<Part> out=new ArrayList<>();Part p=new Part();
        for(int i=0;i<w.size();){
            DateEn.Word x=w.get(i);String s=x.f;
            if(x.gap=='.'&&p.w.size()+p.marks.size()>0)p=open(out,p);
            // düzeltme: "sorry 8 pm", "no wait make that Friday"
            Matcher fix=FIX.matcher(rest(w,i,6));
            if(fix.find()){int k=i+fix.group().split(" ").length;DateEn.Mark m=DateEn.mark(w,k,now);if(m==null){DateEn.Mark c=at(w,k,now);m=c;}
                if(m!=null&&(p.content()>0||!out.isEmpty())){p=open(out,p);p.fix=true;add(p,m);i=m.to;p=open(out,p);continue;}}
            if(s.matches("note|write|save|keep|make|take|jot")&&p.content()>0){Matcher d=DOWN.matcher(rest(w,i,6));if(d.find()){for(int k=d.group().split(" ").length;k>0;k--)p.w.add(w.get(i++));p=open(out,p);continue;}}
            int start=starts(w,i);
            // "take a note" tek başınaysa asıl söz ardından gelir
            if(start>0&&!p.w.isEmpty()){Matcher nm=NOTE.matcher(LEAD.matcher(join(p.w)).replaceFirst("").toLowerCase(Locale.ROOT));if(nm.find()&&nm.end()>=LEAD.matcher(join(p.w)).replaceFirst("").length()){p.w.add(x);i++;continue;}}
            if(start>0){
                boolean split=p.content()>0&&(start==2||x.gap==','||whole(p)&&!(DateEn.f(w,i-1).equals("and")&&VERBS.contains(DateEn.f(w,i-2))&&LEAD.matcher(join(p.w)).replaceFirst("").split(" ").length<=2));
                if(split){boolean and=!p.w.isEmpty()&&p.f(p.w.size()-1).matches("and|then|also|plus");while(and&&!p.w.isEmpty()&&LINK.contains(p.f(p.w.size()-1)))p.w.remove(p.w.size()-1);
                    Part q=new Part();int z=p.marks.size()-1;String b=p.w.isEmpty()?"":p.f(p.w.size()-1);   // "the car makes a noise tomorrow I'm taking it in": sondaki gün bilgiye değil, ardından gelen işe aittir
                    if(z==0&&p.marks.get(z).to==i&&p.marks.get(z).kind.equals("DATE")&&!now.toLocalDate().equals(p.marks.get(z).day)&&!b.matches("is|are|on|by|starts|expires|ends|for|due|happens|comes|arrives")&&info(join(p.w))){q.marks.add(p.marks.remove(z));q.at.add(0);p.at.remove(z);}
                    open(out,p);p=q;}
                if(start==2){p.w.add(x);i++;
                    // "I have to", "remind me to": ardından gelen fiil yeni bir iş değildir
                    while(i<w.size()&&i<x.from+9999&&w.get(i).gap==' '&&p.w.size()<9&&DateEn.mark(w,i,now)==null&&w.get(i).f.matches("have|has|need|must|should|will|want|gotta|got|going|gonna|to|me|forget|sure|like|also|really|be|supposed|planning|plan|that|about|just|probably|definitely|not|don't|remember|make|is|are|a|an|the|some|my|i|i'm"))p.w.add(w.get(i++));
                    if(i<w.size()&&VERBS.contains(w.get(i).f)&&DateEn.mark(w,i,now)==null)p.w.add(w.get(i++));
                    continue;}
                p.w.add(x);i++;continue;
            }
            DateEn.Mark m=DateEn.mark(w,i,now);
            if(m!=null){
                boolean day=!m.kind.equals("TIME"),clock=m.hour>=0||m.time!=null||m.later!=null;
                boolean clash=day?p.dated():p.clock()&&clock||!clock&&p.part()>0&&p.part()!=m.part;
                if(clash&&p.content()>0){
                    // "lunch at 1 and then shopping at 4": son sözden sonra söylenenler yeni işindir
                    int z=p.at.get(p.at.size()-1);Part q=new Part();if(z>0&&z<p.w.size()){List<DateEn.Word> t=p.w.subList(z,p.w.size());q.w.addAll(t);t.clear();if(q.content()==0){q.again=day&&q.f(0).equals("and");q.w.clear();}}
                    open(out,p);p=q;}
                else if(x.gap==','&&p.content()>0&&!p.marks.isEmpty()&&next(w,m.to,now))p=open(out,p);
                add(p,m);i=m.to;continue;}
            // "meeting at 10 dentist at 2": günü ya da saati söylenmiş addan sonra, kendi saati olan yeni bir ad
            if(p.content()>0&&!p.marks.isEmpty()&&p.at.get(p.at.size()-1)==p.w.size()&&!s.matches("with|about|for|at|in|on|to|regarding|from|near|until|till|because|if|of|who|which|that|by|as|or|when|while|so|sharp|instead|again|too|there|is|are|was|will|has")&&next(w,s.matches("and|then")?i+1:i,now))p=open(out,p);
            else if(x.gap==','&&p.content()>0&&next(w,i,now)&&!p.marks.isEmpty())p=open(out,p);
            // "concert at 8:30 tickets are in my email"
            if(p.content()>0&&!p.marks.isEmpty()&&p.at.get(p.at.size()-1)==p.w.size()&&!s.matches("and|then|with|who|which|that|what|when|there|it|how|where|if|because|so|or|but|about|for|from|in|on|at|to")&&(IS.matcher(DateEn.f(w,i+1)).matches()||IS.matcher(DateEn.f(w,i+2)).matches()&&!VERBS.contains(s)))p=open(out,p);
            // "... and football practice right after that"
            if(s.equals("and")&&p.content()>0&&Pattern.compile("^and (?:[\\w']+ ){1,4}?(?:right |straight )?(?:after that|afterwards|after|later)$").matcher(rest(w,i,Math.min(7,end(w,i)-i))).find()){p=open(out,p);i++;continue;}
            if(LINK.contains(s)&&p.content()==0){i++;if(s.equals("after")&&!DateEn.f(w,i).equals("that")){p.w.add(x);}continue;}
            p.w.add(x);i++;
        }
        open(out,p);return out;
    }
    private static DateEn.Mark at(List<DateEn.Word> w,int k,LocalDateTime now){   // "sorry 8": yalın saat
        if(!DateEn.f(w,k).matches("\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve")||k+1<w.size()&&w.get(k+1).gap==' '&&starts(w,k+1)==0)return null;
        List<DateEn.Word> x=DateEn.words("at "+DateEn.f(w,k));DateEn.Mark m=DateEn.mark(x,0,now);if(m!=null){m.from=k;m.to=k+1;}return m;
    }
    private static void add(Part p,DateEn.Mark m){p.marks.add(m);p.at.add(p.w.size());}
    /** i'den sonra, yeni bir cümle başlamadan, kısa bir ad ve ardından gün ya da saat geliyor mu? */
    private static boolean next(List<DateEn.Word> w,int i,LocalDateTime now){
        int n=0;for(int k=i;k<w.size()&&k<i+7;k++,n++){if(k>i&&w.get(k).gap=='.')return false;if(n>0&&DateEn.mark(w,k,now)!=null)return true;if(n>0&&starts(w,k)==2)return false;}
        return false;
    }
    private static int end(List<DateEn.Word> w,int i){int k=i+1;while(k<w.size()&&w.get(k).gap!='.'&&starts(w,k)==0)k++;return k;}
    private static Part open(List<Part> out,Part p){if(!p.w.isEmpty()||!p.marks.isEmpty())out.add(p);return new Part();}

    // ---------- görev adı ----------
    private static final Map<String,String> ING=new HashMap<>();
    static{for(String v:VERBS){ING.put(v+"ing",v);if(v.endsWith("e"))ING.put(v.substring(0,v.length()-1)+"ing",v);if(v.matches(".*[^aeiou][aeiou][^aeiouwxy]"))ING.put(v+v.charAt(v.length()-1)+"ing",v);}ING.put("having","have");ING.put("staying","stay");ING.put("going","go");ING.put("moving","move");}
    private static String join(List<DateEn.Word> w){StringBuilder b=new StringBuilder();for(int i=0;i<w.size();i++){DateEn.Word x=w.get(i);if(FILLER.contains(x.f)&&!x.f.equals("like")&&!x.f.equals("well"))continue;b.append(b.length()==0?"":x.gap==','&&b.charAt(b.length()-1)!=','?", ":" ").append(x.raw);}return b.toString().trim();}
    static String title(String s){
        s=LEAD.matcher(s).replaceFirst("").trim();
        for(int k=0;k<3;k++){String t=DUTY.matcher(s).replaceFirst("").trim();if(t.equals(s))break;s=t;}
        Matcher m=NOW.matcher(s);if(m.find()){String v=ING.get(m.group(1).toLowerCase(Locale.ROOT));if(v!=null)s=v+s.substring(m.end());}
        String own=OWN.matcher(s).replaceFirst("").trim();if(!own.equals(s))s=own;else{Matcher n=NEED.matcher(s);if(n.find())s="get "+s.substring(n.end());}
        s=s.replaceAll("(?i)^(?:the|a|an)\\s+(?=\\w)","").replaceAll("(?i)^be (?:at|in) (?:the )?(?=\\w+ )","$0");
        s=s.replaceAll("(?i)\\s+(?:is|are)$","").replaceAll("(?i)[\\s,]+(?:and|then|also|or|but|so|too|all|as well|at|(?<!\\b(?:check|hand|turn|bring|move|log|sign|put|try|carry|plug|send)[\\s,])(?:on|in)|by|for|to|with|from|the|a|that|is at|is on|this|before|after|due on|(?:before|by) then)$","").replaceAll("^[\\s,.;:-]+|[\\s,.;:-]+$","");
        return DateEn.up(s.replaceAll("\\s+"," ").replaceAll("\\bi\\b","I"));
    }
    private static String sentence(String s){s=LEAD.matcher(s).replaceFirst("").trim();return DateEn.up(s.replaceAll("\\bi\\b","I").replaceAll("\\bi'","I'"));}

    static JSONArray read(String said,LocalDateTime now) throws JSONException {
        List<DateEn.Word> w=DateEn.words(said);JSONArray out=new JSONArray();String day="";boolean weekday=false;JSONObject last=null;
        for(Part p:split(w,now)){
            if(out.length()>=PlanTalk.MAX)break;
            String text=join(p.w);List<DateEn.Mark> marks=p.marks;
            if(p.fix){SmartDate.When f=DateEn.of(marks,last==null?"":last.optString("title"),now,last==null?"":last.optString("day"));if(last==null)continue;
                if(p.dated()){last.put("day",f.day);day=f.day;}
                if(p.clock()&&!f.time.isEmpty()){String old=last.optString("time");if(last.optString("day").isEmpty())last.put("day",f.day);LocalTime t=LocalTime.parse(f.time);if(marks.get(0).hour>=0&&old.compareTo("12:00")>=0&&t.getHour()<12)t=t.plusHours(12);last.put("time",t.toString());}continue;}
            Matcher nm=NOTED.matcher(text);if(nm.find()){if(nm.start()==0&&out.length()>0){JSONObject b=out.getJSONObject(out.length()-1);if(b.getString("kind").equals("task")&&last==b){out.remove(out.length()-1);out.put(new JSONObject().put("kind","note").put("body",b.getString("title")));last=null;}continue;}text=text.substring(0,nm.start());p.note=true;}
            String plain=LEAD.matcher(text).replaceFirst("").trim();nm=NOTE.matcher(plain.toLowerCase(Locale.ROOT));if(nm.find()){plain=plain.substring(nm.end()).replaceAll("^[\\s,:]+","");p.note=true;}
            SmartDate.When when=DateEn.of(marks,plain,now,p.dated()?"":day);boolean own=!marks.isEmpty();
            if(own&&p.dated()&&!when.day.isEmpty()){
                boolean wd=false;for(DateEn.Mark m:marks)if(m.kind.equals("DATE")&&DateEn.weekday(DateEn.f(w,m.to-1))+DateEn.weekday(DateEn.f(w,Math.max(m.from,m.to-2)))>0)wd=true;
                // Plan sırayla anlatılır: "Tuesday ... Wednesday ... Monday" ileri gider.
                if(wd&&weekday&&!day.isEmpty()&&when.day.compareTo(day)<0&&!LocalDate.parse(when.day).plusDays(7).isBefore(LocalDate.parse(day))&&!LocalDate.parse(when.day).plusDays(1).equals(LocalDate.parse(day))&&!text.toLowerCase(Locale.ROOT).matches("(?:so|because|but before that|before that)\\b.*"))when.day=LocalDate.parse(when.day).plusDays(7).toString();weekday=wd;}
            // "dinner at 7 then ... at 9": akşamdan sonra söylenen 9 da akşamdır.
            if(last!=null&&own&&!when.time.isEmpty()&&when.day.equals(last.optString("day"))&&last.optString("time").compareTo("17:00")>=0&&when.time.compareTo("12:00")<0)for(DateEn.Mark m:marks)if(m.hour>=0&&p.part()==0){LocalTime t=LocalTime.parse(when.time).plusHours(12);if(!t.isBefore(LocalTime.parse(last.optString("time"))))when.time=t.toString();}
            if(p.again&&plain.isEmpty()&&last!=null&&!when.day.isEmpty()){out.put(last=new JSONObject(last.toString()).put("day",when.day));day=when.day;continue;}
            if(!p.note&&(plain.isEmpty()||HEADER.matcher(plain).matches())){if(!when.day.isEmpty()&&own)day=when.day;if(plain.isEmpty()&&last!=null&&own&&last.optString("time").isEmpty()&&!p.dated()&&!when.time.isEmpty())last.put("time",when.time).put("day",when.day);continue;}
            Matcher bm=BEFORE.matcher(plain);boolean eve=false;if(bm.find()&&!own&&!day.isEmpty()&&bm.start()>0){plain=plain.substring(0,bm.start());eve=true;}bm=AFTER.matcher(plain);if(bm.find()&&bm.start()>2)plain=plain.substring(0,bm.start());
            if(!own&&plain.matches("(?i)remember that .*")&&FACT.matcher(plain).find()){plain=plain.substring(14);p.note=true;}
            if(!own&&plain.matches("(?i)for (?:the|my|our|this|that) (?:\\w+ ?){1,2}"))continue;                     // "for the trip I need to ..."
            boolean no=NO.matcher(plain).find()&&!DUTY.matcher(plain).find(),past=PAST.matcher(plain).find()&&!DUTY.matcher(plain).find()&&!OWN.matcher(plain).find()&&!VERBS.contains(DateEn.f(DateEn.words(plain),0)),state=STATE.matcher(plain).find();
            boolean duty=DUTY.matcher(plain).find()||NEED.matcher(plain).find()||VERBS.contains(DateEn.f(DateEn.words(plain),0));
            boolean vague=own;for(DateEn.Mark m:marks)if(!m.month||!m.loose)vague=false;
            boolean fact=!duty&&!OWN.matcher(plain).find()&&!NOW.matcher(plain).find()&&FACT.matcher(plain).find();
            boolean task=!p.note&&!no&&!past&&!state&&!when.day.isEmpty()&&own&&(!vague||!fact&&!STAYS.matcher(plain).find())||!p.note&&!no&&!past&&!state&&(duty||!fact&&!day.isEmpty());
            if(OWN.matcher(plain).find()&&!own&&day.isEmpty()&&!duty)task=false;                  // "I have two cats"
            if(!task){
                String s=sentence(p.marks.isEmpty()?plain:spoken(w,p,plain));if(s.length()<3)continue;
                if(last==null&&out.length()>0&&!p.note&&out.getJSONObject(out.length()-1).getString("kind").equals("note")){JSONObject n=out.getJSONObject(out.length()-1);n.put("body",n.getString("body")+"\n"+s);continue;}
                out.put(new JSONObject().put("kind","note").put("body",s));last=null;continue;}
            String title=title(plain);if(title.length()<2||title.matches("(?i)nothing(?: else| planned)?|free|day off|off|no plans"))continue;if(title.length()>180)title=title.substring(0,180);
            String d=own?when.day:day;if(!own&&LOOSE.matcher(plain).find())d="";if(eve&&!d.isEmpty()){LocalDate x=LocalDate.parse(d).minusDays(1);if(!x.isBefore(now.toLocalDate()))d=x.toString();}
            last=new JSONObject().put("kind","task").put("title",title).put("day",d).put("time",own?when.time:"").put("repeat",own?when.repeat:"");out.put(last);
            // "every Tuesday and Thursday": her gün için ayrı haftalık görev
            if(!when.repeat.isEmpty())for(DateEn.Mark m:marks)for(int k=1;k<m.days.size()&&out.length()<PlanTalk.MAX;k++){LocalDate x=now.toLocalDate().with(java.time.temporal.TemporalAdjusters.nextOrSame(m.days.get(k)));
                if(x.equals(now.toLocalDate())&&!when.time.isEmpty()&&!LocalTime.parse(when.time).isAfter(now.toLocalTime()))x=x.plusWeeks(1);out.put(new JSONObject(last.toString()).put("day",x.toString()));}
            if(!d.isEmpty()&&when.repeat.isEmpty()&&!eve)day=d;
        }
        return out;
    }
    /** Nota giren cümlede gün ve saat sözleri de kalır. */
    private static String spoken(List<DateEn.Word> w,Part p,String plain){
        int a=Integer.MAX_VALUE,b=0;for(DateEn.Word x:p.w){a=Math.min(a,w.indexOf(x));b=Math.max(b,w.indexOf(x)+1);}for(DateEn.Mark m:p.marks){a=Math.min(a,m.from);b=Math.max(b,m.to);}
        StringBuilder s=new StringBuilder();for(int i=a;i<b&&i<w.size();i++)if(!FILLER.contains(w.get(i).f))s.append(s.length()==0?"":w.get(i).gap==','?", ":" ").append(w.get(i).raw);String t=s.toString();Matcher m=NOTE.matcher(LEAD.matcher(t).replaceFirst("").toLowerCase(Locale.ROOT));if(m.find())t=LEAD.matcher(t).replaceFirst("").substring(m.end()).trim();return NOTED.matcher(t).replaceFirst("");
    }
}
