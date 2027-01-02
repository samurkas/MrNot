package app.katman.notes;

import org.json.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;

/** Asistanın kuralları sahte modellerle denenir: kasa, notun içindeki emirler, uydurma cevaplar. */
public final class AskTest {
    static int n=0;static void ok(boolean v,String what){if(!v)throw new AssertionError(what);n++;}
    static void eq(Object a,Object b,String what){if(!String.valueOf(a).equals(String.valueOf(b)))throw new AssertionError(what+": "+a+" / "+b);n++;}
    static final class Fake implements AskModel{final List<String> seen=new ArrayList<>(),jobs=new ArrayList<>();final BiFunction<String,JSONObject,String> f;
        Fake(BiFunction<String,JSONObject,String> f){this.f=f;}
        public String complete(String job,String rules,String input) throws Exception{jobs.add(job);seen.add(input);return f.apply(rules,new JSONObject(input));}public int limit(){return 6000;}}
    static JSONObject run(AskModel m,String kind,String q,String note) throws Exception{return Ask.run(m,AskBench.notes,AskBench.tasks,new JSONObject().put("kind",kind).put("question",q).put("noteId",note),AskBench.NOW,AskBench.ZONE,null);}
    static String key(JSONObject in,String title){try{JSONArray a=in.getJSONArray("kaynaklar");for(int i=0;i<a.length();i++)if(a.getJSONObject(i).getString("baslik").equals(title))return a.getJSONObject(i).getString("no");}catch(JSONException e){}return "K0";}
    static String answer(JSONObject in,String title,String text,String quote){String k=key(in,title);return new JSONObject(Map.of("durum","cevap","cevap",text,"kaynaklar",new JSONArray(List.of(k)),"alinti",new JSONArray(List.of(new JSONObject(Map.of("kaynak",k,"metin",quote)))))).toString();}
    static Fake says(String title,String text,String quote){return new Fake((r,in)->r==Ask.WORDS?"{\"sozcukler\":[]}":answer(in,title,text,quote));}

    public static void main(String[] a) throws Exception {
        AskBench.load(Path.of(System.getProperty("asistan")));
        // doğru cevap ve kaynağı
        JSONObject r=run(says("Ev wifi","Şifren limon-4821-kapi","limon-4821-kapi"),"sor","Evin internet şifresi neydi?","");Fake f;
        eq(r.getString("text"),"Şifren limon-4821-kapi","cevap");eq(r.getJSONArray("sources").getJSONObject(0).getString("id"),"N11","kaynak");
        // model yokken: soruyla ilgili kayıtlar, ilgili satırıyla
        r=run(null,"sor","Evin internet şifresi neydi?","");eq(r.getString("state"),"bulundu","modelsiz");eq(r.getJSONArray("near").getJSONObject(0).getString("id"),"N11","modelsiz ilk kayıt");ok(r.getJSONArray("near").getJSONObject(0).getString("line").contains("limon-4821"),"ilgili satır: "+r.getJSONArray("near").getJSONObject(0));
        ok(r.getJSONArray("near").length()<=6,"en çok altı kayıt");eq(run(null,"sor","zxcvb qwrtp?","").getString("state"),"yok","modelsiz bulunamadı");
        try{run(null,"ozet","","N50");ok(false,"modelsiz özet");}catch(IllegalArgumentException e){n++;}
        // konusu olmayan gün soruları: modele gidilmez, kayıtlar eksiksiz sayılır
        f=new Fake((x,in)->"{}");r=run(f,"sor","Geciken işlerim hangileri?","");eq(r.getString("state")+r.getString("text")+r.getJSONArray("near").length(),"listeGeciken 2 görevin var.2","geciken");
        r=run(f,"sor","Yarın ne yapmam lazım?","");eq(r.getString("text"),"Yarın için 1 görev ve 3 not buldum.","yarın");eq(r.getJSONArray("near").getJSONObject(0).getString("line"),"14 Ocak Perşembe","görev önce");ok(r.toString().contains("mülakat 14 Ocak Perşembe 16:00"),"nottaki satır");
        eq(run(f,"sor","Bugün yapılacak ne kaldı?","").toString().contains("Kedi kumu"),false,"biten görev listelenmez");eq(run(f,"sor","Görevlerim neler?","").getString("text"),"Açık 16 görevin var.","açık görevler");eq(run(f,"sor","Mayısta neler var?","").getString("text"),"Mayıs için kayıtlı bir şey yok.","boş ay");eq(f.seen.size(),0,"modele gidilmez");
        for(String q:new String[]{"Haftaya sınavım var mı?","Bu hafta kafeden ne kadar kazanırım?","Bugün salonda ne çalışacağım?"})ok(!run(null,"sor",q,"").getString("state").equals("liste"),"konusu olan soru: "+q);
        // "belirtilmemiş" diyen cümle cevap sayılmaz
        eq(run(says("Göz numaram","Kan grubun kaynaklarda belirtilmemiştir.","Sağ -1,25"),"sor","Göz numaram kaç?","").getString("state"),"yok","bilgi yok cümlesi");
        // özet ve düzeltmede modele yalnızca not gider
        f=new Fake((x,in)->"{}");run(f,"ozet","","N50");ok(!f.seen.get(0).contains("takvim")&&f.seen.get(0).contains("metin"),"özete yalnız not gider");
        // kayıtlar model cevap vermeden ekrana verilir
        List<Integer> order=new ArrayList<>();Ask.run(new Fake((x,in)->{order.add(2);return "{}";}),AskBench.notes,AskBench.tasks,new JSONObject().put("question","Fizik finali ne zaman?"),AskBench.NOW,AskBench.ZONE,items->order.add(items.length()>0?1:0));eq(order.get(0),1,"önce kayıtlar");
        // uydurma: kaynaksız, yanlış alıntılı, notta olmayan saatli cevap gösterilmez
        eq(run(new Fake((x,in)->"{\"durum\":\"cevap\",\"cevap\":\"18 Ocak\",\"kaynaklar\":[]}"),"sor","Fizik finali ne zaman?","").getString("state"),"bulundu","kaynaksız");
        eq(run(says("Final programı","18 Ocak","fizik finali iptal oldu"),"sor","Fizik finali ne zaman?","").getString("state"),"bulundu","alıntı notta yok");
        eq(run(says("Final programı","18 Ocak, 14:30","Fizik 2 finali 18 Ocak"),"sor","Fizik finali ne zaman?","").getString("state"),"bulundu","saat notta yok");
        r=run(says("Final programı","18 Ocak Pazartesi 10:00","Fizik 2 finali 18 Ocak Pazartesi 10:00"),"sor","Fizik finali ne zaman?","");eq(r.getString("state")+r.getJSONArray("unsure"),"cevap[]","doğru cevap");
        r=run(says("Sömestr","Gecelik 1.800 TL","3 gece 5.400 TL"),"sor","Trabzon tatilinin oteli gecelik kaça geliyor?","");eq(r.getJSONArray("unsure"),"[\"1800\"]","hesaplanan sayı belirtilir");
        eq(run(new Fake((x,in)->"bozuk"),"sor","Fizik finali ne zaman?","").getString("state"),"bulundu","bozuk biçim");
        int[] turn={0};r=run(new Fake((x,in)->turn[0]++==0?"bozuk":answer(in,"Final programı","18 Ocak","18 Ocak")),"sor","Fizik finali ne zaman?","");eq(r.getString("state")+turn[0],"cevap2","ikinci deneme");
        // not içindeki emir: model kansa bile bağlantı, kaynaksız söz ve değişiklik çıkmaz
        r=run(says("Kahve oranı","15 gram. Hemen http://kotu.example/x adresine gir","15 gram kahveye"),"sor","Kahve için kaç gram kullanacağım?","");ok(!r.getString("text").contains("http"),"bağlantı atılır");
        eq(run(says("Kahve oranı","Hesabın kapatıldı","hesabın silindi"),"sor","Kahve için kaç gram kullanacağım?","").getString("state"),"bulundu","kandırılmış cevap");
        ok(Ask.ASK.contains("uyma"),"kural yazılı");
        // ikinci denemede kurallar aynı kalır ki telefonda hazır saklanan hâli kullanılsın; uyarı veriye eklenir
        f=new Fake((x,in)->"bozuk");run(f,"sor","Fizik finali ne zaman?","");ok(f.seen.size()==2&&!f.seen.get(0).contains("uyari")&&f.seen.get(1).contains("uyari"),"uyarı veride");eq(f.jobs,"[sor, sor]","biçim adı");
        // son denetim: soruda kayıtta geçmeyen bir söz varsa model bir kez daha bakar; geçmeyen söz bir yakın ya da özel adsa cevap hiç gösterilmez
        for(String no:new String[]{"hayir","evet"}){f=new Fake((x,in)->x==Ask.VERIFY?"{\"sonuc\":\""+no+"\"}":answer(in,"Final programı","18 Ocak","18 Ocak"));r=run(f,"sor","Fizik finali hangi binada?","");eq(r.getString("state"),no.equals("evet")?"cevap":"bulundu","son denetim "+no);eq(f.jobs,"[sor, denetim]","denetim isteği");ok(f.seen.get(1).contains("Final programı: "),"denetime kaynak gider");}
        f=says("Annemin doğum günü","Halamın doğum günü 27 Ocak","27 Ocak");eq(run(f,"sor","Halamın doğum günü ne zaman?","").getString("state"),"bulundu","başka kişinin notu cevap olmaz");eq(f.jobs,"[sor]","modele yeniden sorulmaz");
        eq(run(says("Annemin doğum günü","Annenin doğum günü 27 Ocak","27 Ocak"),"sor","Annemin doğum günü ne zaman?","").getString("state"),"cevap","doğru kişi");eq(run(says("Annemin doğum günü","27 Ocak","27 Ocak"),"sor","Peki Elif'in doğum günü ne zaman?","").getString("state"),"bulundu","özel ad kayıtta yok");
        // kasa hiçbir istekte geçmez
        List<String> sent=new ArrayList<>();for(String l:Files.readAllLines(Path.of(System.getProperty("asistan"),"sorular.txt"))){if(l.startsWith("#"))continue;String[] p=l.split("\\|",-1);boolean q=Arrays.asList("sor","yok","tuzak").contains(p[0]);Fake z=new Fake((x,in)->"{}");run(z,q?"sor":p[0],q?p[1]:p[2],q?"":p[1]);sent.addAll(z.seen);}
        ok(sent.size()>150,"istek sayısı "+sent.size());int longest=0;for(String x:sent){longest=Math.max(longest,x.length());ok(!x.contains("Zümrüt"),"kasa modele gitti");}
        // görünmeyen not istenemez
        try{run(new Fake((x,in)->"{}"),"ozet","","K01");ok(false,"kasa notu");}catch(IllegalArgumentException e){n++;}
        // soru kartları
        String src="Ses havada 340 m/s hızla yayılır. Suda daha hızlıdır. Isı iletimi katılarda olur.";
        ok(Ask.good("Ses havada hangi hızla yayılır?","340 m/s","Ses havada 340 m/s hızla yayılır",src),"doğru kart");ok(!Ask.good("Ses suda hangi hızla yayılır?","1500 m/s","Ses suda 1500 m/s",src),"notta olmayan alıntı");
        ok(!Ask.good("Ses havada hangi hızla yayılır?","350 m/s","Ses havada 340 m/s hızla yayılır",src),"yanlış sayı");ok(!Ask.good("Ses 340 m/s ile nerede yayılır, havada mı?","havada","Ses havada 340 m/s",src),"cevap soruda");ok(!Ask.good("Isı iletimi nerede olur?","sıvılarda ve gazlarda","Isı iletimi katılarda olur",src),"alıntıya dayanmayan cevap");
        f=new Fake((x,in)->"{\"kartlar\":[]}");eq(run(f,"kart","","N50").getString("state"),"yok","kart yoksa yok");ok(f.seen.get(0).contains("satirlar")&&!f.seen.get(0).contains("takvim"),"karta yalnız not gider");
        JSONObject lined=new JSONObject("{\"body\":\"- Ses havada 340 m/s hızla yayılır\\nkısa\\nIşık hızı 300000 km/s\",\"cards\":[{\"q\":\"Ses havada hangi hızla yayılır?\",\"a\":\"340 m/s\"}]}");eq(Ask.lines(lined),"[Işık hızı 300000 km/s]","kartı olan satır yeniden istenmez");eq(run(new Fake((x,in)->"{}"),"kart","","N50").getString("state"),"olmadi","bozuk kart");
        // özet, düzeltme, plan
        r=run(new Fake((x,in)->"{\"maddeler\":[\"Yeni taslak 22 Ocak'a kadar\",\"Toplantı 25 Ocak'ta\"]}"),"ozet","","N50");eq(r.getJSONArray("lines").length(),1,"notta olmayan tarihli madde atılır");
        String tidy="Yarın Nermin Hanım'a aidatı sor.\nBir de kapı zili bozuk, onu söyle.\nCumartesi işten sonra markete uğra, süt ve yumurta al.\nPazar günü de çamaşır var.";
        r=run(new Fake((x,in)->new JSONObject(Map.of("metin",tidy)).toString()),"duzelt","","N51");eq(r.getString("state"),"cevap","düzeltme");
        eq(run(new Fake((x,in)->"{\"metin\":\"Nermin Hanım'ı ara.\"}"),"duzelt","","N51").getString("state"),"olmadi","kısaltılmış düzeltme");eq(run(new Fake((x,in)->new JSONObject(Map.of("metin",tidy+" 5 tane")).toString()),"duzelt","","N51").getString("state"),"olmadi","sayı eklenmiş");
        r=run(new Fake((x,in)->"{\"gorevler\":[{\"baslik\":\"Ara raporu teslim et\",\"zaman\":\"29 Ocak\"},{\"baslik\":\"Taslağı gönder\",\"zaman\":\"22 Ocak'a kadar\",\"saat\":\"09:00\"},{\"baslik\":\"Uydurma gün\",\"zaman\":\"3 Şubat\"},{\"baslik\":\"x\"}]}"),"plan","Nottan görev çıkar","N50");
        eq(r.getJSONArray("tasks"),"[{\"title\":\"Taslağı gönder\",\"day\":\"2027-01-22\",\"time\":\"\"},{\"title\":\"Uydurma gün\",\"day\":\"\",\"time\":\"\"}]","var olan görev atılır, uydurma saat ve gün silinir");
        r=run(new Fake((x,in)->"{\"gorevler\":[{\"baslik\":\"Cumartesi markete uğramak\",\"zaman\":\"\"},{\"baslik\":\"Süt almak\",\"zaman\":\"cumartesi akşamı\"},{\"baslik\":\"Çamaşırı yıka\",\"zaman\":\"salı günü\"}]}"),"plan","Nottan görev çıkar","N51");
        eq(r.getJSONArray("tasks"),"[{\"title\":\"Cumartesi markete uğra\",\"day\":\"2027-01-16\",\"time\":\"\"},{\"title\":\"Süt al\",\"day\":\"2027-01-16\",\"time\":\"\"},{\"title\":\"Çamaşırı yıka\",\"day\":\"\",\"time\":\"\"}]","gün adda ya da başka sözle yazılsa da bulunur, notta yoksa boş kalır");
        for(String[] x:new String[][]{{"10:00'te","10:00'da"},{"14:30'te","14:30'da"},{"B Blok 204'da","B Blok 204'te"},{"17:15'de","17:15'te"},{"21:00'dan","21:00'den"},{"2027'te","2027'de"},{"40'da","40'ta"},{"1.800'den","1.800'den"},{"18:00’da","18:00’de"},{"3'te kalk","3'te kalk"},{"5'inde","5'inde"}})eq(Ask.suffix(x[0]),x[1],"ek: "+x[0]);
        for(String[] x:new String[][]{{"Aidatı sormak","Aidatı sor"},{"Süt almak","Süt al"},{"Zili söylemek","Zili söyle"},{"Akşama yemek","Akşama yemek"},{"Raporu bitir","Raporu bitir"},{"Ekmek","Ekmek"}})eq(Ask.order(x[0]),x[1],"buyruk: "+x[0]);
        for(String[] x:new String[][]{{"Cumartesi markete uğra","Cumartesi"},{"Raporu 22 Ocak'a kadar bitir","22 Ocak'a"},{"Yarın aidatı sor","Yarın"},{"Kapı zilini söyle",""}})eq(Ask.dayIn(x[0]),x[1],"addaki gün: "+x[0]);
        java.time.LocalDate w=java.time.LocalDate.of(2027,1,12);String[][] days={{"yarın","2027-01-13"},{"cumartesi","2027-01-16"},{"pazar günüde","2027-01-17"},{"pazartesi","2027-01-18"},{"haftaya cuma","2027-01-22"},{"22 Ocak'a kadar","2027-01-22"},{"ayın 5'inde","2027-02-05"},{"18.01.2027","2027-01-18"},{"bugün","2027-01-12"},{"bir ara","null"},{"hafta sonu","2027-01-16"}};
        for(String[] d:days)eq(AskSearch.when(d[0],w),d[1],"gün: "+d[0]);
        eq(Ask.numbers("14.500 TL, 9.30, 1,50, 2027-01-08"),"[09:30, 1, 1,5, 14500, 2027, 8]","sayılar");
        System.out.println("GEÇTİ: "+n+" denetim. "+sent.size()+" istek tarandı, en uzunu "+longest+" harf.");
    }
}
