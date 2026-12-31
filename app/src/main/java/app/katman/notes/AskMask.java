package app.katman.notes;

import java.util.*;
import java.util.regex.*;

/**
 * Telefondan çıkacak metindeki şifre, kart, IBAN, T.C. kimlik, telefon ve e-postayı yer tutucuya çevirir; cevapta geri koyar.
 * Kalıba uymayan sırları (örneğin düz cümle içinde geçen bir şifre) tanıyamaz.
 */
final class AskMask {
    private static final Pattern MAIL=Pattern.compile("[\\p{L}0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"),
        IBAN=Pattern.compile("\\bTR\\s?\\d{2}(?:\\s?\\d{4}){5}\\s?\\d{2}\\b",Pattern.CASE_INSENSITIVE),CARD=Pattern.compile("(?<!\\d)\\d(?:[ -]?\\d){12,18}(?!\\d)"),
        PHONE=Pattern.compile("(?<![\\d])(?:\\+?90[ -]?|0)?\\(?[2-5]\\d{2}\\)?[ -]?\\d{3}[ -]?\\d{2}[ -]?\\d{2}(?!\\d)"),PERSON=Pattern.compile("(?<!\\d)[1-9]\\d{10}(?!\\d)"),
        SECRET=Pattern.compile("((?:şifre|sifre|parola|password|pin|kod|cvv|anahtar)\\p{L}{0,6}\\s*(?:[:=]\\s*|\\s(?=\\S*\\d)))(\\S{3,})",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE),
        MARK=Pattern.compile("\\[?\\b(SIFRE|KART|IBAN|KIMLIK|TELEFON|EPOSTA)_(\\d+)\\b\\]?");
    private final Map<String,String> marks=new LinkedHashMap<>();private final Map<String,Integer> count=new HashMap<>();

    String hide(String s){
        s=swap(s,MAIL,"EPOSTA",0,x->true);s=swap(s,IBAN,"IBAN",0,x->true);s=swap(s,SECRET,"SIFRE",2,x->!MARK.matcher(x).find());
        s=swap(s,CARD,"KART",0,x->luhn(x.replaceAll("\\D","")));s=swap(s,PERSON,"KIMLIK",0,AskMask::person);return swap(s,PHONE,"TELEFON",0,x->true);
    }
    /** Cevaptaki yer tutucuları asıl değerleriyle değiştirir. Tanınmayan yer tutucu olduğu gibi kalmaz, "(gizli)" yazılır. */
    String show(String s){
        Matcher m=MARK.matcher(s);StringBuffer out=new StringBuffer();
        while(m.find()){String v=null;for(Map.Entry<String,String> e:marks.entrySet())if(e.getValue().equals("["+m.group(1)+"_"+m.group(2)+"]"))v=e.getKey();m.appendReplacement(out,Matcher.quoteReplacement(v==null?"(gizli)":v));}
        return m.appendTail(out).toString();
    }
    int size(){return marks.size();}
    private interface Test{boolean ok(String s);}
    private String swap(String s,Pattern p,String kind,int group,Test test){
        Matcher m=p.matcher(s);StringBuilder out=new StringBuilder();int from=0;
        while(m.find()){String v=m.group(group);if(!test.ok(v))continue;String tail="";if(kind.equals("SIFRE")){String core=v.replaceAll("[.,;!?)]+$","");tail=v.substring(core.length());v=core;if(v.length()<3)continue;}
            String mark=marks.get(v);if(mark==null){mark="["+kind+"_"+count.merge(kind,1,Integer::sum)+"]";marks.put(v,mark);}
            out.append(s,from,m.start(group)).append(mark).append(tail);from=m.end(group);}
        return out.append(s.substring(from)).toString();
    }
    private static boolean luhn(String d){
        if(d.length()<13)return false;int sum=0;for(int i=0;i<d.length();i++){int x=d.charAt(d.length()-1-i)-'0';if(i%2==1&&(x*=2)>9)x-=9;sum+=x;}return sum%10==0;
    }
    private static boolean person(String d){
        int odd=0,even=0,all=0;for(int i=0;i<9;i++){int x=d.charAt(i)-'0';if(i%2==0)odd+=x;else even+=x;}
        for(int i=0;i<10;i++)all+=d.charAt(i)-'0';return ((odd*7-even)%10+10)%10==d.charAt(9)-'0'&&all%10==d.charAt(10)-'0';
    }
}
