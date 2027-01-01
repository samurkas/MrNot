package app.katman.notes;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.JSONObject;

/**
 * Ekran yazılarının dili. Kaynak dil Türkçedir: kodda Türkçe yazı durur, t() onu seçili dildeki karşılığına çevirir.
 * Karşılıklar assets/dil/en.json içindedir; ekran (ui.js) ve Java aynı dosyayı kullanır. Yeni dil eklemek yeni bir dosya eklemektir.
 * Saklanan değerler (etiket adı gibi) her dilde aynı kalır, yalnızca gösterilirken çevrilir; böylece iki telefon farklı dilde de eşitlenir.
 * Android'e bağlı değildir; telefondaki seçimi DilSecimi uygular.
 */
final class Dil {
    static final Locale TR=new Locale("tr","TR");
    private static volatile Map<String,String> words=Collections.emptyMap();
    /** Ekran İngilizce mi? Konuşma ve tarih anlama kuralları da buna göre seçilir. */
    static volatile boolean en;
    /** Gün ve ay adları, sayı biçimi. */
    static volatile Locale locale=TR;
    /** "7:00 PM" yazılsın mı? Türkçede hep 24 saat. */
    static volatile boolean h12;
    /** "3/4" ABD'de 4 Mart, öteki yerlerde 3 Nisan'dır. */
    static volatile boolean monthFirst;
    private Dil(){}

    static void turkish(){words=Collections.emptyMap();en=h12=monthFirst=false;locale=TR;}
    static void english(String json,Locale place,boolean twelve) throws Exception {
        Map<String,String> m=new HashMap<>();JSONObject o=new JSONObject(json);for(Iterator<String> it=o.keys();it.hasNext();){String k=it.next();m.put(k,o.getString(k));}
        words=m;locale=place;h12=twelve;monthFirst=place.getCountry().isEmpty()||Arrays.asList("US","PH","FM","MH","PW","GU","PR").contains(place.getCountry());en=true;
    }
    static String read(InputStream in) throws IOException {
        try(InputStream s=in){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] x=new byte[8192];for(int n;(n=s.read(x))>0;)b.write(x,0,n);return new String(b.toByteArray(),StandardCharsets.UTF_8);}
    }

    /** Yazının seçili dildeki hâli. {0}, {1} yerine verilenler konur. Karşılığı yoksa Türkçesi kalır. */
    static String t(String tr,Object... x){String s=words.getOrDefault(tr,tr);return x.length==0?s:put(s,x);}
    /** Sayılı yazı: {0} sayının yeridir. İngilizcede "1 task|{0} tasks" gibi tekil ve çoğul ayrı yazılır. */
    static String n(int count,String tr,Object... x){
        String s=words.getOrDefault(tr,tr);int i=s.indexOf('|');if(i>=0)s=count==1?s.substring(0,i):s.substring(i+1);
        Object[] all=new Object[x.length+1];all[0]=count;System.arraycopy(x,0,all,1,x.length);return put(s,all);
    }
    private static String put(String s,Object[] x){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='{'&&i+2<s.length()&&s.charAt(i+2)=='}'&&s.charAt(i+1)-'0'<x.length&&s.charAt(i+1)>='0'){b.append(x[s.charAt(i+1)-'0']);i+=2;}else b.append(c);}
        return b.toString();
    }

    // ---------- gün ve saat ----------
    private static String skeleton(String tr,String day,String month){return en?monthFirst?month:day:tr;}
    private static String day(LocalDate d,String tr,String dayFirst,String monthFirst){return d.format(DateTimeFormatter.ofPattern(skeleton(tr,dayFirst,monthFirst),en?locale:TR));}
    /** 6 Ocak · 6 January · January 6 */
    static String day(LocalDate d){return day(d,"d MMMM","d MMMM","MMMM d");}
    /** 6 Ocak Çarşamba · Wednesday 6 January · Wednesday, January 6 */
    static String dayName(LocalDate d){return day(d,"d MMMM EEEE","EEEE d MMMM","EEEE, MMMM d");}
    static String monthName(LocalDate d){return d.format(DateTimeFormatter.ofPattern("LLLL",en?locale:TR));}
    /** "19:00" → İngilizcede ve telefon 12 saatlikse "7:00 PM". */
    static String time(String hhmm){
        if(!en||!h12||hhmm==null||!hhmm.matches("\\d\\d:\\d\\d"))return hhmm;
        int h=Integer.parseInt(hhmm.substring(0,2));return (h%12==0?12:h%12)+hhmm.substring(2)+(h<12?" AM":" PM");
    }
    static String time(LocalTime t){return time(String.format(Locale.ROOT,"%02d:%02d",t.getHour(),t.getMinute()));}
    static String time(int h,int m){return time(LocalTime.of(h,m));}
    /** Konuşma tanımaya verilen dil. */
    static String speech(){
        if(!en)return "tr-TR";
        String c=locale.getCountry();return Arrays.asList("US","GB","AU","CA","IN","IE","NZ","ZA","NG","KE","GH","PH","SG","HK","TZ").contains(c)?"en-"+c:"en-US";
    }
}
