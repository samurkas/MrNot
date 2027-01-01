package app.katman.notes;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Modelin bulduğu "haftaya cuma", "akşam 7 buçukta" gibi ifadeleri takvim gününe ve saate çevirir. Emin olamadığında boş döner. */
final class SmartDate {
    /** rest: tarih, saat ve tekrar sözcükleri çıkarılmış görev adı. repeat: Repeat sınıfının anladığı değer ya da boş. */
    static final class When{String day="",time="",rest="",repeat="";}
    private static final String[] MONTHS={"ocak","subat","mart","nisan","mayis","haziran","temmuz","agustos","eylul","ekim","kasim","aralik"},
        DAYS={"pazartesi","sali","carsamba","persembe","cuma","cumartesi","pazar"};
    private static final String[][] SHORT={{"pzt","pts","ptesi","pztesi"},{"sal"},{"crs","car","cars"},{"prs","per","pers"},{"cum"},{"cmt","cts","ctesi"},{"pzr","paz"}};
    private static final String[] UNITS={"bir","iki","uc","dort","bes","alti","yedi","sekiz","dokuz"},TENS={"on","yirmi","otuz","kirk","elli"};
    private static final Pattern TOKEN=Pattern.compile("[a-z]+|\\d+|[:./-]"),
        ENDING=Pattern.compile("(?:n?d[ae]|t[ae]|y?[aeiu]|[dt][ae]n|[dt][ae]ki|s[iu]|n[iu]n|[iu]n)?(?:ki)?"),
        AFTER=Pattern.compile("^\\s*(?:kadar|için|icin)(?=$|[\\s,.;:!?-])",Pattern.CASE_INSENSITIVE);

    private final List<String> t=new ArrayList<>();
    private int end;                                    // number() sonrası konum
    private SmartDate(String text){Matcher m=TOKEN.matcher(fold(text));while(m.find())t.add(m.group());}

    static String fold(String s){
        return SmartTask.lower(s).replace('ç','c').replace('ğ','g').replace('ı','i').replace('ö','o').replace('ş','s').replace('ü','u').replace('â','a').replace('î','i').replace('û','u');
    }

    /** current: düzenleyicide seçili gün. Cümlede yalnızca saat varsa o gün kullanılır. */
    static When of(String text,List<SmartTask.Span> spans,LocalDateTime now,String current){
        When out=new When();LocalDate day=null;LocalTime time=null;List<int[]> used=new ArrayList<>();
        for(SmartTask.Span s:spans)if(s.type.equals("DATE")&&day==null){day=new SmartDate(s.text).day(now.toLocalDate());if(day!=null)used.add(new int[]{s.from,s.to});}
        LocalDate repeat=null;String every="";
        for(SmartTask.Span s:spans)if(s.type.equals("REPEAT")){
            SmartDate p=new SmartDate(s.text);LocalDate first=p.repeat(now.toLocalDate());every=first==null?"":p.every(first);
            if(day==null){if(first==null)return out;repeat=first;}
            else if(every.equals("weekly"))every="";                   // "3 ocakta, her salı": hangisi olduğu belirsiz
            if(!every.isEmpty())used.add(new int[]{s.from,s.to});
            break;}
        for(int i=0;i<spans.size()&&time==null;i++){SmartTask.Span s=spans.get(i);if(!s.type.equals("TIME"))continue;
            int to=s.to;                                // yan yana iki saat parçası ("akşam" + "7'de") birlikte okunur
            if(i+1<spans.size()&&spans.get(i+1).type.equals("TIME")&&text.substring(to,spans.get(i+1).from).trim().isEmpty())to=spans.get(i+1).to;
            SmartDate p=new SmartDate(text.substring(s.from,to));LocalDateTime later=p.relative(now);
            if(later!=null){time=later.toLocalTime();if(day==null)day=later.toLocalDate();}else time=p.time();
            if(time!=null){used.add(new int[]{s.from,to});if(day==null&&repeat!=null){day=repeat;if(day.equals(now.toLocalDate())&&!time.isAfter(now.toLocalTime()))day=Repeat.after(every.isEmpty()?"weekly":every,day);}
            if(day==null&&later==null){
                day=current.isEmpty()?now.toLocalDate():LocalDate.parse(current);
                if(day.equals(now.toLocalDate())&&!time.isAfter(now.toLocalTime()))day=day.plusDays(1);}}
        }
        if(day==null)day=repeat;
        if(day==null||day.isBefore(now.toLocalDate()))return out;
        if(every.startsWith("monthly"))every=Repeat.choose("monthly",day,every,day.toString());
        out.repeat=every;out.day=day.toString();if(time!=null)out.time=String.format(Locale.ROOT,"%02d:%02d",time.getHour(),time.getMinute());
        used.sort((a,b)->b[0]-a[0]);String rest=text;
        for(int[] u:used){String tail=rest.substring(u[1]);Matcher m=AFTER.matcher(tail);if(m.find())tail=tail.substring(m.end());rest=rest.substring(0,u[0])+" "+tail;}
        rest=rest.replaceAll("\\s+"," ").replaceAll(" ([,.;:!?])","$1").replaceAll("^[\\s,.;:-]+|[\\s,;:-]+$","");
        if(!rest.isEmpty()){String first=rest.substring(0,1);out.rest=(first.equals("i")?"İ":first.equals("ı")?"I":first.toUpperCase(Locale.ROOT))+rest.substring(1);}
        return out;
    }

    // ---------- yardımcılar ----------
    private String at(int i){return i>=0&&i<t.size()?t.get(i):"";}
    private boolean has(String... stems){for(String x:t)for(String s:stems)if(x.startsWith(s))return true;return false;}
    private static boolean digits(String s){return !s.isEmpty()&&Character.isDigit(s.charAt(0));}
    private static boolean word(String s,String stem){return s.startsWith(stem)&&ENDING.matcher(s.substring(stem.length())).matches();}
    /** i konumundaki sayıyı okur (15, "on beş", "yedide"); yoksa -1. */
    private int number(int i){
        end=i+1;String s=at(i);
        if(digits(s))return s.length()<5?Integer.parseInt(s):-1;
        if(s.isEmpty())return -1;
        for(int k=0;k<TENS.length;k++){
            if(s.equals(TENS[k])){int u=unit(at(i+1));if(u>0){end=i+2;return (k+1)*10+u;}return (k+1)*10;}
            if(s.startsWith(TENS[k])){int u=unit(s.substring(TENS[k].length()));if(u>0)return (k+1)*10+u;if(word(s,TENS[k]))return (k+1)*10;}
        }
        return unit(s);
    }
    private static int unit(String s){
        if(s.isEmpty())return -1;if(s.startsWith("dord"))return 4;
        for(int k=UNITS.length-1;k>=0;k--)if(word(s,UNITS[k]))return k+1;return -1;
    }
    /** Bir harflik yazım hatasını kabul eder. */
    private static boolean near(String a,String b){
        if(Math.abs(a.length()-b.length())>1||a.length()<4)return false;
        int i=0;while(i<a.length()&&i<b.length()&&a.charAt(i)==b.charAt(i))i++;
        String x=a.substring(i),y=b.substring(i);
        if(x.isEmpty()||y.isEmpty())return true;
        return x.substring(1).equals(y.substring(1))||x.substring(1).equals(y)||x.equals(y.substring(1))
            ||(x.length()>1&&y.length()>1&&x.charAt(0)==y.charAt(1)&&x.charAt(1)==y.charAt(0)&&x.substring(2).equals(y.substring(2)));
    }
    private static int month(String s){
        if(s.startsWith("ocag"))return 1;if(s.startsWith("aralig"))return 12;
        for(int i=0;i<12;i++)if(word(s,MONTHS[i]))return i+1;
        for(int i=0;i<12;i++)if(MONTHS[i].length()>4&&near(s,MONTHS[i]))return i+1;return 0;
    }
    private static int weekday(String s){
        for(int i:new int[]{0,5,1,2,3,4,6})if(s.startsWith(DAYS[i])&&ENDING.matcher(s.substring(DAYS[i].length())).matches())return i+1;
        for(int i=0;i<7;i++)if(Arrays.asList(SHORT[i]).contains(s)||DAYS[i].length()>6&&near(s,DAYS[i]))return i+1;return 0;
    }

    // ---------- tarih ----------
    private int weekdays(){int n=0;for(String s:t)if(weekday(s.replaceAll("l[ae]ri?$",""))>0)n++;return n;}
    private boolean workdays(){for(int i=0;i<t.size();i++)if(at(i).startsWith("haftaic")||at(i).equals("hafta")&&at(i+1).startsWith("ic"))return true;return false;}
    /** "her ayın 15'i", "her ay 1'inde": ayın günü; yalnızca "her ay" ise 0, aylık değilse -1. */
    private int monthDay(){
        if(!t.contains("her"))return -1;
        for(int i=0;i<t.size();i++)if(at(i).equals("ay")||at(i).equals("ayin")){for(int j=i+1;j<t.size();j++){int d=number(j);if(d>0&&d<32)return d;}return 0;}
        return -1;
    }
    /** "her salı", "pazartesileri", "her akşam", "hafta içi her gün", "her ayın 15'i": sıradaki gün. Diğerlerinde (iki haftada bir gibi) öneri yapılmaz. */
    private LocalDate repeat(LocalDate now){
        for(String s:t){int w=weekday(s.replaceAll("l[ae]ri?$",""));if(w>0)return now.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(w)));}
        if(workdays())return Repeat.start("weekdays",now);
        int d=monthDay();
        if(d==0)return now;
        if(d>0){LocalDate x=now.withDayOfMonth(Math.min(d,now.lengthOfMonth()));return x.isBefore(now)?Repeat.after(String.format(Locale.ROOT,"monthly-%02d",d),now):x;}
        return t.size()==2&&at(0).equals("her")&&has("gun","sabah","aksam","gece","hafta")?now:null;
    }
    /** Tekrarın saklanacak değeri. Birden çok gün ("salı ve perşembe") tek göreve sığmaz, o zaman boş. */
    private String every(LocalDate first){
        int days=weekdays();if(days>1)return "";if(days==1)return "weekly";
        if(workdays())return "weekdays";
        int d=monthDay();if(d>=0)return String.format(Locale.ROOT,"monthly-%02d",d==0?first.getDayOfMonth():d);
        return has("hafta")?"weekly":"daily";
    }
    private LocalDate day(LocalDate now){
        if(has("gecen","dun","once","evvel"))return null;
        try{
            for(int i=0;i<t.size();i++){                // 15 ocak [2027], ocağın 15'i
                int m=month(at(i));if(m==0)continue;
                for(int j=Math.max(0,i-2);j<i;j++){int d=number(j);if(d>0&&end==i)return year(now,m,d,at(i+1).equals("a")||at(i+1).equals("e")||at(i+1).equals("ta")||at(i+1).equals("da")?at(i+2):at(i+1));}
                int d=number(i+1);if(d>0&&d<32)return year(now,m,d,"");
                return null;
            }
            for(int i=0;i+2<t.size();i++)               // 15.01[.2027]
                if(digits(at(i))&&"./-".contains(at(i+1))&&digits(at(i+2)))return year(now,Integer.parseInt(at(i+2)),Integer.parseInt(at(i)),i+4<t.size()&&"./-".contains(at(i+3))?at(i+4):"");
            for(int i=0;i<t.size();i++){                // 3 gün sonra, bir hafta sonra, 15 gün içinde
                int n=number(i),e=end;if(n<=0||!has("son","ic"))continue;String u=at(e);
                if(u.startsWith("gun"))return now.plusDays(n);if(u.startsWith("hafta"))return now.plusWeeks(n);if(u.equals("ay")||u.equals("aya"))return now.plusMonths(n);
            }
            int next=has("gelecek","onumuzdeki")?1:0;boolean week=false;
            for(int i=0;i<t.size();i++){String s=at(i);
                if(s.equals("ayin")){int d=number(i+1);if(d>0&&d<32){LocalDate x=now.withDayOfMonth(1);while(d>x.lengthOfMonth()||x.withDayOfMonth(d).isBefore(now))x=x.plusMonths(1);return x.withDayOfMonth(d);}}
                if(s.equals("ay")&&at(i+1).startsWith("son"))return YearMonth.from(now).plusMonths(next).atEndOfMonth();
                if(s.equals("ay")&&at(i+1).startsWith("bas"))return now.withDayOfMonth(1).plusMonths(1);
                if(s.equals("yil")&&at(i+1).startsWith("son"))return now.withMonth(12).withDayOfMonth(31);
                if(s.startsWith("haftason")||s.equals("hafta")&&at(i+1).startsWith("son")){
                    LocalDate sat=now.getDayOfWeek()==DayOfWeek.SUNDAY?now:now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));return next>0?sat.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(5):sat;}
                if(s.equals("hafta")&&at(i+1).startsWith("bas"))return now.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                if(s.equals("hafta")&&at(i+1).startsWith("ic"))return null;
                if(s.startsWith("haftaya")||s.equals("hftya")||next>0&&s.startsWith("hafta"))week=true;
            }
            for(String s:t){int w=weekday(s);if(w==0)continue;DayOfWeek d=DayOfWeek.of(w);
                if(week)return now.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(w-1);
                return has("bu")?now.with(TemporalAdjusters.nextOrSame(d)):now.with(TemporalAdjusters.next(d));}
            if(week)return now.plusWeeks(1);
            if(next>0&&(t.contains("ay")||t.contains("aya")))return now.plusMonths(1);
            if(has("obur")||has("yarindan")&&has("sonra"))return now.plusDays(2);
            for(String s:t){if(s.startsWith("yarin")||s.equals("yrn")||s.equals("yarn")||near(s,"yarin"))return now.plusDays(1);
                if(s.startsWith("bugun")||s.equals("bgn")||s.equals("bugn")||near(s,"bugun"))return now;}
        }catch(java.time.DateTimeException impossible){/* 31 şubat gibi */}
        return null;
    }
    private static LocalDate year(LocalDate now,int month,int day,String y){
        if(digits(y)&&(y.length()==4||y.length()==2)){int n=Integer.parseInt(y);return LocalDate.of(n<100?2000+n:n,month,day);}
        LocalDate d=LocalDate.of(now.getYear(),month,day);return d.isBefore(now)?LocalDate.of(now.getYear()+1,month,day):d;
    }

    // ---------- saat ----------
    /** "2 saat sonra", "yarım saat sonra", "20 dk sonra" */
    private LocalDateTime relative(LocalDateTime now){
        for(int i=0;i<t.size();i++){
            int n=number(i),e=end;boolean half=at(i).startsWith("yarim");
            if(half){n=0;e=i+1;}else if(n<0)continue;
            boolean plus=at(e).startsWith("bucuk");if(plus)e++;String u=at(e),after=at(e+1);
            boolean hour=u.startsWith("saat"),minute=u.equals("dk")||u.startsWith("dak");
            if(!hour&&!minute||!(after.startsWith("son")||after.startsWith("ic")||u.equals("saate")||u.equals("dakikaya")))continue;
            return now.plusMinutes(hour?(half?30:n*60L+(plus?30:0)):n);
        }
        return null;
    }
    private LocalTime time(){
        boolean before=has("ogleden")&&has("once"),afternoon=has("ogleden")&&has("sonra"),morning=has("sabah"),noon=!before&&!afternoon&&has("oglen","ogle"),
            dusk=has("aksamustu","ikindi"),evening=has("aksam","aksm","aks"),night=has("gece");
        int h=-1,m=0;boolean clock=false,zero=false;
        for(int i=0;i<t.size()&&h<0;i++){
            int n=number(i),e=end;if(n<0)continue;if(n>24)return null;
            if(digits(at(i))&&(at(i+1).equals(":")||at(i+1).equals("."))&&at(i+2).length()==2&&digits(at(i+2))){h=n;m=Integer.parseInt(at(i+2));clock=true;zero=at(i).length()==2;break;}
            h=n;while(ENDING.matcher(at(e)).matches()&&!at(e).isEmpty()&&number(e)<0)e++;            // 5 'e
            if(at(e).startsWith("bucu"))m=30;
            else{int q=at(e).startsWith("ceyrek")?15:number(e),k=at(e).startsWith("ceyrek")?e+1:end;String way=at(k);
                if(q>0&&q<60&&(way.startsWith("kala")||way.startsWith("var"))){h=n-1;m=60-q;if(h==0)h=12;}
                else if(q>0&&q<60&&way.startsWith("gec")){m=q;night=false;}}                             // "geçe" sadeleşince "gece" olur
        }
        if(h<0){
            if(before||has("yarisi","arasi"))return null;
            return afternoon?LocalTime.of(15,0):dusk?LocalTime.of(17,0):evening?LocalTime.of(19,0):night?LocalTime.of(22,0):morning?LocalTime.of(9,0):noon?LocalTime.of(12,0):null;
        }
        if(h>23||m>59)return null;
        if(h<13&&!zero){
            if(h==12&&(evening||night||morning))return null;                                      // gece 12: hangi gün olduğu belirsiz
            if(afternoon||dusk||evening||night&&h>5||noon&&h<6)h=h<12?h+12:h;
            else if(!morning&&!before&&!night&&!noon&&h<(clock?6:7))h+=12;                            // "3'te" denince öğleden sonra anlaşılır
        }else if(zero&&h<12&&(evening||afternoon||dusk))h+=12;
        return h>23?null:LocalTime.of(h,m);
    }
}
