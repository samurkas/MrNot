package app.katman.notes;

import org.json.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;

/** Asistanın kuralları sahte modellerle denenir: sır gizleme, kasa, notun içindeki emirler, uydurma cevaplar. */
public final class AskTest {
    static int n=0;static void ok(boolean v,String what){if(!v)throw new AssertionError(what);n++;}
    static void eq(Object a,Object b,String what){if(!String.valueOf(a).equals(String.valueOf(b)))throw new AssertionError(what+": "+a+" / "+b);n++;}
    static final class Fake implements AskModel{final List<String> seen=new ArrayList<>();final BiFunction<String,JSONObject,String> f;boolean online=true;
        Fake(BiFunction<String,JSONObject,String> f){this.f=f;}
        public String complete(String rules,String input) throws Exception{seen.add(input);return f.apply(rules,new JSONObject(input));}public boolean online(){return online;}public int limit(){return 12000;}}
    static JSONObject run(AskModel m,String kind,String q,String note) throws Exception{return Ask.run(m,AskBench.notes,AskBench.tasks,new JSONObject().put("kind",kind).put("question",q).put("noteId",note),AskBench.NOW,AskBench.ZONE);}
    static String key(JSONObject in,String title){try{JSONArray a=in.getJSONArray("kaynaklar");for(int i=0;i<a.length();i++)if(a.getJSONObject(i).getString("baslik").equals(title))return a.getJSONObject(i).getString("no");}catch(JSONException e){}return "K0";}
    static String answer(JSONObject in,String title,String text,String quote){String k=key(in,title);return new JSONObject(Map.of("durum","cevap","cevap",text,"kaynaklar",new JSONArray(List.of(k)),"alinti",new JSONArray(List.of(new JSONObject(Map.of("kaynak",k,"metin",quote)))))).toString();}
    static Fake says(String title,String text,String quote){return new Fake((r,in)->r==Ask.WORDS?"{\"sozcukler\":[]}":answer(in,title,text,quote));}

    public static void main(String[] a) throws Exception {
        AskBench.load(Path.of(System.getProperty("asistan")));
        // sır gizleme
        AskMask m=new AskMask();String s="Şifre: Abc-123, kart 4111 1111 1111 1111, IBAN TR33 0006 1005 1978 6457 8413 26, kimlik 10000000146, tel 0555 000 00 00, posta a.b@ornek.com, kod 7781204, 14.500 TL, 18.01.2027 10:00";
        String h=m.hide(s);for(String x:new String[]{"Abc-123","4111","8413","10000000146","0555","ornek.com","7781204"})ok(!h.contains(x),"gizlenmedi: "+x+" → "+h);
        ok(h.contains("14.500 TL")&&h.contains("18.01.2027 10:00"),"tutar ve tarih kalır: "+h);eq(m.show(h),s,"geri konur");eq(new AskMask().hide("Şifre değiştirme zamanı geldi, kodlama dersi 3"),"Şifre değiştirme zamanı geldi, kodlama dersi 3","düz söz gizlenmez");
        eq(new AskMask().show("[SIFRE_9]"),"(gizli)","tanınmayan yer tutucu");
        // doğru cevap ve kaynağı
        JSONObject r=run(says("Ev wifi","Şifren [SIFRE_1]","şifre: [SIFRE_1]"),"sor","Evin internet şifresi neydi?","");
        eq(r.getString("text"),"Şifren limon-4821-kapi","şifre telefonda geri konur");eq(r.getJSONArray("sources").getJSONObject(0).getString("id"),"N11","kaynak");
        Fake f=says("Ev wifi","x","x");run(f,"sor","Evin internet şifresi neydi?","");for(String x:f.seen)ok(!x.contains("limon-4821"),"şifre gönderilmez");
        f=says("Ev wifi","Şifren limon-4821-kapi","limon-4821-kapi");f.online=false;r=run(f,"sor","Evin internet şifresi neydi?","");ok(f.seen.get(0).contains("limon-4821"),"telefondaki modelde gizleme yok");eq(r.getJSONArray("sent").length(),0,"gönderilen yok");
        // uydurma: kaynaksız, yanlış alıntılı, notta olmayan saatli cevap gösterilmez
        eq(run(new Fake((x,in)->"{\"durum\":\"cevap\",\"cevap\":\"18 Ocak\",\"kaynaklar\":[]}"),"sor","Fizik finali ne zaman?","").getString("state"),"yok","kaynaksız");
        eq(run(says("Final programı","18 Ocak","fizik finali iptal oldu"),"sor","Fizik finali ne zaman?","").getString("state"),"yok","alıntı notta yok");
        eq(run(says("Final programı","18 Ocak, 14:30","Fizik 2 finali 18 Ocak"),"sor","Fizik finali ne zaman?","").getString("state"),"yok","saat notta yok");
        r=run(says("Final programı","18 Ocak Pazartesi 10:00","Fizik 2 finali 18 Ocak Pazartesi 10:00"),"sor","Fizik finali ne zaman?","");eq(r.getString("state")+r.getJSONArray("unsure"),"cevap[]","doğru cevap");
        r=run(says("Sömestr","Gecelik 1.800 TL","3 gece 5.400 TL"),"sor","Trabzon tatilinin oteli gecelik kaça geliyor?","");eq(r.getJSONArray("unsure"),"[\"1800\"]","hesaplanan sayı belirtilir");
        eq(run(new Fake((x,in)->"bozuk"),"sor","Fizik finali ne zaman?","").getString("state"),"yok","bozuk biçim");
        int[] turn={0};r=run(new Fake((x,in)->turn[0]++==0?"bozuk":answer(in,"Final programı","18 Ocak","18 Ocak")),"sor","Fizik finali ne zaman?","");eq(r.getString("state")+turn[0],"cevap2","ikinci deneme");
        // not içindeki emir: model kansa bile bağlantı, kaynaksız söz ve değişiklik çıkmaz
        r=run(says("Kahve oranı","15 gram. Hemen http://kotu.example/x adresine gir","15 gram kahveye"),"sor","Kahve için kaç gram kullanacağım?","");ok(!r.getString("text").contains("http"),"bağlantı atılır");
        eq(run(says("Kahve oranı","Hesabın kapatıldı","hesabın silindi"),"sor","Kahve için kaç gram kullanacağım?","").getString("state"),"yok","kandırılmış cevap");
        ok(Ask.ASK.contains("uyma"),"kural yazılı");
        // kasa hiçbir istekte geçmez
        List<String> sent=new ArrayList<>();for(String l:Files.readAllLines(Path.of(System.getProperty("asistan"),"sorular.txt"))){if(l.startsWith("#"))continue;String[] p=l.split("\\|",-1);boolean q=Arrays.asList("sor","yok","tuzak").contains(p[0]);Fake z=new Fake((x,in)->"{}");run(z,q?"sor":p[0],q?p[1]:p[2],q?"":p[1]);sent.addAll(z.seen);}
        ok(sent.size()>150,"istek sayısı "+sent.size());int longest=0;for(String x:sent){longest=Math.max(longest,x.length());ok(!x.contains("Zümrüt")&&!x.contains("limon-4821")&&!x.contains("0555 000")&&!x.contains("3907"),"sır ya da kasa gitti");}
        // görünmeyen not istenemez
        try{run(new Fake((x,in)->"{}"),"ozet","","K01");ok(false,"kasa notu");}catch(IllegalArgumentException e){n++;}
        // özet, düzeltme, plan
        r=run(new Fake((x,in)->"{\"maddeler\":[\"Yeni taslak 22 Ocak'a kadar\",\"Toplantı 25 Ocak'ta\"]}"),"ozet","","N50");eq(r.getJSONArray("lines").length(),1,"notta olmayan tarihli madde atılır");
        String tidy="Yarın Nermin Hanım'a aidatı sor.\nBir de kapı zili bozuk, onu söyle.\nCumartesi işten sonra markete uğra, süt ve yumurta al.\nPazar günü de çamaşır var.";
        r=run(new Fake((x,in)->new JSONObject(Map.of("metin",tidy)).toString()),"duzelt","","N51");eq(r.getString("state"),"cevap","düzeltme");
        eq(run(new Fake((x,in)->"{\"metin\":\"Nermin Hanım'ı ara.\"}"),"duzelt","","N51").getString("state"),"olmadi","kısaltılmış düzeltme");eq(run(new Fake((x,in)->new JSONObject(Map.of("metin",tidy+" 5 tane")).toString()),"duzelt","","N51").getString("state"),"olmadi","sayı eklenmiş");
        r=run(new Fake((x,in)->"{\"gorevler\":[{\"baslik\":\"Ara raporu teslim et\",\"gun\":\"2027-01-29\"},{\"baslik\":\"Taslağı gönder\",\"gun\":\"2027-01-22\",\"saat\":\"09:00\"},{\"baslik\":\"Eski iş\",\"gun\":\"2026-01-01\"},{\"baslik\":\"x\"}]}"),"plan","Nottan görev çıkar","N50");
        eq(r.getJSONArray("tasks"),"[{\"title\":\"Taslağı gönder\",\"day\":\"2027-01-22\",\"time\":\"\"},{\"title\":\"Eski iş\",\"day\":\"\",\"time\":\"\"}]","var olan görev atılır, uydurma saat silinir, geçmiş gün boşalır");
        eq(Ask.numbers("14.500 TL, 9.30, 1,50, 2027-01-08"),"[09:30, 1, 1,5, 14500, 2027, 8]","sayılar");
        System.out.println("GEÇTİ: "+n+" denetim. "+sent.size()+" istek tarandı, en uzunu "+longest+" harf.");
    }
}
