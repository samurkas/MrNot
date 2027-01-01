package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/**
 * "Defterine sor" için soruyla ilgili not ve görevleri telefonda bulur. Model yalnızca buradan dönenleri okur.
 * Kasa, çöp kutusu ve ekler bu sınıfa hiç verilmez. Android'e bağlı değildir.
 */
final class AskSearch {
    static final class Hit{String kind;JSONObject item;double score;String text;boolean dated;
        String id(){return item.optString("id");}}
    /** Soruda geçen zaman aralığı. late: geciken görevler soruluyor. */
    static final class Range{LocalDate from,to;boolean late;String name="";}
    static final int MAX_NOTES=6,MAX_TASKS=15,MAX_TEXT=1200;
    private static final String[] MONTHS={"ocak","subat","mart","nisan","mayis","haziran","temmuz","agustos","eylul","ekim","kasim","aralik"},
        DAYS={"pazartesi","sali","carsamba","persembe","cuma","cumartesi","pazar"};
    // Harfsiz (fold) yazılmış ekler; uzun olan önce denenir.
    private static final String[] SUFFIX={"iyordum","uyordum","iyorum","uyorum","iyordu","uyordu","ecektim","acaktim","ecegim","acagim","iyor","uyor","ecek","acak","ildi","meli","mali","mek","mak",
        "imiz","umuz","iniz","unuz","lari","leri","larin","lerin","dan","den","tan","ten","nin","nun","yla","yle","lar","ler","dim","dum","tim","tum","mis","mus","lik","luk","dir","dur",
        "da","de","ta","te","na","ne","ni","nu","ya","ye","yi","yu","la","le","si","su","im","um","in","un","di","du","ti","tu","li","lu","ki","ir","er","ar","i","u","a","e","m"};
    private static final Set<String> STOP=new HashSet<>(Arrays.asList(("ne neyi neyin neler nedir neydi zaman nerede nereye nereden kim kimi kime kimin kimden kimdi kac kaca kaci kacta kacinci hangi hangisi hangisiydi nasil neden mi mu miyim muyum "
        +"midir var yok icin ile ve veya ya da de ki bir bu su o ben benim bana beni bende biz bizim sen senin lazim gerek gerekiyor gerekiyordu gereken kadar gun gunu gunum gunler gunleri saat tarih not notum notlarim "
        +"olmali oldu olur olacak ediyor en cok daha hala sey seyler neydi miydi kaldi goster bul yaz soyle hatirlat bugun yarin dun hafta haftaya ay ayin yil in un nin nun yi yu si su ta te la le i u a e m n").split(" ")));
    /** Birbirinin yerine kullanılan günlük sözcükler. Her öbek ";" ile ayrılır. */
    private static final String SAME=
        "sinav imtihan vize final quiz butunleme test;ders okul konu ogretmen hoca;hoca danisman ogretmen profesor;tez bitirme proje;odev proje teslim rapor;not puan ortalama gecme;disci dis dolgu ka"
        +"nal yirmilik;doktor hastane muayene randevu klinik hekim;ilac hap recete tedavi eczane;kan tahlil rapor saglik;goz gozluk lens miyop numara derece;araba arac oto otomobil servis bakim;benzin"
        +" yakit mazot depo;lastik jant balata fren;bisiklet zincir pedal;internet wifi modem ag kablosuz;sifre parola kod pin;petek kombi kalorifer isinma isitma soguk sicak;usta tamirci servis tamir"
        +";bozuk ariza tamir degisecek;market alisveris alinacak bakkal eksik liste;tatil seyahat gezi yolculuk otel somestr;bavul valiz canta esya yanima;ucak ucus bilet havaalani;otobus bilet sefer;"
        +"tren bilet;yurtdisi erasmus degisim pasaport vize;ulke sehir;karadeniz trabzon rize;ege izmir;akdeniz antalya;spor salon antrenman fitness idman;kosu yuruyus;is mulakat gorusme staj;sirket f"
        +"irma isyeri;is mesai vardiya calisma;maas ucret kazanc gelir;kapora pesin avans depozito teminat;masraf gider harcama tutar tuttu;ucret fiyat para lira tl;borc borclu odeme alacak;odemek yat"
        +"irmak son odeme;fatura elektrik su dogalgaz telefon;kira ev sahibi kiraci;ev daire bina apartman site;yonetici apartman aidat;kapi giris zil;evlenmek evleniyor dugun nikah nisan;hediye altin"
        +" taki dogum;dogum yas kutlama;kedi veteriner mama asi parazit;kopek veteriner mama asi;film dizi izlemek sinema;kitap roman okumak sayfa hikaye yazar;yarim yarida bitmedi;tarif yemek pisirme"
        +"k mutfak;corba yemek;kek tatli pasta firin;toplanti gorusme bulusma randevu;hedef karar plan yilbasi;yil sene;burs kyk vakif;belge evrak dosya transkript;mac futbol hali saha;topluluk kulup "
        +"dernek;formul enerji denklem;elestiri geri bildirim yorum duzeltme;dikmek fide balkon cicek saksi;kargo paket iade gonderi;sigorta police kasko;musteri siparis site;fikir proje oneri;program"
        +" takvim plan;arkadas dost;anne baba aile;telefon numara ara;adres konum yer;banka hesap kart kredi;kablo sarj;fotograf resim kamera;ogren kurs egitim sertifika;dil ingilizce;temizlik camasir"
        +" bulasik deterjan";
    private static final Map<String,Set<String>> NEAR=new HashMap<>();
    static{for(String line:SAME.split(";")){String[] g=line.trim().split(" ");for(String a:g)for(String b:g)if(!stem(a).equals(stem(b)))NEAR.computeIfAbsent(stem(a),k->new HashSet<>()).add(stem(b));}}
    private static final Pattern THOUSANDS=Pattern.compile("(\\d)\\.(\\d{3})(?!\\d)"),DAY_MONTH=Pattern.compile("\\b(\\d{1,2})(?:-(\\d{1,2}))? ("+String.join("|",MONTHS)+")[a-z]*(?: (20\\d\\d))?"),
        NUMERIC=Pattern.compile("\\b(\\d{1,2})[./](\\d{1,2})[./](20\\d\\d)\\b"),MONTHLY=Pattern.compile("\\bayin (\\d{1,2})"),CLOCK=Pattern.compile("\\b\\d{1,2}[:.]\\d{2}\\b");
    private AskSearch(){}

    private static Set<String> stop(){return Dil.en?AskEn.STOP:STOP;}
    private static Map<String,Set<String>> like(){return Dil.en?AskEn.NEAR:NEAR;}
    static String stem(String t){
        if(Dil.en)return AskEn.stem(t);
        if(t.isEmpty()||Character.isDigit(t.charAt(0)))return t;
        for(int round=0;round<3;round++){boolean cut=false;
            for(String s:SUFFIX)if(t.length()-s.length()>=(s.length()==1?4:3)&&t.endsWith(s)){t=t.substring(0,t.length()-s.length());cut=true;break;}
            if(!cut)break;}
        return head(t);
    }
    /** İlk beş harf; sondaki yumuşamış ünsüz sertine çevrilir (kitab → kitap, reng → renk). */
    private static String head(String t){
        if(Dil.en)return AskEn.stem(t);
        if(t.isEmpty()||Character.isDigit(t.charAt(0)))return t;
        if(t.length()>5)t=t.substring(0,5);
        char c=t.charAt(t.length()-1);
        return c=='b'?t.substring(0,t.length()-1)+'p':c=='d'?t.substring(0,t.length()-1)+'t':c=='g'?t.substring(0,t.length()-1)+'k':t;
    }
    static List<String> words(String s){
        List<String> out=new ArrayList<>();for(String w:(Dil.en?AskEn.digits(SmartDate.fold(s)):THOUSANDS.matcher(SmartDate.fold(s)).replaceAll("$1$2")).split("[^a-z0-9]+"))if(!w.isEmpty())out.add(w);return out;
    }
    private static Map<String,Double> terms(String question,double weight){
        Map<String,Double> out=new LinkedHashMap<>();
        for(String w:words(question)){
            if(stop().contains(w)||w.length()<2)continue;String s=stem(w),h=head(w);out.merge(s,weight,Math::max);if(!h.equals(s))out.merge(h,weight*0.6,Math::max);
            for(String k:new String[]{s,h})for(String n:like().getOrDefault(k,Collections.emptySet()))out.merge(n,weight*0.45,Math::max);
        }
        return out;
    }

    // ---------- soru zamanı ----------
    static Range range(String question,LocalDate today){
        if(Dil.en)return AskEn.range(question,today);
        String q=" "+String.join(" ",words(question))+" ";Range r=new Range();
        if(q.matches(".* (gecik|geciken|gecikmis|kacird|suresi gec).*"))r.late=true;
        LocalDate monday=today.minusDays(today.getDayOfWeek().getValue()-1);
        if(q.contains(" bu hafta sonu ")||q.contains(" hafta sonu ")){r.from=monday.plusDays(5);r.to=monday.plusDays(6);r.name="Hafta sonu";}
        else if(q.matches(".* (haftaya|gelecek hafta|onumuzdeki hafta|obur hafta) .*")){r.from=monday.plusDays(7);r.to=monday.plusDays(13);r.name="Haftaya";}
        else if(q.contains(" bu hafta ")){r.from=today;r.to=monday.plusDays(6);r.name="Bu hafta";}
        else if(q.matches(".* bugun[a-z]* .*")||q.contains(" bu aksam ")||q.contains(" bu gece ")){r.from=r.to=today;r.name="Bugün";}
        else if(q.matches(".* yarin[a-z]* .*")&&!q.contains(" yarin degil ")){r.from=r.to=today.plusDays(1);r.name="Yarın";}
        else if(q.matches(".* (obur gun|ertesi gun) .*")){r.from=r.to=today.plusDays(2);r.name="Öbür gün";}
        else if(q.contains(" dun ")){r.from=r.to=today.minusDays(1);r.name="Dün";}
        else if(q.contains(" bu ay ")){r.from=today;r.to=YearMonth.from(today).atEndOfMonth();r.name="Bu ay";}
        else if(q.matches(".* (gelecek|onumuzdeki) ay .*")){YearMonth m=YearMonth.from(today).plusMonths(1);r.from=m.atDay(1);r.to=m.atEndOfMonth();r.name="Gelecek ay";}
        if(r.from!=null)return r;
        Matcher m=DAY_MONTH.matcher(q);if(m.find()){r.from=r.to=date(today,today,m.group(1),m.group(3),m.group(4));return r;}
        m=MONTHLY.matcher(q);if(m.find()){int d=Integer.parseInt(m.group(1));if(d>=1&&d<=28){LocalDate x=today.withDayOfMonth(d);r.from=r.to=x.isBefore(today)?x.plusMonths(1):x;return r;}}
        for(int i=0;i<7;i++)if(q.matches(".* "+DAYS[i]+"(ye|ya|si|yi|leri|lari)? .*")){int ahead=(i+1-today.getDayOfWeek().getValue()+7)%7;r.from=r.to=today.plusDays(ahead);return r;}
        for(int i=0;i<12;i++)if(q.matches(".* "+MONTHS[i]+"(ta|da|te|de|ayinda)? .*")){YearMonth y=YearMonth.of(today.getYear(),i+1);if(y.isBefore(YearMonth.from(today)))y=y.plusYears(1);r.from=y.atDay(1);r.to=y.atEndOfMonth();return r;}
        return r;
    }
    private static LocalDate date(LocalDate written,LocalDate fallback,String day,String month,String year){
        try{int m=Arrays.asList(MONTHS).indexOf(month)+1;LocalDate d=LocalDate.of(year!=null?Integer.parseInt(year):written.getYear(),m,Integer.parseInt(day));
            return year==null&&d.isBefore(written.minusDays(120))?d.plusYears(1):d;}catch(DateTimeException e){return fallback;}
    }
    /** Not metninde aralığa düşen bir gün geçiyor mu? "18 Ocak", "18.01.2027", "ayın 22'si", "her perşembe" ve taze notlarda "cuma akşamı" tanınır. */
    static boolean touches(String text,LocalDate written,LocalDate from,LocalDate to){
        if(Dil.en)return AskEn.touches(text,written,from,to);
        String s=SmartDate.fold(text).replaceAll("['’]"," ");long span=to.toEpochDay()-from.toEpochDay();
        Matcher m=DAY_MONTH.matcher(s);
        while(m.find()){LocalDate a=date(written,null,m.group(1),m.group(3),m.group(4)),b=m.group(2)==null?a:date(written,null,m.group(2),m.group(3),m.group(4));if(a!=null&&b!=null&&!b.isBefore(from)&&!a.isAfter(to))return true;}
        m=NUMERIC.matcher(s);while(m.find())try{LocalDate d=LocalDate.of(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1)));if(!d.isBefore(from)&&!d.isAfter(to))return true;}catch(DateTimeException ignored){}
        m=MONTHLY.matcher(s);while(m.find()){int d=Integer.parseInt(m.group(1));if(span<7)for(LocalDate x=from;!x.isAfter(to);x=x.plusDays(1))if(x.getDayOfMonth()==d)return true;}
        String plain=DAY_MONTH.matcher(s).replaceAll(" # ").replaceAll("# *,? *("+String.join("|",DAYS)+")"," ");
        boolean fresh=!written.isBefore(from.minusDays(6));
        for(int i=0;i<7;i++){
            if(!Pattern.compile("\\b"+DAYS[i]+"(?:ye|ya|yi|den|dan|leri|lari)?\\b").matcher(plain).find())continue;
            if(span>=6&&!fresh)continue;
            for(LocalDate x=from;!x.isAfter(to)&&span<14;x=x.plusDays(1))if(x.getDayOfWeek().getValue()==i+1)return true;
        }
        if(fresh)for(int k=0;k<2;k++){LocalDate d=written.plusDays(k);if(Pattern.compile(k==0?"\\bbugun":"\\byarin\\b").matcher(plain).find()&&!d.isBefore(from)&&!d.isAfter(to))return true;}
        return false;
    }

    private static final Pattern PLAIN=Pattern.compile("hafta(ya|nin|da)?|sonu|bugun[a-z]*|yarin[a-z]*|gecik[a-z]*|kacird[a-z]*|tarihsiz|tarih[a-z]*|belli|belirsiz|gorev[a-z]*|is|isim|isler[a-z]*|yap[a-z]*|plan[a-z]*|program[a-z]*|unut[a-z]*|gelecek|onumuzdeki|obur|ertesi|aksam|gece|sabah|kalan|acik|listele|sirala|hangileri|olmayan|olan|vardi|varmis|bekleyen|[su]?[iu]?nd[ae]|\\d{1,2}|"
        +String.join("[a-z]*|",DAYS)+"[a-z]*|"+String.join("[a-z]*|",MONTHS)+"[a-z]*");
    /** "Yarın ne var?", "geciken işlerim" gibi, konusu olmayan sorular: cevabı model yazmaz, günü tutan kayıtlar sayılır. */
    private static boolean plain(String w){return (Dil.en?AskEn.PLAIN:PLAIN).matcher(w).matches()||Dil.en&&w.matches("today|tomorrow|tonight|week|month|tasks?|time|yesterday");}
    static boolean listing(String question,LocalDate today){
        boolean asks=false;for(String w:words(question)){boolean p=plain(w);if(!p&&!stop().contains(w))return false;asks|=p;}
        return asks;
    }
    /** Notta aralığa düşen günün geçtiği ilk satır ya da cümle. */
    static String dayLine(String body,LocalDate written,Range r){
        if(r.from!=null)for(String x:(Dil.en?AskEn.lines(body):body.split("(?<=[.!?])\\s+(?=[^\\d\\s])|\\n+")))if(touches(x,written,r.from,r.to))return x.trim().length()>160?x.trim().substring(0,157).trim()+"…":x.trim();
        return "";
    }

    private static final Pattern VERB=Pattern.compile(".*(yor(um|sun|uz|du|dum|duk|lar)?|[ae]ca[gk](im|iz|ti|tim|sin)?|[ae]ce[gk](im|iz|ti|tim|sin)?|mist?i(m|k|n)?|mustu(m|k|n)?|[dt][iu](m|k|n|niz|nuz|ler|lar)?|m[ae]l[iu](yim|yiz|y[dt]i[mk]?)?|m[ae][mk]|[iu]rs[ae]m?|[ae]rs[ae]m?|[ae]yim|[ae]lim|[iu]yim|m[ae]y[iu]|m[ae]si)$");
    /** Soruda geçip cevabın dayandığı kayıtlarda hiç geçmeyen adlar ("halamın", "kimya"). Fiiller ve gün sözleri sayılmaz. */
    static List<String> missing(String question,List<String> sources){
        Set<String> have=new HashSet<>();for(String t:sources)for(String w:words(t)){have.add(stem(w));have.add(head(w));}
        List<String> out=new ArrayList<>();
        for(String raw:question.split("[^\\p{L}\\p{N}'’]+")){
            List<String> w=words(raw.replaceAll("['’].*",""));if(w.size()!=1)continue;String x=w.get(0);
            if(x.length()<3||Character.isDigit(x.charAt(0))||stop().contains(x)||(Dil.en?x.matches("mr|mrs|ms|miss|dr|prof|sir")||AskEn.VERB.matcher(x).matches():x.matches("(hanim|bey|hoca|hocam|usta)[a-z]{0,3}")||VERB.matcher(x).matches())||plain(x))continue;
            String s=stem(x),h=head(x);boolean found=have.contains(s)||have.contains(h);
            if(!Dil.en||!AskEn.PET.matcher(x).matches())for(String k:new String[]{s,h})for(String n:like().getOrDefault(k,Collections.emptySet()))found|=have.contains(n);
            for(String v:have)if(!found&&v.length()>=4&&s.length()>=4&&near(s,v))found=true;
            if(!found)out.add(raw);
        }
        return out;
    }
    private static final Pattern KIN=Pattern.compile("(anne|baba|kardes|abla|abi|agabey|hala|teyze|dayi|amca|kuzen|dede|nine|yenge|eniste|yegen|kayin|esim|karim|kocam|oglum|kizim|sevgili|nisanli)[a-z]*");
    /** İngilizce soruda en az iki ad sözcüğü var ve kayıtta hiçbiri geçmiyorsa ("fridge warranty") cevap başka bir şey hakkındadır. */
    static boolean unrelated(String question,List<String> missing){
        if(!Dil.en||missing.size()<2)return false;int n=0;for(String raw:question.split("[^\\p{L}\\p{N}'’]+")){String x=raw.replaceAll("['’].*","").toLowerCase(Locale.ROOT);if(x.length()>2&&!stop().contains(x)&&!AskEn.VERB.matcher(x).matches()&&!plain(x))n++;}
        return missing.size()>=n;
    }
    /** missing içindeki söz bir yakını ya da özel adı gösteriyor mu? "Halamın doğum günü" sorusu annenin doğum günüyle cevaplanamaz. */
    static boolean named(String question,List<String> missing){
        for(String w:missing){if(Dil.en&&AskEn.PET.matcher(w.toLowerCase(Locale.ROOT).replaceAll("['’]s?$","")).matches())return true;if((Dil.en?AskEn.KIN:KIN).matcher(SmartDate.fold(Dil.en?w.replaceAll("['’]s?$",""):w)).matches())return true;boolean first=question.trim().startsWith(w);if(w.matches(".*['’].*")||!first&&Character.isUpperCase(w.charAt(0)))return true;}
        return false;
    }
    /** "yarın", "pazar günü", "22 Ocak'a kadar", "ayın 22'si" gibi bir sözün günü; notun yazıldığı güne göre. Gün yoksa null. */
    static LocalDate when(String phrase,LocalDate written){
        if(Dil.en)return AskEn.when(phrase,written);
        String s=SmartDate.fold(phrase).replaceAll("['’]"," ");
        Matcher m=DAY_MONTH.matcher(s);if(m.find())return date(written,null,m.group(1),m.group(3),m.group(4));
        m=NUMERIC.matcher(s);if(m.find())try{return LocalDate.of(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1)));}catch(DateTimeException e){return null;}
        m=MONTHLY.matcher(s);if(m.find()){int d=Integer.parseInt(m.group(1));if(d>=1&&d<=28){LocalDate x=written.withDayOfMonth(d);return x.isBefore(written)?x.plusMonths(1):x;}return null;}
        String w=" "+s.replaceAll("[^a-z0-9]+"," ")+" ";
        if(w.contains(" bugun ")||w.contains(" bu aksam ")||w.contains(" bu gece "))return written;
        if(w.matches(".* (obur gun|yarin degil).*"))return written.plusDays(2);
        if(w.contains(" yarin "))return written.plusDays(1);
        boolean next=w.matches(".* (haftaya|gelecek hafta|onumuzdeki hafta) .*");LocalDate monday=written.minusDays(written.getDayOfWeek().getValue()-1);
        for(int i=6;i>=0;i--)if(w.matches(".* "+DAYS[i]+"(ye|ya|yi|den|dan|leri|lari)? .*"))return next?monday.plusDays(7+i):written.plusDays((i+1-written.getDayOfWeek().getValue()+7)%7);
        if(w.contains(" hafta sonu "))return monday.plusDays(next?12:5);
        return null;
    }

    // ---------- arama ----------
    private static final class Doc{Hit hit;Map<String,Double> tf=new HashMap<>();double len;String raw;}
    private static Doc doc(String kind,JSONObject o,ZoneId zone){
        Doc d=new Doc();d.hit=new Hit();d.hit.kind=kind;d.hit.item=o;String title=o.optString("title"),body=o.optString("body");
        d.raw=title+"\n"+body;add(d,title,2.2);add(d,body,1);if(kind.equals("notes"))add(d,o.optString("tag"),0.5);
        return d;
    }
    private static void add(Doc d,String text,double w){for(String x:words(text)){if(x.length()<2)continue;String s=stem(x),h=head(x);d.tf.merge(s,w,Double::sum);if(!h.equals(s))d.tf.merge(h,w,Double::sum);d.len+=1;}}
    static LocalDate written(JSONObject note,ZoneId zone){return Instant.ofEpochMilli(note.optLong("updated")).atZone(zone).toLocalDate();}

    /** extra: modelin önerdiği ek arama sözcükleri (yoksa boş). previous: bir önceki soru; "peki saat kaçta?" gibi kısa sorularda kullanılır. */
    static List<Hit> find(JSONArray notes,JSONArray tasks,String question,String previous,List<String> extra,LocalDateTime now,ZoneId zone) throws Exception {return find(notes,tasks,question,previous,extra,now,zone,MAX_NOTES,MAX_TASKS);}
    static List<Hit> find(JSONArray notes,JSONArray tasks,String question,String previous,List<String> extra,LocalDateTime now,ZoneId zone,int maxNotes,int maxTasks) throws Exception {
        LocalDate today=now.toLocalDate();Range r=range(question,today);Map<String,Double> q=terms(question,1);
        if(q.size()<2&&previous!=null&&!previous.isEmpty()){for(Map.Entry<String,Double> e:terms(previous,0.6).entrySet())q.merge(e.getKey(),e.getValue(),Math::max);if(r.from==null&&!r.late)r=range(previous,today);}
        for(String x:extra)for(Map.Entry<String,Double> e:terms(x,0.6).entrySet())q.merge(e.getKey(),e.getValue(),Math::max);
        List<Doc> docs=new ArrayList<>();
        for(int i=0;i<notes.length();i++)docs.add(doc("notes",notes.getJSONObject(i),zone));
        for(int i=0;i<tasks.length();i++)docs.add(doc("tasks",tasks.getJSONObject(i),zone));
        Map<String,Integer> df=new HashMap<>();double avg=1;for(Doc d:docs){avg+=d.len;for(String t:d.tf.keySet())df.merge(t,1,Integer::sum);}avg/=Math.max(1,docs.size());
        // Defterde hiç geçmeyen sözcük için yazım yanlışı ya da ünlü düşmesi payı: tek harf farklı kökler.
        for(String t:new ArrayList<>(q.keySet()))if(!df.containsKey(t)&&t.length()>=4&&!Character.isDigit(t.charAt(0)))for(String v:df.keySet())if(v.length()>=4&&near(t,v))q.merge(v,q.get(t)*0.6,Math::max);
        String fq=" "+String.join(" ",words(question))+" ";
        boolean money=fq.matches(".* (ne kadar|kaca|mal oldu|ucret|fiyat|borc[a-z]*|odeme[a-z]*|alacagim) .*"),when=fq.matches(".* (ne zaman|saat kac[a-z]*|kacta|hangi gun[a-z]*) .*");
        if(Dil.en){money=AskEn.MONEY.matcher(fq).matches();when=AskEn.WHEN.matcher(fq).matches();}
        double top=0;
        for(Doc d:docs){double s=0;
            for(Map.Entry<String,Double> e:q.entrySet()){double tf=d.tf.getOrDefault(e.getKey(),0.0);if(tf==0)continue;int n=df.get(e.getKey());
                s+=e.getValue()*Math.log(1+(docs.size()-n+0.5)/(n+0.5))*tf*2.2/(tf+1.2*(0.4+0.6*d.len/avg));}
            if(s>0){String f=SmartDate.fold(d.raw);
                if(money&&f.matches(Dil.en?"(?s).*(?:[$€£] ?\\d|\\d ?(?:dollars?|euros?|pounds?|usd|eur|gbp|bucks)).*":"(?s).*\\d ?tl\\b.*"))s*=1.15;
                if(when&&(d.hit.item.optString("day").length()>0||CLOCK.matcher(f).find()||(Dil.en?AskEn.when(d.raw,today)!=null:DAY_MONTH.matcher(f).find())))s*=1.15;
                if(d.hit.item.optBoolean("done"))s*=0.5;}
            d.hit.score=s;top=Math.max(top,s);
        }
        List<Hit> byWord=new ArrayList<>(),byDay=new ArrayList<>(),open=new ArrayList<>();
        boolean listing=fq.matches(".* (gorev[a-z]*|islerim|isim|yapmam|yapacag[a-z]*|yapilacak[a-z]*|planim|programim|ne var|neler var|ne kaldi|unut[a-z]*) .*");
        if(Dil.en)listing=AskEn.LISTING.matcher(fq).matches();
        for(Doc d:docs){Hit h=d.hit;String day=h.item.optString("day");boolean task=h.kind.equals("tasks"),done=h.item.optBoolean("done");
            if(h.score>0&&h.score>=top*0.3)byWord.add(h);
            if(task){
                if(r.late&&!done&&!day.isEmpty()&&day.compareTo(today.toString())<0)byDay.add(h);
                else if(r.from!=null&&!day.isEmpty()&&day.compareTo(r.from.toString())>=0&&day.compareTo(r.to.toString())<=0)byDay.add(h);
                else if(listing&&r.from==null&&!r.late&&!done)open.add(h);
            }else if(r.from!=null&&touches(d.raw,written(h.item,zone),r.from,r.to))byDay.add(h);
        }
        byWord.sort((a,b)->Double.compare(b.score,a.score));
        byDay.sort(Comparator.comparing((Hit h)->h.item.optString("day","")).thenComparing(h->h.item.optString("time","")).thenComparing(h->-h.score));
        open.sort(Comparator.comparing((Hit h)->h.item.optString("day").isEmpty()?"9":h.item.optString("day")));
        if(Dil.en?AskEn.UNDATED.matcher(fq).matches():fq.matches(".* (tarihsiz|tarihi (belli olmayan|yok|olmayan)|gunu (belli olmayan|olmayan)) .*"))for(Doc d:docs)if(d.hit.kind.equals("tasks")&&!d.hit.item.optBoolean("done")&&d.hit.item.optString("day").isEmpty())byDay.add(d.hit);
        LinkedHashSet<Hit> out=new LinkedHashSet<>();int n=0,t=0;
        for(Hit h:byWord)if(h.kind.equals("notes")?n<maxNotes:t<maxNotes){out.add(h);if(h.kind.equals("notes"))n++;else t++;}
        n=0;for(Hit h:byDay){h.dated=true;if(h.kind.equals("notes")?n++<maxNotes:t++<maxTasks)out.add(h);}
        for(Hit h:open)if(t++<maxTasks)out.add(h);
        for(Hit h:out)if(h.kind.equals("notes"))h.text=passage(h.item.optString("body"),q.keySet());
        return new ArrayList<>(out);
    }
    private static boolean near(String a,String b){
        if(Math.abs(a.length()-b.length())>1||a.charAt(0)!=b.charAt(0))return false;int i=0,j=0,miss=0;
        while(i<a.length()&&j<b.length()){if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}if(++miss>1)return false;if(a.length()>b.length())i++;else if(a.length()<b.length())j++;else{i++;j++;}}
        return miss+(a.length()-i)+(b.length()-j)<=1;
    }
    /** Notta soruyla en çok ortak sözcüğü olan satır ya da cümle; kayıt listesinde başlığın altında gösterilir. */
    static String line(String body,String question,String previous){
        Map<String,Double> q=terms(question,1);if(q.size()<2&&previous!=null)for(Map.Entry<String,Double> e:terms(previous,0.6).entrySet())q.merge(e.getKey(),e.getValue(),Math::max);
        String best="";double top=-1;for(String s:(Dil.en?AskEn.lines(body):body.split("(?<=[.!?])\\s+|\\n+"))){s=s.trim();if(s.isEmpty())continue;double n=0;Set<String> seen=new HashSet<>();for(String w:words(s)){seen.add(stem(w));seen.add(head(w));}for(Map.Entry<String,Double> e:q.entrySet())if(seen.contains(e.getKey()))n+=e.getValue();if(n>top){top=n;best=s;}}
        return best.length()>160?best.substring(0,157).trim()+"…":best;
    }
    /** Uzun notun yalnızca soruyla ilgili bölümleri alınır; atlanan yer "…" ile belli edilir. */
    static String passage(String body,Set<String> q){
        if(body.length()<=MAX_TEXT)return body;
        List<String> parts=new ArrayList<>();StringBuilder cur=new StringBuilder();
        for(String s:body.split("(?<=[.!?])\\s+|\\n+")){while(s.length()>400){parts.add(s.substring(0,400));s=s.substring(400);}if(cur.length()+s.length()>400&&cur.length()>0){parts.add(cur.toString());cur.setLength(0);}cur.append(cur.length()>0?"\n":"").append(s);}
        if(cur.length()>0)parts.add(cur.toString());
        Integer[] order=new Integer[parts.size()];double[] score=new double[parts.size()];
        for(int i=0;i<order.length;i++){order[i]=i;Set<String> seen=new HashSet<>();for(String w:words(parts.get(i)))seen.add(stem(w));for(String t:q)if(seen.contains(t))score[i]++;score[i]-=i*0.001;}
        Arrays.sort(order,(a,b)->Double.compare(score[b],score[a]));
        TreeSet<Integer> keep=new TreeSet<>(Arrays.asList(order).subList(0,Math.min(3,order.length)));
        StringBuilder out=new StringBuilder();int last=-1;for(int i:keep){if(i!=last+1)out.append("… ");out.append(parts.get(i)).append('\n');last=i;}
        return out.append(last<parts.size()-1?"…":"").toString().trim();
    }
}
