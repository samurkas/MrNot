package app.katman.notes;

import org.json.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/**
 * Serbest konuşmayı ("yarın 19'da toplantım var, ayın 23'üne raporu bitirmem lazım") görevlere ve notlara ayırır.
 * Konuşma tanıma noktalama koymaz; cümle sonları yüklemlerden, gün ve saat sözlerinden bulunur. Gün ve saat hesabı SmartDate'tedir.
 * Kurallarla çalışır: indirme istemez, her telefonda anında sonuç verir, konuşmada geçmeyen bir şey eklemez. Android'e bağlı değildir.
 */
final class PlanTalk {
    static final int MAX=30;
    private PlanTalk(){}
    private static final class Word{String raw,f;Word(String s){raw=s;f=SmartDate.fold(s).replace('’','\'').replaceAll("^[^a-z0-9]+|[^a-z0-9]+$","");}}
    /** kind: DATE, TIME ya da REPEAT; to dışarıda. */
    private static final class Mark{String kind;int from,to;Mark(String k,int a,int b){kind=k;from=a;to=b;}}
    private static final class Part{List<Word> words=new ArrayList<>();List<Mark> marks=new ArrayList<>();char end=0;boolean note,fix;
        boolean has(String k){for(Mark m:marks)if(m.kind.equals(k))return true;return false;}
        boolean dated(){return has("DATE")||has("REPEAT");}
        void mark(String kind,List<Word> w){int a=words.size();words.addAll(w);marks.add(new Mark(kind,a,words.size()));}
        int content(){int n=0;for(int i=0;i<words.size();i++)if(free(i)&&!FILLER.contains(words.get(i).f)&&!LEAD.contains(words.get(i).f))n++;return n;}
        boolean free(int i){for(Mark m:marks)if(i>=m.from&&i<m.to)return false;return true;}
    }
    private static final String ORDER="birincisi|ikincisi|ucuncusu|dorduncusu|besincisi|birinci|ikinci|ucuncu|sonuncusu";
    private static Set<String> set(String s){return new HashSet<>(Arrays.asList(s.split(" ")));}
    private static final Set<String> FILLER=set("iste sey yani hani ee eee e ii iii hmm him sanirim galiba aslinda"),
        LEAD=set("ve sonra ayrica ardindan sonrasinda tamam evet once ilk de da ya bi bir hem peki simdi ama neyse artik birincisi ikincisi ucuncusu dorduncusu besincisi sonuncusu"),
        IMPERATIVE=set("al ara yap gonder yatir ode git hatirlat bak sor yaz oku gel kalk uyan hazirla basla bitir et temizle topla yika utule ver gotur getir tasi kur tak degistir guncelle yukle indir imzala cek birak konus gorus bulus calis katil izle dinle paylas unutma ertele planla arastir ogren tamamla duzenle basvur yenile uzat ekle sil kes boya doldur bosalt gezdir besle sula kapat bul coz ezberle dene olc lehimle hallet cikar ugra at ic"),
        NOT_PAST=set("yedi simdi kendi kedi hadi haydi adi kredi kilidi cildi yurdu dordu adedi derdi testi ustu dostu postu listesi abdi efendi kandi bandi fondu standi trendi takdi kaydi maddi ciddi pesi dusti"),
        NOT_FUTURE=set("hocam kocam amcam gecem sicak bacak bucak kucak ocak yatacak");
    private static final Pattern FUTURE=Pattern.compile(".*[ae]ca(?:k|g(?:im|iz)|ksin|ksiniz|klar)$|.*[ae]ce(?:k|g(?:im|iz)|ksin|ksiniz|kler)$|.{2,}[iuae]?c[ae][mz]$"),
        PRESENT=Pattern.compile(".+[iu]yor(?:um|uz|sun|sunuz|lar)?$"),MUST=Pattern.compile(".{2,}m[ae]li(?:yim|yiz)?$"),WISH=Pattern.compile(".{2,}[ae]yim$|.{3,}[ae]lim$"),
        HABIT=Pattern.compile("(?:ol|gid|gel|yap|ed|al|ar|bak|kal|var|ulas|cik|kalk|basla|don|ugra|gec)[iuae]?r(?:im|iz|uz|um)$"),MAYBE=Pattern.compile(".+[ae]bili(?:r|riz|rim)$"),
        PAST=Pattern.compile(".*(?:[fstkchp]t|[^fstkchp]d)[iu](?:m|k|niz|nuz|lar|ler)?$"),HEARD=Pattern.compile(".{2,}m[iu]s(?:im|iz|lar|ler)?$"),
        DIGIT_TIME=Pattern.compile("(\\d{1,2})[:.](\\d{2})(?:'?[a-z]{1,4})?"),AT=Pattern.compile("(\\d{1,2})'?(?:d[ae]|t[ae]|d[ae]n|t[ae]n|[iu]nd[ae]|e|a|ye|ya)(?:ki)?"),
        NUMBER_AT=Pattern.compile("(?:bir|iki|uc|dort|dord|bes|alti|yedi|sekiz|dokuz|on|yirmi)(?:d[ae]|t[ae])"),
        PART_OF_DAY=Pattern.compile("(?:sabah|aksam|ogle|oglen|ogleyin|gece|ikindi|aksamustu)(?:i|a|e|ye|si|leyin|lari|n|ni|dan|den)?"),
        WEEKDAY=Pattern.compile("(pazartesi|sali|carsamba|persembe|cumartesi|cuma|pazar)(?:'?(?:y[ae]|y[iu]|s[iu]|n[iu]n|d[ae]n|d[ae]|den|dan|ye|ya|leri|lari|a|si|nin))?"),
        MONTH=Pattern.compile("(?:ocak|subat|mart|nisan|mayis|haziran|temmuz|agustos|eylul|ekim|kasim|aralik|ocag|aralig)(?:'?[a-z]{1,4})?"),
        NUMBER=Pattern.compile("\\d{1,2}|bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz|on|yirmi|otuz"),
        HEADER=Pattern.compile("(?:sunlar[a-z]*|bunlar[a-z]*|su|bu|isler[a-z]*|islerim|plan[a-z]*|icin|program[a-z]*|listem?|yapilacak[a-z]*|yapacak[a-z]*|neler|soyle|hallet[a-z]*|yap[a-z]*|var|lazim|gerek[a-z]*|et[a-z]*|ol[a-z]*|benim|bana|bir|iki|uc|dort|bes|isim|onemli|gorev[a-z]*|ekle)");

    // ---------- gün ve saat sözleri ----------
    private static String f(List<Word> w,int i){return i>=0&&i<w.size()?w.get(i).f:"";}
    private static boolean unit(String s){return s.matches("(?:gun|hafta|ay|saat|dakika|dk)(?:a|e|ya)?");}
    /** i'den başlayan gün, saat ya da tekrar sözü; yoksa null. */
    private static Mark mark(List<Word> w,int i){
        String s=f(w,i),n=f(w,i+1),o=f(w,i+2);int e;
        if(s.equals("her")){
            if(n.equals("ayin")&&!o.isEmpty())return new Mark("REPEAT",i,number(w,i+2)>0?i+2+number(w,i+2):i+2);
            if(n.matches("gun|hafta|ay|sabah|aksam|gece")||WEEKDAY.matcher(n).matches())return new Mark("REPEAT",i,i+2+(f(w,i+2).matches("gunu?")&&!n.equals("gun")?1:0));
            return null;}
        if(s.equals("hafta")&&n.startsWith("ic"))return new Mark("REPEAT",i,o.equals("her")&&f(w,i+3).startsWith("gun")?i+4:i+2);
        if(s.matches("(pazartesi|sali|carsamba|persembe|cuma|cumartesi|pazar)(leri|lari)"))return new Mark("REPEAT",i,i+1);
        // gün
        if(s.matches("yarin(?:a|ki|dan)?|bugun(?:e|ku|den)?"))return until(w,i,i+1);
        if(s.matches("obur|ertesi")&&n.startsWith("gun"))return until(w,i,i+2);
        if(s.equals("bu")&&PART_OF_DAY.matcher(n).matches())return new Mark("DATE",i,i+1);          // "bu akşam": gün bugündür, saat ardından okunur
        if(s.equals("ayin")&&(e=number(w,i+1))>0)return until(w,i,i+1+e);
        if((e=number(w,i))>0&&MONTH.matcher(f(w,i+e)).matches())return until(w,i,i+e+1+(f(w,i+e+1).matches("20\\d\\d(?:'?[a-z]{1,3})?")?1:0));
        if(MONTH.matcher(s).matches()&&s.matches(".*'?[iu]n$")&&(e=number(w,i+1))>0)return until(w,i,i+1+e);
        if((e=number(w,i))>0&&f(w,i+e).matches("gun|hafta|ay")&&f(w,i+e+1).matches("sonra(?:ya|ki)?|icinde"))return new Mark("DATE",i,i+e+2);
        if((e=number(w,i))>0||s.equals("yarim")){int k=s.equals("yarim")?i+1:i+e;if(f(w,k).equals("bucuk"))k++;if(f(w,k).matches("saat|dakika|dk")&&f(w,k+1).matches("sonra|icinde"))return new Mark("TIME",i,k+2);}
        if(s.matches("onumuzdeki|gelecek|bu|haftaya")){
            if(WEEKDAY.matcher(n).matches())return until(w,i,i+2+(o.matches("gun[a-z]*")?1:0));
            if(!s.equals("haftaya")&&!s.equals("bu")&&n.matches("hafta|ay"))return new Mark("DATE",i,i+2);
            if(!s.equals("haftaya")&&n.equals("hafta")&&o.startsWith("son"))return new Mark("DATE",i,i+3);
            if(s.equals("haftaya"))return new Mark("DATE",i,i+1);}
        if(s.startsWith("haftason")||s.matches("hafta|ay|yil")&&n.matches("son[a-z]*|bas[a-z]{1,4}"))return new Mark("DATE",i,i+(s.startsWith("haftason")?1:2));
        if(WEEKDAY.matcher(s).matches()&&!s.matches("pazara|pazardan|pazari"))return until(w,i,i+1+(n.matches("gun[a-z]*")?1:0));
        // saat
        if(s.equals("ogleden")&&n.matches("sonra|once")){e=clock(w,i+2,true);return new Mark("TIME",i,e>0?e:i+2);}
        if(PART_OF_DAY.matcher(s).matches()){if(n.matches("yeme[a-z]+|namaz[a-z]*|ezan[a-z]*|kahvalti[a-z]*|kurs[a-z]*|okul[a-z]*"))return null;e=clock(w,i+1,true);if(e==0)e=i+1;return new Mark("TIME",i,f(w,e).equals("kadar")?e+1:e);}
        e=clock(w,i,false);return e>0?new Mark("TIME",i,e):null;
    }
    /** "cumaya kadar", "yarın için": ek sözcük de güne dahildir. */
    private static Mark until(List<Word> w,int a,int b){return new Mark("DATE",a,f(w,b).matches("kadar|icin|itibaren")?b+1:b);}
    /** Gün sayısı: "23", "23'üne", "yirmi üçüne". Kaç sözcük sürdüğünü döndürür. */
    private static int number(List<Word> w,int i){
        String s=f(w,i);if(s.matches("\\d{1,2}(?:'?[a-z]{1,5})?")&&!s.matches("\\d+(?:kg|cm|tl|gb|mm|lt)"))return 1;
        if(s.matches("on|yirmi|otuz")&&f(w,i+1).matches("(?:bir|iki|uc|dort|dord|bes|alti|yedi|sekiz|dokuz)[a-z]{0,5}"))return 2;
        return s.matches("(?:bir|iki|uc|dort|dord|bes|alti|yedi|sekiz|dokuz|on|yirmi|otuz)(?:'?(?:n?[iu]n[ae]|n?[iu]nd[ae]|[iu]|s[iu]|s[iu]n[ae]|s[iu]nd[ae]|(?:d|t)[ae]))?")?1:0;
    }
    /** Saat sözünün bittiği yer, saat değilse 0. sure: önünde "sabah", "akşam" gibi bir söz var, yalın sayı yeter. */
    private static int clock(List<Word> w,int i,boolean sure){
        int from=i;if(f(w,i).equals("saat")||f(w,i).equals("saati")){i++;sure=true;}
        String s=f(w,i),n=f(w,i+1);
        if(DIGIT_TIME.matcher(s).matches()){String[] x=s.split("[:.]");int h=Integer.parseInt(x[0]),m=Integer.parseInt(x[1].substring(0,2));return h<24&&m<60?i+1+(sure&&n.matches("gibi|civari")?1:0):0;}
        int k=number(w,i);if(k==0)return 0;String last=f(w,i+k-1),next=f(w,i+k);
        if(s.matches("\\d+.*")&&Integer.parseInt(s.replaceAll("\\D.*",""))>24)return 0;
        if(next.startsWith("bucuk"))return sure||next.matches("bucuk(?:ta|a|tan)")||f(w,i+k+1).matches("gibi|civari")?i+k+1+(f(w,i+k+1).matches("gibi|civari")?1:0):0;
        if(next.matches("ceyrek|\\d{1,2}|bes|on|yirmi")&&f(w,i+k+1).matches("gece|kala|var|geciyor"))return i+k+2;
        if(AT.matcher(last).matches()&&last.matches("\\d+'?(?:d[ae]|t[ae]|d[ae]ki|t[ae]ki)")||NUMBER_AT.matcher(last).matches())return i+k;
        if(!sure||unit(next)||next.matches("tane|kisi|lira|tl|adet|kilo|metre"))return 0;
        return i+k+(next.matches("gibi|civari")?1:0);
    }

    // ---------- yüklemler ----------
    /** Cümleyi bitiren sözcüğün türü: g gelecek, l gereklilik, i buyruk, v var, s şimdiki zaman, p geçmiş ya da durum; değilse 0. */
    private static char end(List<Word> w,int i){
        String s=f(w,i),n=f(w,i+1);if(s.isEmpty())return 0;
        if(s.equals("gunu")&&f(w,i-1).matches("dogum|son")||s.matches("yildonumu|dogumgunu"))return n.isEmpty()||n.matches("icin|var|hediye[a-z]*|parti[a-z]*|pasta(?:si|sini)|kutla[a-z]*|de|da|yemeg[a-z]*")?0:'v';
        if(s.matches("lazim|lazimdi|gerek|gerekiyor|gerekli|gerekecek|sart")||MUST.matcher(s).matches()&&s.length()>6)return n.equals("olan")?0:'l';
        if(s.matches("var|olsun|olur"))return 'v';
        if(s.matches("yok|yoktu|vardi|degil|iptal|bozuk|bozuldu|serbestim|musaitim"))return n.matches("et|ettir")||n.startsWith("ed")?0:'p';
        if(s.matches(".{2,}m[ae]y[ae]c[ae].+|.{2,}m[iu]yor.*"))return 'p';                         // "gitmeyeceğim": yapılacak iş değildir, not olur
        if(!NOT_FUTURE.contains(s)&&s.length()>4&&FUTURE.matcher(s).matches()||s.equals("yatacak"))return n.matches("sey[a-z]*|yer[a-z]*|zaman|icin|kadar|is|isler[a-z]*|gun|kisi|lazim|gerek[a-z]*|olan|sekilde")?0:'g';
        if(MAYBE.matcher(s).matches())return 'p';
        if(PRESENT.matcher(s).matches())return 's';
        if(s.length()>4&&WISH.matcher(s).matches()||HABIT.matcher(s).matches())return 'g';
        if(IMPERATIVE.contains(s)){
            // "markete git deterjan al" tek iştir; "ara ver", "al götür" de bölünmez.
            if(s.matches("git|gel")&&!n.isEmpty()&&mark(w,i+1)==null&&!LEAD.contains(n)&&!n.equals("bir"))return 0;
            if(s.matches("ara|at|ic|et|kur|yaz")&&(n.matches("ver|ol|et|edecegim|etmem|edeyim|sinav[a-z]*|tatil[a-z]*")))return 0;
            return 'i';}
        if(s.length()>3&&!NOT_PAST.contains(s)&&PAST.matcher(s).matches()||s.length()>5&&HEARD.matcher(s).matches())return 'p';
        return 0;
    }

    // ---------- bölme ----------
    private static List<Part> split(List<Word> w){
        List<Part> out=new ArrayList<>();Part p=new Part();boolean closed=false;
        for(int i=0;i<w.size();){
            String s=f(w,i),n=f(w,i+1);
            if(s.isEmpty()){i++;continue;}
            if(closed&&s.matches("da|de|ya|zaten")){i++;continue;}                                       // "var da", "alayım da"
            if(closed||p.content()>0&&s.matches(ORDER)||p.content()>0&&s.equals("bir")&&n.equals("de")||p.content()>0&&s.equals("ayrica")||p.content()>0&&s.matches("sonra|ardindan")&&!f(w,i-1).matches(".*(?:d|t)[ae]n")
                ||p.content()>0&&s.equals("ve")&&(!p.marks.isEmpty()&&p.marks.get(p.marks.size()-1).to==p.words.size())){p=open(out,p);closed=false;}
            if(s.matches("pardon|duzeltiyorum")||s.equals("yok")&&n.equals("yok")){p=open(out,p);p.fix=!out.isEmpty();i+=s.equals("yok")?2:1;continue;}
            // not işaretleri
            if(s.equals("not")&&n.matches("al|et|dus|alin|edin|olarak")){int k=i+2;if(n.equals("olarak"))k=f(w,k).matches("ekle|kaydet|yaz|al")?k+1:k;
                int z=p.words.size()-1;if(z>0&&p.words.get(z).f.matches("bunu|bunlari")&&p.content()>1){p.words.remove(z);p.note=true;closed=true;i=k;continue;}   // "kapının şifresi 4821 bunu not et"
                boolean back=p.content()==0||p.words.size()<=2&&p.words.stream().allMatch(x->x.f.matches("bunu|sunu|bunlari|da|de"));
                if(back&&!p.words.isEmpty()&&!out.isEmpty()&&p.words.get(0).f.matches("bunu|bunlari")){out.get(out.size()-1).note=true;p=new Part();}   // "... bunu not et"
                else{if(!back)p=open(out,p);else p.words.clear();p.note=true;}
                i=k;continue;}
            if(s.matches("aklimda|aklima")&&n.matches("olsun|gelmisken|geldi")){p=open(out,p);p.note=true;i+=2;continue;}
            Mark m=mark(w,i);
            if(m!=null){
                boolean day=!m.kind.equals("TIME");int c=p.content();
                // "... var saat 10'da / 20 Ocak'ta ...": tek başına kalan saat önceki kayda aittir.
                if(day&&c==0&&p.has("TIME")&&!p.dated()&&!out.isEmpty()&&!out.get(out.size()-1).has("TIME")){back(out,p);p=new Part();}
                else if(p.note){if(c>1&&ends(w,m.to))p=open(out,p);}                                       // not alınırken yeni bir iş başladı
                else if(c>0&&(day?p.dated()||p.has("TIME"):p.has("TIME")||p.dated()&&bare(w,m.to,p)))p=open(out,p);
                p.mark(m.kind,w.subList(m.from,m.to));i=m.to;continue;}
            p.words.add(w.get(i));char e=end(w,i);
            if(e!=0){p.end=e;closed=true;if(f(w,i+2).equals("icin")&&mark(w,i+1)==null&&(i+3>=w.size()||mark(w,i+3)!=null)){p.words.add(w.get(i+1));p.words.add(w.get(i+2));i+=2;}}   // "servis gelecek araba için"
            i++;
        }
        if(p.content()==0&&p.has("TIME")&&!out.isEmpty()&&!out.get(out.size()-1).has("TIME")&&!p.fix)back(out,p);else open(out,p);
        return out;
    }
    /** Günü söylenmiş, adı geçmiş ve saati olmayan kayıttan sonra gelen saat: ardından yeni bir ad geliyorsa ayrı kayıttır ("yarın sunum 14'te toplantı"). */
    private static boolean bare(List<Word> w,int next,Part p){
        int k=next;while(FILLER.contains(f(w,k))||f(w,k).matches("de|da"))k++;
        if(k>=w.size()||mark(w,k)!=null||LEAD.contains(f(w,k))||end(w,k)!=0)return false;
        // ardından gelen sözcükler yüklemle bitiyorsa aynı cümle sürüyordur ("yarın dişçiye 3'te gideceğim")
        for(int j=k;j<w.size()&&j<k+6;j++){if(mark(w,j)!=null)break;char e=end(w,j);if(e!=0)return j>k&&false;}
        return true;
    }
    private static boolean ends(List<Word> w,int from){for(int j=from;j<w.size()&&j<from+8;j++)if(end(w,j)!=0)return true;return false;}
    private static void back(List<Part> out,Part p){Part q=out.get(out.size()-1);int at=q.words.size();q.words.addAll(p.words);for(Mark m:p.marks)q.marks.add(new Mark(m.kind,m.from+at,m.to+at));}
    private static Part open(List<Part> out,Part p){if(!p.words.isEmpty())out.add(p);return new Part();}

    // ---------- görev adı ----------
    private static final String V="aeıioöuü";
    private static boolean vowel(char c){return V.indexOf(c)>=0;}
    /** "gid" → "git", "aray" → "ara", "yi" → "ye". */
    private static String stem(String s){
        if(s.length()<2)return s;
        if(s.equals("yi")||s.equals("yiy"))return "ye";if(s.equals("di")||s.equals("diy"))return "de";
        if(s.endsWith("gid")||s.endsWith("ed")||s.equals("güd"))return s.substring(0,s.length()-1)+"t";
        if(s.length()>3&&s.endsWith("y")&&vowel(s.charAt(s.length()-2))&&!s.matches("duy|giy|soy|say|koy|yay"))return s.substring(0,s.length()-1);
        return s;
    }
    private static String cut(String s,String pattern){Matcher m=Pattern.compile("^(.{2,}?)(?:"+pattern+")$").matcher(s);return m.matches()?stem(m.group(1)):null;}
    /** Son fiili defterdeki gibi buyruk yapar: "göndermem lazım" → "gönder", "gideceğim" → "git". Emin olamazsa null. */
    private static String verb(String s,boolean must){
        String r=must?cut(s,"m[ae]m|m[ae]m[ıi]z|m[ae]k"):null;
        if(r==null)r=cut(s,"m[ae]k|[ae]c[ae]ğ[ıi](?:m|z)|[ıiuü]c[ae][mz]|m[ae]l[ıi]y[ıi][mz]|m[ae]y[ıi]");
        if(r==null)r=cut(s,"[ae]y[ıi]m|[ae]l[ıi]m");
        if(r==null&&s.matches(".{1,}[ıiuü]yor(?:um|uz)")){
            String b=s.replaceAll("[ıiuü]yor(?:um|uz)$","");
            for(String x:new String[]{b,stem(b),b+"a",b+"e"})if(IMPERATIVE.contains(SmartDate.fold(x))||x.matches("çık|uyu|bekle|yürü"))return x;}
        return r;
    }
    private static final Set<String> KEEP_I=set("toplantı mesai randevu gezi parti sergi söyleşi kahvaltı koşu dişçi kuru");
    /** "toplantım var" → "toplantı", "sınavım var" → "sınav"; önünde ad varsa tamlama kalır: "halı saha maçım" → "halı saha maçı". */
    private static String mine(String s,boolean joined){
        if(!s.matches(".{2,}["+V+"]m(?:[ıiuü]z)?")||s.matches("(?:film|akşam|tam|eğitim|öğretim|bakım|çekim|üretim|dönem|bayram|program|sistem|resim|işlem|kalem|yarım|takım|antrenman|seçim|dilim|bölüm|ulaşım|yayın|tanıtım|basım|montaj|yatırım|ödem|kayım|kurum|yorum|konum|sunum|durum|oturum|ölüm|çözüm|düğüm)"))return s;
        String t=s.replaceAll("m(?:[ıiuü]z)?$","");char c=t.charAt(t.length()-1);
        if("aeoö".indexOf(c)>=0||KEEP_I.contains(t))return joined?t+"s"+(c=='a'||c=='ı'?"ı":c=='e'||c=='i'?"i":c=='o'||c=='u'?"u":"ü"):t;
        if(joined)return t;
        t=t.substring(0,t.length()-1);return t.endsWith("ğ")?t.substring(0,t.length()-1)+"k":t;
    }
    private static String low(String s){return SmartTask.lower(s);}
    private static String title(Part p){
        List<String> t=new ArrayList<>();
        for(int i=0;i<p.words.size();i++){String s=p.words.get(i).f;
            boolean namaz=!p.free(i)&&s.startsWith("cuma")&&f(p.words,i+1).startsWith("namaz");
            if((p.free(i)||namaz)&&!FILLER.contains(s)&&!(s.matches("de|da")&&i>0&&!p.free(i-1)))t.add(p.words.get(i).raw);}
        while(!t.isEmpty()&&(LEAD.contains(SmartDate.fold(t.get(0)))&&!(SmartDate.fold(t.get(0)).equals("bir")&&t.size()>1&&!SmartDate.fold(t.get(1)).equals("de"))||SmartDate.fold(t.get(0)).matches("gunu?|saat|ondan|bundan|bana|aksama|benim|onemli|icin")&&t.size()>1))t.remove(0);
        for(int i=t.size()-1;i>0;i--)if(SmartDate.fold(t.get(i)).matches("bana")||i==t.size()-1&&SmartDate.fold(t.get(i)).matches("de|da|ve|sonra")||i==t.size()-1&&SmartDate.fold(t.get(i)).matches("hatirlat|unutma")&&SmartDate.fold(t.get(i-1)).matches(".{2,}m[ae][yn]?[iu]"))t.remove(i);
        if(t.isEmpty())return "";
        boolean must=p.end=='l';int z=t.size()-1;String last=SmartDate.fold(t.get(z));
        if(must&&last.matches("lazim|lazimdi|gerek|gerekiyor|gerekli|gerekecek|sart")&&z>0){t.remove(z--);}
        else if(last.equals("var")&&z>0){t.remove(z--);t.set(z,mine(t.get(z),z>0&&!SmartDate.fold(t.get(z-1)).matches(".*(?:d|t)[ae]n?|.*l[ae]|.*[iu]n|bir|cok|onemli|ile|icin|de|da")));}
        String v=p.end=='g'||must||p.end=='s'||p.end==0&&low(t.get(z)).matches(".{2,}m[ae]k")&&!low(t.get(z)).matches("yemek|ekmek|çakmak|kaymak|parmak")||low(t.get(z)).matches(".{2,}m[ae]y[ıi]")?verb(low(t.get(z)).replace("'",""),must):null;if(v!=null)t.set(z,v);
        String s=String.join(" ",t).replaceAll("^[\\s,.;:-]+|[\\s,.;:-]+$","");if(s.isEmpty())return s;
        String a=s.substring(0,1);return (a.equals("i")?"İ":a.equals("ı")?"I":a.toUpperCase(Locale.ROOT))+s.substring(1);
    }
    private static String sentence(Part p){
        StringBuilder b=new StringBuilder();for(Word x:p.words)if(!FILLER.contains(x.f))b.append(b.length()>0?" ":"").append(x.raw);
        String s=b.toString().replaceAll("(?iu)^(?:ve|ayrıca|sonra|bir de|bi de|tamam|evet|de|da|ki)\\s+","").trim();if(s.isEmpty())return s;
        String a=s.substring(0,1);return (a.equals("i")?"İ":a.equals("ı")?"I":a.toUpperCase(Locale.ROOT))+s.substring(1);
    }

    /** Ekranın diline göre: Türkçe buradaki, İngilizce PlanEn'deki kurallarla. */
    static JSONArray hear(String said,LocalDateTime now) throws JSONException {return Dil.en?PlanEn.read(said,now):read(said,now);}
    /** Sonuç: {"kind":"task","title","day","time","repeat"} ve {"kind":"note","body"} kayıtları, söylendiği sırayla. */
    static JSONArray read(String said,LocalDateTime now) throws JSONException {
        List<Word> w=new ArrayList<>();
        // Noktalama varsa (bazı tanıyıcılar koyar) yalnızca ayırıcı boşluk sayılır; cümle sonunu yüklem belirler.
        for(String x:said.replaceAll("([,;!?]|\\.(?!\\d))+"," ").trim().split("\\s+"))if(!x.isEmpty())w.add(new Word(x));
        JSONArray out=new JSONArray();String day="";JSONObject last=null;boolean weekday=false;
        for(Part p:split(w)){
            if(out.length()>=MAX)break;
            StringBuilder text=new StringBuilder();List<SmartTask.Span> spans=new ArrayList<>();int[] at=new int[p.words.size()+1];
            for(int i=0;i<p.words.size();i++){at[i]=text.length();text.append(p.words.get(i).raw).append(' ');}at[p.words.size()]=text.length();
            boolean tonight=false;
            for(Mark m:p.marks){String t=text.substring(at[m.from],at[m.to]-1);if(m.kind.equals("DATE")&&SmartDate.fold(t).equals("bu")){tonight=true;continue;}spans.add(new SmartTask.Span(m.kind,t,at[m.from],at[m.to]-1));}
            SmartDate.When when=SmartDate.of(text.toString(),spans,now,tonight?now.toLocalDate().toString():p.dated()?"":day);
            boolean own=p.dated()||p.has("TIME");String told=text.toString();
            if(last!=null&&!p.fix&&!when.day.isEmpty()){
                // Plan sırayla anlatılır: "salı ... çarşamba ... perşembe" ileri gider.
                LocalDate d=LocalDate.parse(when.day),b=day.isEmpty()?d:LocalDate.parse(day);
                for(Mark m:p.marks)if(m.kind.equals("DATE")&&WEEKDAY.matcher(p.words.get(m.from).f).matches()&&d.isBefore(b)&&!d.plusDays(7).isBefore(b)&&weekday)when.day=d.plusDays(7).toString();
                // "akşam ablam geliyor, 9'da alacağım": akşamdan sonra söylenen 9, 21:00'dir.
                if(when.day.equals(last.getString("day"))&&!when.time.isEmpty()&&last.getString("time").compareTo("17:00")>=0&&when.time.compareTo("06:00")>=0&&when.time.compareTo("12:00")<0&&!SmartDate.fold(told).matches(".*(sabah|ogle|\\b0\\d[:.]).*")){
                    LocalTime later=LocalTime.parse(when.time).plusHours(12);if(!later.isBefore(LocalTime.parse(last.getString("time"))))when.time=later.toString();}
            }
            for(Mark m:p.marks)if(m.kind.equals("DATE"))weekday=WEEKDAY.matcher(p.words.get(m.from).f).matches();
            if(p.content()==0&&!p.fix){if(p.dated()&&!when.day.isEmpty())day=when.day;continue;}
            boolean header=true;for(int i=0;i<p.words.size();i++)if(p.free(i)&&!FILLER.contains(p.words.get(i).f)&&!LEAD.contains(p.words.get(i).f)&&!HEADER.matcher(p.words.get(i).f).matches())header=false;
            if(header&&!p.fix&&!p.note){if(!when.day.isEmpty()&&own)day=when.day;continue;}                 // "ayın 23'üne şunları halletmem lazım"
            if(p.fix&&last!=null){                                                                       // "pardon 20'de": önceki kaydı düzeltir
                if(!when.time.isEmpty()){last.put("time",when.time);if(p.dated()||last.getString("day").isEmpty())last.put("day",when.day);}else if(p.dated())last.put("day",when.day);
                day=last.getString("day");if(own)continue;}
            boolean task=!p.note&&p.end!='p'&&(own||p.end=='g'||p.end=='l'||p.end=='i'||!day.isEmpty()&&p.end!='s');
            if(!task){
                String s=sentence(p);if(s.length()<3)continue;
                if(last==null&&out.length()>0&&!p.note){JSONObject n=out.getJSONObject(out.length()-1);n.put("body",n.getString("body")+"\n"+s);continue;}   // art arda gelen bilgiler tek not olur
                out.put(new JSONObject().put("kind","note").put("body",s));last=null;continue;
            }
            String title=title(p);if(title.length()<2)continue;if(title.length()>180)title=title.substring(0,180);
            String d=own?when.day:day;if(!p.dated()&&!when.day.isEmpty()&&day.isEmpty()&&!p.has("TIME"))d="";
            last=new JSONObject().put("kind","task").put("title",title).put("day",d).put("time",own?when.time:"").put("repeat",own?when.repeat:"");out.put(last);
            if(!d.isEmpty()&&when.repeat.isEmpty())day=d;
        }
        return out;
    }
}
