package app.katman.notes;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;

/**
 * İngilizce gün, saat ve tekrar sözleri: "tomorrow at 7 pm", "next Friday", "by the 23rd", "every Tuesday evening".
 * Türkçedeki SmartDate'in karşılığıdır ama model kullanmaz; yalnızca kesin kalıplar tanınır, emin olunmayan söz olduğu gibi bırakılır.
 * Android'e bağlı değildir.
 */
final class DateEn {
    /** gap: sözcükten önceki işaret; '.' cümle sonu, ',' virgül, ' ' yok. */
    static final class Word{final String raw,f;final int from,to;final char gap;Word(String r,int a,int b,char g){raw=r;from=a;to=b;gap=g;f=norm(r);}}
    /** kind: DATE, TIME ya da REPEAT; to dışarıda. part: 1 sabah, 2 öğleden sonra, 3 akşam, 4 gece. hour: "at 7" gibi, öğleden önce mi sonra mı söylenmemiş saat. */
    static final class Mark{String kind;int from,to;LocalDate day;LocalTime time;LocalDateTime later;String repeat="";int part,hour=-1,minute;boolean month,loose;List<DayOfWeek> days=new ArrayList<>();
        Mark(String k,int a,int b){kind=k;from=a;to=b;}}
    private DateEn(){}

    private static final Pattern TOKEN=Pattern.compile("(?iu)\\b[ap]\\.\\s?m\\b\\.?|[\\p{L}\\p{N}][\\p{L}\\p{N}'’:./\\-]*");
    private static final List<String> MONTHS=Arrays.asList("january","february","march","april","may","june","july","august","september","october","november","december"),
        SHORT=Arrays.asList("jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"),
        DAYS=Arrays.asList("monday","tuesday","wednesday","thursday","friday","saturday","sunday"),
        ONES=Arrays.asList("zero","one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve","thirteen","fourteen","fifteen","sixteen","seventeen","eighteen","nineteen"),
        TENS=Arrays.asList("twenty","thirty","forty","fifty"),
        NTH=Arrays.asList("zeroth","first","second","third","fourth","fifth","sixth","seventh","eighth","ninth","tenth","eleventh","twelfth","thirteenth","fourteenth","fifteenth","sixteenth","seventeenth","eighteenth","nineteenth","twentieth");
    private static final Pattern CLOCK=Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?(am|pm|a|p)?"),ORDINAL=Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)"),NUMERIC=Pattern.compile("(\\d{1,2})[/.](\\d{1,2})(?:[/.](\\d{2}|\\d{4}))?"),ISO=Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");

    private static String norm(String s){
        String x=s.toLowerCase(Locale.ROOT).replace('’','\'');if(x.matches("(?:\\d{1,2}(?:[:.]\\d{2})?)?[ap]\\.\\s?m\\.?"))x=x.replaceAll("\\.\\s?m\\.?$","m");
        return x.equals("o'clock")||x.equals("oclock")?"o'clock":x;
    }
    static List<Word> words(String s){
        List<Word> out=new ArrayList<>();Matcher m=TOKEN.matcher(s);int last=0;
        while(m.find()){
            int a=m.start(),b=m.end();if(!m.group().matches("(?iu)(?:.*\\d)?[ap]\\.\\s?m\\.?"))while(b>a+1&&"'’:./-".indexOf(s.charAt(b-1))>=0)b--;
            String gap=s.substring(last,a);if(gap.startsWith(".")&&!out.isEmpty()&&out.get(out.size()-1).f.matches("dr|mr|mrs|ms|prof|st|no|apt|approx|vs"))gap=" ";char g=gap.matches("(?s).*[.;!?\\n•].*")?'.':gap.matches("(?s).*[,:–—-].*")?',':' ';
            out.add(new Word(s.substring(a,b),a,b,g));last=b;
        }
        return out;
    }
    static String f(List<Word> w,int i){return i>=0&&i<w.size()?w.get(i).f:"";}
    /** Sözcük önceki cümleden bir işaretle ayrılmış mı? */
    private static boolean joined(List<Word> w,int i){return i<w.size()&&w.get(i).gap!='.';}

    // ---------- sayılar ----------
    /** i'deki sayı; kaç sözcük sürdüğü n[0]'a yazılır. Yoksa -1. */
    private static int number(List<Word> w,int i,int[] n){
        String s=f(w,i);n[0]=1;if(s.matches("\\d{1,3}"))return Integer.parseInt(s);
        int k=ONES.indexOf(s);if(k>=0)return k;
        String[] two=s.split("-");k=TENS.indexOf(two[0]);if(k<0)return -1;int t=20+10*k;
        if(two.length==2){int u=ONES.indexOf(two[1]);return u>0&&u<10?t+u:-1;}
        int u=ONES.indexOf(f(w,i+1));if(u>0&&u<10){n[0]=2;return t+u;}return t;
    }
    /** "23rd", "twenty third", "fifth": ayın günü, yoksa -1. */
    private static int ordinal(List<Word> w,int i,int[] n){
        String s=f(w,i);n[0]=1;Matcher m=ORDINAL.matcher(s);if(m.matches()){int d=Integer.parseInt(m.group(1));return d>0&&d<32?d:-1;}
        int k=NTH.indexOf(s);if(k>0)return k;if(s.equals("thirtieth"))return 30;
        String[] two=s.split("-");String tail=two.length==2?two[1]:f(w,i+1);int u=NTH.indexOf(tail);
        if((two[0].equals("twenty")||two[0].equals("thirty"))&&u>0&&u<10){n[0]=two.length==2?1:2;int d=(two[0].equals("twenty")?20:30)+u;return d<32?d:-1;}
        return -1;
    }
    private static int month(String s){int k=MONTHS.indexOf(s);if(k<0)k=s.equals("sept")?8:SHORT.indexOf(s);return k+1;}
    static int weekday(String s){
        if(s.endsWith("'s"))s=s.substring(0,s.length()-2);int k=DAYS.indexOf(s);if(k>=0)return k+1;
        switch(s){case "mon":return 1;case "tue":case "tues":return 2;case "wed":return 3;case "thu":case "thur":case "thurs":return 4;case "fri":return 5;default:return 0;}   // "sat" ve "sun" sözcüktür, sayılmaz
    }
    private static LocalDate year(LocalDate now,int month,int day,String y){
        try{
            if(y.matches("20\\d\\d"))return LocalDate.of(Integer.parseInt(y),month,day);if(y.matches("\\d\\d"))return LocalDate.of(2000+Integer.parseInt(y),month,day);
            LocalDate d=LocalDate.of(now.getYear(),month,day);return d.isBefore(now)?LocalDate.of(now.getYear()+1,month,day):d;
        }catch(DateTimeException impossible){return null;}
    }
    private static LocalDate monthDay(LocalDate now,int d){LocalDate x=now.withDayOfMonth(1);while(d>x.lengthOfMonth()||x.withDayOfMonth(d).isBefore(now))x=x.plusMonths(1);return x.withDayOfMonth(d);}
    private static int part(String s){
        switch(s){case "morning":case "mornings":return 1;case "afternoon":case "afternoons":return 2;case "evening":case "evenings":return 3;case "night":case "nights":return 4;default:return 0;}
    }

    // ---------- sözler ----------
    /** i'den başlayan söz; önündeki "on", "by", "at" gibi edatlar da içindedir. Yoksa null. */
    static Mark mark(List<Word> w,int i,LocalDateTime now){
        String s=f(w,i);if(s.isEmpty())return null;
        Mark m=core(w,i,now);if(m!=null)return m;
        if(!s.matches("on|by|at|for|before|until|till|from|around|about|this|in|starting|since|due|the|between|approximately|like|over")||!joined(w,i+1))return null;
        String n=f(w,i+1);
        if(s.matches("until|till|since"))return null;                                          // "until 5": başlangıç değildir
        if(s.matches("for|like|over|this|about"))if(!s.equals("about")&&bare(w,i+1))return null;
        boolean at=s.matches("at|by|before|around|about|from|between|approximately")||s.equals("for")&&false;
        if(at){boolean span=s.matches("from|between");m=clock(w,i+1,true,!span);if(m!=null){m.from=i;if(span)m.to=range(w,m);return m;}}
        // "by the", "on the", "before the", "at about", "by around"
        if(n.matches("the|around|about|approximately|exactly|next|this|like")||s.matches("on|by|before|starting|from|for|due|over|in|this|the|around|about")){
            m=core(w,i+1,now);if(m==null&&n.matches("the|around|about|approximately|exactly")&&joined(w,i+2)){m=n.equals("the")?core(w,i+2,now):clock(w,i+2,true);}
            if(m!=null&&s.equals("in")&&m.kind.equals("DATE")&&!m.month&&m.part==0)return null;
            if(m!=null&&s.equals("the")&&!m.kind.equals("DATE"))return null;
            if(m!=null)m.from=i;return m;}
        return null;
    }
    private static boolean bare(List<Word> w,int i){return f(w,i).matches("\\d.*")&&!f(w,i).matches("\\d+(?:am|pm)|\\d+:\\d\\d.*");}
    /** "from 3 to 5 pm", "between 9 and 10": bitiş saati de söze dahildir; "pm" ikisi için geçerlidir. */
    private static int range(List<Word> w,Mark m){
        if(!f(w,m.to).matches("to|and|until|till"))return m.to;Mark e=clock(w,m.to+1,true);if(e==null)return m.to;
        if(m.hour>=0&&e.time!=null){LocalTime a=LocalTime.of(m.hour%12,m.minute);if(e.time.getHour()>=12&&a.plusHours(12).isBefore(e.time))a=a.plusHours(12);m.time=a;m.hour=-1;}
        return e.to;
    }
    private static Mark date(int a,int b,LocalDate d){if(d==null)return null;Mark m=new Mark("DATE",a,b);m.day=d;return m;}
    private static Mark core(List<Word> w,int i,LocalDateTime at){
        LocalDate now=at.toLocalDate();String s=f(w,i),n=joined(w,i+1)?f(w,i+1):"",o=joined(w,i+1)&&joined(w,i+2)?f(w,i+2):"",p=joined(w,i+3)?f(w,i+3):"";int[] c={1};
        // ---- tekrar
        if(s.matches("every|each")){
            if(n.matches("other|second|two|three|few|\\d+"))return null;                     // iki haftada bir: desteklenmeyen tekrar
            if(n.equals("single")){Mark m=core(shift(w,i+1,s),i+1,at);if(m!=null)m.from=i;return m;}
            Mark m=new Mark("REPEAT",i,i+2);
            if(n.equals("day")){m.repeat="daily";m.day=now;return m;}
            if(n.equals("weekday")||n.equals("workday")||n.equals("business")&&o.equals("day")){m.repeat="weekdays";m.day=Repeat.start("weekdays",now);if(n.equals("business"))m.to++;return m;}
            if(part(n)>0){m.repeat="daily";m.day=now;m.part=part(n);return m;}
            if(n.equals("week")){m.repeat="weekly";m.day=now;if(o.equals("on")&&weekday(p)>0){m.day=now.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(weekday(p))));m.to=i+4;}return m;}
            if(n.equals("month")){m.repeat="monthly";m.day=now;int k=o.equals("on")&&p.equals("the")?i+4:o.equals("on")?i+3:-1,d=k<0?-1:ordinal(w,k,c);if(d>0){monthly(m,now,d);m.to=k+c[0];}return m;}
            if(weekday(n)>0){m.repeat="weekly";days(w,i+1,m,now);return m;}
            return null;
        }
        if(s.matches("daily|weekly|monthly")&&(n.isEmpty()||n.matches("at|on|and|in"))){Mark m=new Mark("REPEAT",i,i+1);m.repeat=s;m.day=now;return m;}
        if(s.equals("on")&&n.equals("weekdays")||s.equals("weekdays")){Mark m=new Mark("REPEAT",i,s.equals("on")?i+2:i+1);m.repeat="weekdays";m.day=Repeat.start("weekdays",now);return m;}
        if(s.length()>4&&s.endsWith("days")&&weekday(s.substring(0,s.length()-1))>0){Mark m=new Mark("REPEAT",i,i+1);m.repeat="weekly";days(w,i,m,now);return m;}
        // ---- gün
        if(s.equals("today"))return date(i,i+1,now);
        if(s.equals("tonight")){Mark m=date(i,i+1,now);m.part=3;return m;}
        if(s.equals("later")&&n.equals("today"))return date(i,i+2,now);
        if(s.equals("tomorrow")||s.equals("tmrw")||s.equals("tomorow")||s.equals("tommorow")||s.equals("tommorrow")||s.equals("tomorrow's"))return tail(w,date(i,i+1,now.plusDays(1)));
        if(s.equals("day")&&n.equals("after")&&o.equals("tomorrow"))return tail(w,date(i,i+3,now.plusDays(2)));
        if(s.equals("this")&&part(n)>0){Mark m=date(i,i+2,now);m.part=part(n);return m;}
        if(s.equals("the")&&n.equals("day")&&o.equals("after")&&p.equals("tomorrow"))return tail(w,date(i,i+4,now.plusDays(2)));
        int wd=weekday(s.equals("this")||s.equals("next")||s.equals("coming")?n:s);
        // "the first Monday of the month", "last Thursday of every month"
        int g=s.equals("the")?i+1:i,nth0=f(w,g).equals("last")?5:NTH.indexOf(f(w,g)),gd=weekday(f(w,g+1));
        if(nth0>0&&nth0<6&&gd>0&&f(w,g+2).equals("of")){int k=g+3;String q=f(w,k);if(q.matches("the|this|next|every|each"))k++;YearMonth ym=YearMonth.from(now);int mon=month(f(w,k));
            if(f(w,k).equals("month")||mon>0){if(q.equals("next"))ym=ym.plusMonths(1);if(mon>0){ym=YearMonth.of(now.getYear(),mon);if(ym.atEndOfMonth().isBefore(now))ym=ym.plusYears(1);}
                LocalDate y=null;for(int t=0;t<3;t++){y=nth0==5?ym.atEndOfMonth().with(TemporalAdjusters.lastInMonth(DayOfWeek.of(gd))):ym.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(nth0,DayOfWeek.of(gd)));if(!y.isBefore(now))break;ym=ym.plusMonths(1);}
                return tail(w,date(i,k+1,y));}}
        if(s.equals("last")||s.equals("yesterday"))return null;
        if(wd>0&&!f(w,i-1).equals("last")){
            boolean two=s.equals("this")||s.equals("next")||s.equals("coming");int e=i+(two?2:1);String a=f(w,e),b=f(w,e+1);
            LocalDate next=now.with(TemporalAdjusters.next(DayOfWeek.of(wd))),far=now.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(wd-1);
            if(a.equals("next")&&b.equals("week"))return tail(w,date(i,e+2,far));if(a.equals("this")&&b.equals("week"))return tail(w,date(i,e+2,now.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(wd)))));
            int k=a.equals("the")?e+1:e,d=ordinal(w,k,c);if(d>0){LocalDate x=monthDay(now,d);if(x.getDayOfWeek().getValue()==wd){int z=k+c[0];if(f(w,z).equals("of")&&month(f(w,z+1))>0)z+=2;return tail(w,date(i,z,x));}}   // "Friday the 15th"
            int mo=month(a);if(mo>0){Mark m=core(w,e,at);if(m!=null&&m.kind.equals("DATE")){m.from=i;return m;}}                                             // "Friday, January 15"
            return tail(w,date(i,e,s.equals("next")?far:s.equals("this")?now.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(wd))):next));
        }
        if(s.equals("next")||s.equals("following")){if(n.equals("week"))return weekOf(w,i,i+2,now);if(n.equals("month"))return vague(date(i,i+2,now.plusMonths(1)));if(n.equals("weekend"))return date(i,i+2,now.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(5));if(n.equals("year"))return null;}
        if((s.equals("this")||s.equals("the"))&&n.equals("weekend")||s.equals("weekend"))return date(i,s.equals("weekend")?i+1:i+2,now.getDayOfWeek()==DayOfWeek.SUNDAY?now:now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)));
        int z=s.equals("the")?i+1:i;
        if(f(w,z).equals("end")&&f(w,z+1).equals("of")){int k=f(w,z+2).matches("the|this|next")?z+3:z+2;boolean later=f(w,z+2).equals("next");
            if(month(f(w,z+2))>0){YearMonth ym=YearMonth.of(now.getYear(),month(f(w,z+2)));if(ym.atEndOfMonth().isBefore(now))ym=ym.plusYears(1);return date(i,z+3,ym.atEndOfMonth());}
            if(f(w,k).equals("month"))return date(i,k+1,YearMonth.from(now).plusMonths(later?1:0).atEndOfMonth());if(f(w,k).equals("year"))return later?null:date(i,k+1,now.withMonth(12).withDayOfMonth(31));
            if(f(w,k).equals("week")){LocalDate fri=now.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));return date(i,k+1,later?now.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(4):fri);}
            if(f(w,k).equals("day")){Mark m=date(i,k+1,now);m.part=3;return m;}}
        int mo=month(s);
        if(mo>0&&!(s.equals("may")||s.equals("march")||s.equals("mar"))||mo>0&&Character.isUpperCase(w.get(i).raw.charAt(0))||mo>0&&(ordinal(w,i+1,c)>0||f(w,i+1).equals("the"))){
            int k=n.equals("the")?i+2:i+1,d=ordinal(w,k,c);if(d<0){d=number(w,k,c);if(d>31||f(w,k).matches("\\d+")&&f(w,k+c[0]).matches("am|pm|o'clock"))d=-1;}
            if(d>0&&joined(w,i+1)){int e=k+c[0];String y=f(w,e).matches("20\\d\\d")?f(w,e):"";return tail(w,date(i,e+(y.isEmpty()?0:1),year(now,mo,d,y)));}
            return null;}
        int d=ordinal(w,i,c),e=i+c[0];boolean nth=d>0;if(!nth&&s.matches("\\d{1,2}")){d=Integer.parseInt(s);e=i+1;}
        if(d>0&&d<32){int k=f(w,e).equals("of")?e+1:e;mo=month(f(w,k));
            if(mo>0&&joined(w,e)){String y=f(w,k+1).matches("20\\d\\d")?f(w,k+1):"";return tail(w,date(i,k+1+(y.isEmpty()?0:1),year(now,mo,d,y)));}
            if(nth&&f(w,e).equals("of")&&f(w,e+1).matches("every|each")&&f(w,e+2).equals("month")){Mark m=new Mark("REPEAT",i,e+3);m.repeat="monthly";monthly(m,now,d);return m;}
            if(nth&&f(w,e).equals("of")&&f(w,e+1).matches("the|this|next")&&f(w,e+2).equals("month")){LocalDate x=monthDay(f(w,e+1).equals("next")?now.withDayOfMonth(1).plusMonths(1):now,d);return date(i,e+3,x);}
            // "the 23rd": önünde "the", "on", "by" gibi bir söz ister; "first", "second" sıra sözüdür.
            if(nth&&f(w,i-1).matches("the|on|by|before|until|from")&&(s.matches("\\d.*")||c[0]==2||d>3&&s.length()>4)&&!f(w,e).matches("of|floor|grade|time|street|avenue|ave|st|place|edition|birthday|anniversary|one|century|century's|step|item|chapter|round|week|year|person|draft|version|quarter|semester|lesson|class"))return tail(w,date(i,e,monthDay(now,d)));}
        Matcher x=ISO.matcher(s);if(x.matches())try{return date(i,i+1,LocalDate.of(Integer.parseInt(x.group(1)),Integer.parseInt(x.group(2)),Integer.parseInt(x.group(3))));}catch(DateTimeException bad){return null;}
        x=NUMERIC.matcher(s);if(x.matches()&&(s.contains("/")||x.group(3)!=null)){int a=Integer.parseInt(x.group(1)),b=Integer.parseInt(x.group(2));boolean first=Dil.monthFirst;if(a>12)first=false;else if(b>12)first=true;
            if(s.matches("1/2|1/3|2/3|1/4|3/4|24/7|50/50|9/11")&&x.group(3)==null&&!f(w,i-1).matches("on|by|before|due|until"))return null;return tail(w,date(i,i+1,year(now,first?a:b,first?b:a,x.group(3)==null?"":x.group(3))));}
        // ---- süre
        if(s.equals("in")&&n.equals("the")&&part(o)>0){Mark m=new Mark("TIME",i,i+3);m.part=part(o);return m;}
        // "in February": ayın ilk günü; PlanEn bunu yalnızca iş anlatan cümlede kullanır.
        if(s.equals("in")&&month(n)>0&&(n.length()>3||Character.isUpperCase(w.get(i+1).raw.charAt(0)))&&!o.matches("20\\d\\d|the|\\d+.*")){LocalDate v=LocalDate.of(now.getYear(),month(n),1);if(!v.isAfter(now))v=v.plusYears(1);if(month(n)!=now.getMonthValue()){Mark m=date(i,i+2,v);m.month=m.loose=true;return m;}}
        if(s.equals("in")||s.equals("within")){
            int k=i+1;if(n.equals("about")||n.equals("the")&&o.equals("next"))k+=n.equals("the")?2:1;
            int q=f(w,k).matches("a|an")?1:f(w,k).equals("half")?0:f(w,k).equals("couple")?2:number(w,k,c);if(!f(w,k).matches("a|an|half|couple"))k+=c[0];else k++;
            if(f(w,k-1).matches("a")&&f(w,k).equals("couple")){q=2;k++;}if(f(w,k).equals("of"))k++;
            if(f(w,k-1).equals("half")&&f(w,k).matches("an|a")&&f(w,k+1).equals("hour"))return later(i,k+2,at.plusMinutes(30));
            if(q<=0)return null;String u=f(w,k).replaceAll("s$","");boolean half=f(w,k+1).equals("and")&&f(w,k+2).equals("a")&&f(w,k+3).equals("half");
            switch(u){case "minute":case "min":return later(i,k+1,at.plusMinutes(q));case "hour":case "hr":return later(i,half?k+4:k+1,at.plusMinutes(q*60L+(half?30:0)));
                case "day":return tail(w,date(i,k+1,now.plusDays(q)));case "week":return tail(w,date(i,k+1,now.plusWeeks(q)));case "month":return date(i,k+1,now.plusMonths(q));}
            return null;}
        int q=s.matches("a|an")?1:number(w,i,c);if(q>0){int k=i+(s.matches("a|an")?1:c[0]);String u=f(w,k).replaceAll("s$","");if(u.matches("day|week|month|hour|minute")&&f(w,k+1).equals("from")&&f(w,k+2).matches("now|today|tomorrow")){LocalDate b=f(w,k+2).equals("tomorrow")?now.plusDays(1):now;
            return u.equals("hour")?later(i,k+3,at.plusHours(q)):u.equals("minute")?later(i,k+3,at.plusMinutes(q)):date(i,k+3,u.equals("day")?b.plusDays(q):u.equals("week")?b.plusWeeks(q):b.plusMonths(q));}}
        // ---- saat
        if(s.equals("at")&&n.equals("night")){Mark m=new Mark("TIME",i,i+2);m.part=4;return m;}
        if(s.matches("first|early")&&(n.equals("thing")||n.equals("in"))&&o.matches("in|the")){int k=i+2;while(f(w,k).matches("in|the"))k++;if(f(w,k).equals("morning")){Mark m=new Mark("TIME",i,k+1);m.part=1;return m;}}
        if(s.equals("at")&&n.matches("lunchtime|lunch"))return time(i,i+2,12,0);
        if(s.equals("lunchtime"))return time(i,i+1,12,0);
        return clock(w,i,false);
    }
    private static List<Word> shift(List<Word> w,int i,String s){List<Word> x=new ArrayList<>(w);Word k=w.get(i);x.set(i,new Word(s,k.from,k.to,' '));return x;}   // "every single day"
    private static Mark vague(Mark m){if(m!=null)m.month=true;return m;}
    private static Mark later(int a,int b,LocalDateTime t){Mark m=new Mark("TIME",a,b);m.later=t;return m;}
    private static Mark time(int a,int b,int h,int min){Mark m=new Mark("TIME",a,b);m.time=LocalTime.of(h,min);return m;}
    private static void monthly(Mark m,LocalDate now,int d){m.repeat=String.format(Locale.ROOT,"monthly-%02d",d);LocalDate x=now.withDayOfMonth(Math.min(d,now.lengthOfMonth()));m.day=x.isBefore(now)?Repeat.after(m.repeat,now):x;}
    /** "Monday and Wednesday", "Tuesdays, Thursdays": hepsi tek söz sayılır. */
    private static void days(List<Word> w,int i,Mark m,LocalDate now){
        int k=i;while(true){int d=weekday(f(w,k).replaceAll("days$","day"));if(d==0)break;m.days.add(DayOfWeek.of(d));k++;int j=f(w,k).equals("and")?k+1:k;if(f(w,j).equals("every"))j++;if((j>k||w.size()>k&&w.get(k).gap==',')&&weekday(f(w,j).replaceAll("days$","day"))>0)k=j;else break;}
        m.to=k;m.day=now.with(TemporalAdjusters.nextOrSame(m.days.get(0)));if(part(f(w,k))>0){m.part=part(f(w,k));m.to++;}
    }
    /** "next week", ardından "on Friday" gelebilir. */
    private static Mark weekOf(List<Word> w,int a,int b,LocalDate now){
        int k=f(w,b).equals("on")?b+1:b,d=weekday(f(w,k));if(d>0)return tail(w,date(a,k+1,now.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(d-1)));return date(a,b,now.plusWeeks(1));
    }
    /** "tomorrow morning", "Friday night": günün bölümü güne eklenir. */
    private static Mark tail(List<Word> w,Mark m){if(m!=null&&joined(w,m.to)&&part(f(w,m.to))>0&&!f(w,m.to+1).matches("shift|class|show|news|run|routine|market")){m.part=part(f(w,m.to));m.to++;}return m;}

    /** Saat: sure ise önünde "at" gibi bir söz var, yalın sayı yeter. */
    private static Mark clock(List<Word> w,int i,boolean sure){return clock(w,i,sure,true);}
    private static Mark clock(List<Word> w,int i,boolean sure,boolean past){
        String s=f(w,i),n=joined(w,i+1)?f(w,i+1):"";int[] c={1};
        if(s.matches("noon|midday|midnight")&&f(w,i-1).matches("after|until|till|since"))return null;if(s.matches("noon|midday"))return time(i,i+1,12,0);if(s.equals("midnight")){Mark m=time(i,i+1,23,59);return m;}
        // half past seven, quarter to five, ten past six
        int k=s.equals("a")?i+1:i,q=f(w,k).equals("half")?30:f(w,k).equals("quarter")?15:number(w,k,c);int e=k+(f(w,k).matches("half|quarter")?1:c[0]);if(f(w,e).equals("minutes"))e++;
        if(past&&q>0&&q<60&&(q%5==0||f(w,e-1).equals("minutes"))&&f(w,e).matches("past|to|till|after|before")&&(f(w,k).matches("half|quarter")||sure)&&!(f(w,k).equals("half")&&!f(w,e).equals("past"))){
            int[] h={1};int hour=number(w,e+1,h);if(hour>0&&hour<13){boolean to=f(w,e).matches("to|till|before");Mark m=new Mark("TIME",i,e+1+h[0]);m.hour=to?(hour==1?12:hour-1):hour;m.minute=to?60-q:q;return half(w,m);}}
        Matcher m=CLOCK.matcher(s);
        if(m.matches()){
            int h=Integer.parseInt(m.group(1)),min=m.group(2)==null?0:Integer.parseInt(m.group(2));String x=m.group(3)==null?"":m.group(3);if(min>59||h>24)return null;
            if(s.contains(".")&&!sure&&x.isEmpty()&&!n.matches("am|pm"))return null;                // "1.50" para olabilir
            if(x.length()==1)return null;Mark r=new Mark("TIME",i,i+1);
            if(x.isEmpty()&&n.matches("am|pm")){x=n;r.to++;}
            if(!x.isEmpty()){if(h<1||h>12)return null;r.time=LocalTime.of(h%12+(x.equals("pm")?12:0),min);if(f(w,r.to).equals("sharp"))r.to++;return r;}
            if(n.equals("o'clock")){r.to++;sure=true;}
            if(m.group(2)==null&&!sure)return null;
            if(m.group(2)==null&&unit(f(w,r.to)))return null;
            if(h>12||h==0||m.group(1).length()==2&&m.group(1).startsWith("0")){if(h==24)return null;r.time=LocalTime.of(h,min);return r;}
            r.hour=h;r.minute=min;return half(w,r);
        }
        int h=number(w,i,c);if(h<1||h>12||c[0]>1||s.matches("\\d+"))return null;
        int a=i+1;int[] d={1};int min=number(w,a,d);String after=f(w,a);
        if(after.equals("o'clock")){Mark r=new Mark("TIME",i,a+1);r.hour=h;return half(w,r);}
        if(after.matches("am|pm")){return time(i,a+1,h%12+(after.equals("pm")?12:0),0);}
        boolean minutes=min>=10&&min<60&&after.matches("ten|fifteen|twenty|thirty|forty|fifty|forty-five")&&!unit(f(w,a+d[0]));
        if(minutes){int z=a+d[0];if(f(w,z).matches("am|pm"))return time(i,z+1,h%12+(f(w,z).equals("pm")?12:0),min);if(sure){Mark r=new Mark("TIME",i,z);r.hour=h;r.minute=min;return half(w,r);}}
        if(!sure||unit(after))return null;Mark r=new Mark("TIME",i,a);r.hour=h;return half(w,r);
    }
    private static boolean unit(String s){return s.matches("(?:hour|minute|min|day|week|month|year|dollar|euro|pound|buck|people|person|kilo|kg|km|mile|percent|%|cent|time|o|th|main|point|item|thing|star|degree)s?|\\$.*|st|street|ave|avenue|road|rd");}
    /** Ardından gelen "in the evening", "tonight" saatin öğleden sonra olduğunu söyler. */
    private static Mark half(List<Word> w,Mark m){
        if(f(w,m.to).equals("o'clock"))m.to++;if(f(w,m.to).equals("sharp"))m.to++;
        if(f(w,m.to).equals("in")&&f(w,m.to+1).equals("the")&&part(f(w,m.to+2))>0&&joined(w,m.to)){m.part=part(f(w,m.to+2));m.to+=3;}
        else if(f(w,m.to).equals("at")&&f(w,m.to+1).equals("night")){m.part=4;m.to+=2;}
        return m;
    }

    // ---------- gün ve saatin birleşmesi ----------
    private static final Pattern EVENING=Pattern.compile("(?i)\\b(dinner|supper|movie|cinema|film|party|drinks?|concert|theat(?:er|re)|bar|pub|date night|bedtime|sunset|game night|match|nightclub|club|rehearsal|choir|recital)\\b"),
        MORNING=Pattern.compile("(?i)\\b(breakfast|wake|get up|sunrise|alarm|jog|morning)\\b");
    /** Aynı kayda ait sözlerin günü, saati ve tekrarı. text: kaydın geri kalanı; "dinner at 8" akşamdır. current: gün söylenmediyse kullanılacak gün. */
    static SmartDate.When of(List<Mark> marks,String text,LocalDateTime now,String current){
        SmartDate.When out=new SmartDate.When();LocalDate day=null;LocalTime time=null;String every="";int part=0,hour=-1,minute=0;boolean told=false;
        for(Mark m:marks){
            if(m.kind.equals("DATE")&&day==null){day=m.day;told=true;}
            if(m.kind.equals("REPEAT")&&every.isEmpty()){every=m.repeat;if(day==null)day=m.day;}
            if(m.later!=null&&time==null){time=m.later.toLocalTime().withSecond(0).withNano(0);if(day==null){day=m.later.toLocalDate();told=true;}}
            if(m.time!=null&&time==null)time=m.time;if(m.hour>=0&&hour<0){hour=m.hour;minute=m.minute;}if(part==0)part=m.part;
        }
        if(time==null&&hour>=0){
            int h=hour;
            if(part==2||part==3||part==4&&h>=5)h=h<12?h+12:h;else if(part==4||part==1)h=h==12?0:h;
            else if(h<12&&(h<7&&!(MORNING.matcher(text).find()&&h>=5)||EVENING.matcher(text).find()))h+=12;
            else if(h<12&&told&&now.toLocalDate().equals(day)&&!LocalTime.of(h,minute).isAfter(now.toLocalTime())&&LocalTime.of(h+12,minute).isAfter(now.toLocalTime()))h+=12;   // bugün sabah 9 geçtiyse akşam 9
            time=LocalTime.of(h,minute);
        }else if(time==null&&part>0){time=LocalTime.of(part==1?9:part==2?15:part==3?19:22,0);if(told&&now.toLocalDate().equals(day)&&!time.isAfter(now.toLocalTime()))time=null;}   // akşam 9'da söylenen "tonight": saati belli değil
        LocalDate today=now.toLocalDate();
        if(!every.isEmpty()&&!told&&time!=null&&day.equals(today)&&!time.isAfter(now.toLocalTime()))day=Repeat.after(every.equals("monthly")?String.format(Locale.ROOT,"monthly-%02d",day.getDayOfMonth()):every,day);
        if(day==null&&time!=null){day=current.isEmpty()?today:LocalDate.parse(current);if(day.equals(today)&&!time.isAfter(now.toLocalTime()))day=day.plusDays(1);}
        if(day==null||day.isBefore(today))return out;
        if(every.startsWith("monthly"))every=Repeat.choose("monthly",day,every,day.toString());
        out.day=day.toString();out.repeat=every;if(time!=null)out.time=String.format(Locale.ROOT,"%02d:%02d",time.getHour(),time.getMinute());
        return out;
    }
    /** Metindeki bütün sözler, sırayla. */
    static List<Mark> all(List<Word> w,LocalDateTime now){List<Mark> out=new ArrayList<>();for(int i=0;i<w.size();){Mark m=mark(w,i,now);if(m!=null&&m.to>i){out.add(m);i=m.to;}else i++;}return out;}
    /** Düzenleyicideki tek görev: bulunan gün ve saat, sözler çıkarılınca kalan ad. */
    static SmartDate.When read(String text,LocalDateTime now,String current){
        List<Word> w=words(text);List<Mark> marks=all(w,now);if(marks.isEmpty())return new SmartDate.When();
        // Aynı türden ikinci söz başka bir şeyi anlatıyor olabilir; yalnızca ilki kullanılır.
        List<Mark> used=new ArrayList<>();boolean d=false,t=false;for(Mark m:marks){boolean day=!m.kind.equals("TIME");if(day?d:t)continue;if(day)d=true;if(!day||m.part>0&&false)t=true;used.add(m);}
        String rest=without(text,w,used);SmartDate.When out=of(used,rest,now,current);if(out.day.isEmpty())return out;
        out.rest=up(rest.replaceAll("(?i)^(?:and|then|also|to)\\s+","").trim());return out;
    }
    static String without(String text,List<Word> w,List<Mark> marks){
        StringBuilder b=new StringBuilder();int last=0;for(Mark m:marks){b.append(text,last,w.get(m.from).from).append(' ');last=w.get(m.to-1).to;}b.append(text.substring(last));
        return b.toString().replaceAll("\\s+"," ").replaceAll(" ([,.;:!?])","$1").replaceAll("([,;:])(?:\\s*[,;:])+","$1").replaceAll("^[\\s,.;:!?-]+|[\\s,;:.-]+$","");
    }
    static String up(String s){return s.isEmpty()?s:s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);}
}
