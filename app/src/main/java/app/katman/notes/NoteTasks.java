package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uzun bir notun içindeki işleri bulur: notu cümlelere böler, her cümleyi modelden geçirir, günü ya da saati olanları
 * görev adayı sayar. Yalnızca önerir; not değişmez, kullanıcı seçmeden görev oluşmaz. Android'e bağlı değildir.
 */
final class NoteTasks {
    private static final int MAX_SENTENCES=80,MAX_FOUND=20;
    // Nokta; "9.30", "15.01", "Dr.", "vb." gibi yerlerde cümle bitirmez.
    private static final Pattern END=Pattern.compile("[!?;]+(?=\\s|$)|(?<![0-9])\\.+(?=\\s|$)|(?<=[0-9])\\.(?=\\s+\\p{Lu}|\\s*$)");
    private static final List<String> SHORT=Arrays.asList("dr","prof","doc","av","sn","no","vb","vs","örn","saat","tel","bkz","mah","cad","sok","apt","öğr","gör"),
        SHORT_EN=Arrays.asList("mr","mrs","ms","dr","prof","st","no","vs","etc","approx","apt","ave","jr","sr","dept","ext","tel","e.g","i.e","a.m","p.m");
    private static final Pattern BULLET=Pattern.compile("^\\s*(?:[-*•·–>✓☐□]+|\\(?\\d{1,2}[.)](?=\\s))\\s*"),
        PAST=Pattern.compile("(?:[dt][iu](?:m|n|k|niz|nuz|ler|lar)?|m[iu]s(?:[iu]m|[dt][iu]r?|[iu]z|l[ae]r)?)$"),
        NOT_NOW=Pattern.compile("(?:^|\\s)(?:yok|yoktu|degil|iptal|iptaldi|ertelendi|tatil|gecti|bitti)$"),
        TAIL=Pattern.compile("\\s+(?:var|olacak|yapılacak|lazım|gerek|gerekiyor)$");
    private static final List<String> NOT_PAST=Arrays.asList("yedi","simdi","kendi","kedi","yemis","gumus","hadi","haydi","yeni","adi");
    private static final Pattern OVER_EN=Pattern.compile("(?i)\\b(?:yesterday|last (?:week|month|year|night|time)|ago|was|were|cancell?ed|delayed|postponed|called off|valid until|valid through|since)\\b");
    private NoteTasks(){}

    static List<String> split(String text){
        List<String> out=new ArrayList<>();
        for(String raw:text.split("[\\r\\n]+")){
            String line=BULLET.matcher(raw).replaceFirst("").trim();int from=0;Matcher m=END.matcher(line);
            while(m.find()){
                if(line.charAt(m.start())=='.'){
                    int a=m.start();while(a>from&&Character.isLetter(line.charAt(a-1)))a--;
                    if((Dil.en?SHORT_EN:SHORT).contains(SmartTask.lower(line.substring(a,m.start()))))continue;
                }
                add(out,line.substring(from,m.end()));from=m.end();
            }
            add(out,line.substring(from));
            if(out.size()>=MAX_SENTENCES)return out.subList(0,MAX_SENTENCES);
        }
        return out;
    }
    private static void add(List<String> out,String s){s=s.trim();if(s.length()>=6&&s.length()<=220)out.add(s);}

    /** Olmuş bitmiş, iptal ya da soru olan cümle görev sayılmaz. */
    static boolean plan(String sentence){
        if(sentence.endsWith("?"))return false;
        String s=SmartDate.fold(sentence).replaceAll("[^a-z0-9 ]+"," ").trim();
        String last=s.substring(s.lastIndexOf(' ')+1);
        return !NOT_NOW.matcher(s).find()&&(NOT_PAST.contains(last)||last.length()<4||!PAST.matcher(last).find());
    }

    /** Günü olmayan cümlede "gece", "yedi" gibi tek bir sözcük saat sayılmaz; rakam ya da "saat" aranır. */
    private static boolean dated(List<SmartTask.Span> spans){
        for(SmartTask.Span x:spans)if(x.type.equals("DATE")||x.type.equals("REPEAT")||x.type.equals("TIME")&&x.text.matches("(?iu).*(\\d|saat).*"))return true;
        return false;
    }

    static JSONArray find(SmartTask model,String text,LocalDateTime now,BooleanSupplier stop) throws Exception {
        if(Dil.en)return english(text,now,stop);
        JSONArray out=new JSONArray();List<String> seen=new ArrayList<>();
        for(String s:split(text)){
            if(stop.getAsBoolean()||out.length()>=MAX_FOUND)break;
            if(!plan(s))continue;
            List<SmartTask.Span> spans=model.read(s).spans;SmartDate.When w=SmartDate.of(s,spans,now,"");
            if(w.day.isEmpty()||!dated(spans))continue;
            String title=TAIL.matcher(w.rest.replaceAll("[.!;:,\\s]+$","")).replaceFirst("").trim();
            if(title.length()<3||title.length()>120||!title.matches(".*\\p{L}{2}.*")||seen.contains(title+w.day))continue;
            seen.add(title+w.day);
            out.put(new JSONObject().put("title",title).put("day",w.day).put("time",w.time).put("repeat",w.repeat));
        }
        return out;
    }
    /** İngilizcede cümle, sesle planın kurallarıyla okunur: olmuş, iptal edilmiş ya da yapılmayacak olan zaten görev sayılmaz. */
    private static JSONArray english(String text,LocalDateTime now,BooleanSupplier stop) throws Exception {
        JSONArray out=new JSONArray();List<String> seen=new ArrayList<>();
        for(String s:split(text)){
            if(stop.getAsBoolean())break;boolean dated=false,any=false;for(DateEn.Mark m:DateEn.all(DateEn.words(s),now)){any=true;dated|=!m.kind.equals("TIME")||m.later!=null;}
            if(!any||s.endsWith("?")||OVER_EN.matcher(s).find()||!dated&&PlanEn.info(s))continue;
            JSONArray found=PlanEn.read(s,now);
            for(int i=0;i<found.length()&&out.length()<MAX_FOUND;i++){JSONObject t=found.getJSONObject(i);
                if(!t.getString("kind").equals("task")||t.getString("day").isEmpty())continue;String title=t.getString("title").replaceAll("[.!;:,\\s]+$","");
                if(title.length()<5||title.length()>120||seen.contains(title+t.getString("day")))continue;
                seen.add(title+t.getString("day"));out.put(new JSONObject().put("title",title).put("day",t.getString("day")).put("time",t.getString("time")).put("repeat",t.getString("repeat")));}
        }
        return out;
    }
}
