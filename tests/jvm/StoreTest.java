package app.katman.notes;

import com.google.firebase.firestore.DocumentSnapshot;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import java.time.*;
import java.util.*;

/** Bilgisayarda çalışır: tests/jvm/calistir.sh. Defter, çöp kutusu, tekrar, yedek ve ekleri gerçek kodla dener. */
public final class StoreTest {
    static int passed;
    static void ok(boolean b,String what){if(!b)throw new AssertionError(what);passed++;}
    static void eq(Object a,Object b,String what){ok(Objects.equals(String.valueOf(a),String.valueOf(b)),what+": beklenen "+b+", gelen "+a);}
    interface Run{void go() throws Exception;}
    static void fails(String part,Run r) throws Exception {
        try{r.go();}catch(IllegalArgumentException|IllegalStateException e){ok(e.getMessage()!=null&&e.getMessage().contains(part),"hata metni: "+e.getMessage());return;}
        throw new AssertionError("hata bekleniyordu: "+part);
    }
    static LocalDateTime at(String s){return LocalDateTime.parse(s);}
    static LocalDate d(String s){return LocalDate.parse(s);}

    static void repeat() throws Exception {
        eq(Repeat.next("daily",d("2026-12-28"),"",at("2026-12-28T10:00")),"2026-12-29","günlük");
        eq(Repeat.next("daily",d("2026-12-28"),"",at("2026-12-30T08:00")),"2026-12-30","geç işaretlenen günlük, bugünü atlamaz");
        eq(Repeat.next("daily",d("2026-12-28"),"09:00",at("2026-12-30T10:00")),"2026-12-31","saati geçmişse yarına");
        eq(Repeat.next("daily",d("2026-12-28"),"19:00",at("2026-12-30T10:00")),"2026-12-30","saati gelmemişse bugüne");
        eq(Repeat.next("daily",d("2026-12-31"),"",at("2026-12-28T10:00")),"2027-01-01","erken tamamlanan");
        eq(Repeat.next("weekdays",d("2027-01-01"),"",at("2027-01-01T10:00")),"2027-01-04","cuma sonrası pazartesi");
        eq(Repeat.start("weekdays",d("2027-01-02")),"2027-01-04","cumartesi başlangıç pazartesiye");
        eq(Repeat.next("weekly",d("2026-12-29"),"19:00",at("2026-12-29T18:00")),"2027-01-05","haftalık");
        eq(Repeat.next("weekly",d("2026-12-01"),"",at("2026-12-29T18:00")),"2026-12-29","haftalar sonra işaretlenen, bugün günü");
        eq(Repeat.choose("monthly",d("2027-01-31"),"",""),"monthly-31","aylık gün saklanır");
        eq(Repeat.next("monthly-31",d("2027-01-31"),"",at("2027-01-31T10:00")),"2027-02-28","31 ocak > 28 şubat");
        eq(Repeat.next("monthly-31",d("2027-02-28"),"",at("2027-02-28T10:00")),"2027-03-31","28 şubat > 31 mart");
        eq(Repeat.next("monthly-31",d("2028-01-31"),"",at("2028-01-31T10:00")),"2028-02-29","artık yıl");
        eq(Repeat.next("monthly-15",d("2026-12-15"),"",at("2026-12-15T10:00")),"2027-01-15","yıl dönümü");
        eq(Repeat.choose("monthly",d("2027-02-28"),"monthly-31","2027-02-28"),"monthly-31","gün değişmediyse 31 korunur");
        eq(Repeat.choose("monthly",d("2027-02-20"),"monthly-31","2027-02-28"),"monthly-20","gün değişince yenilenir");
        eq(Repeat.choose("daily",null,"daily","2027-01-01"),"","tarihsiz görev tekrarlanmaz");
        for(String bad:new String[]{"monthly","monthly-0","monthly-32","monthly-00","yearly","DAILY"})ok(!Repeat.valid(bad),"geçersiz "+bad);
        ok(Repeat.successor(new JSONObject().put("id","x").put("day","9999-12-31").put("repeat","daily"),"",LocalDateTime.now(),1)==null,"takvim sonu");
        long t=System.nanoTime();Repeat.next("daily",d("1990-01-01"),"",at("2026-12-28T10:00"));ok(System.nanoTime()-t<200_000_000L,"çok eski görev hızlı");
    }

    static FakeAndroid android;static DeskStore db;static long clock=System.currentTimeMillis();
    static JSONObject arg(Object... kv) throws Exception {JSONObject o=new JSONObject().put("scope",db.scope());for(int i=0;i<kv.length;i+=2)o.put((String)kv[i],kv[i+1]);return o;}
    static JSONArray list(String k) throws Exception {return db.view().getJSONArray(k);}
    static JSONObject byTitle(String k,String t) throws Exception {JSONArray a=list(k);for(int i=0;i<a.length();i++)if(t.equals(a.getJSONObject(i).optString("title")))return a.getJSONObject(i);return null;}
    static DeskStore fresh(File dir) throws Exception {
        android=new FakeAndroid(dir);java.lang.reflect.Constructor<DeskStore> c=DeskStore.class.getDeclaredConstructor(android.content.Context.class);c.setAccessible(true);return db=c.newInstance(android);
    }
    static File temp() throws Exception {return Files.createTempDirectory("mrnot").toFile();}
    /** Çöp kutusundaki kayıtların silinme zamanını geriye alır. */
    static void age(long ms) throws Exception {
        java.lang.reflect.Method book=DeskStore.class.getDeclaredMethod("book"),write=DeskStore.class.getDeclaredMethod("writeBook",JSONObject.class);book.setAccessible(true);write.setAccessible(true);
        JSONObject b=(JSONObject)book.invoke(db);JSONArray rows=Trash.of(b);for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);r.put("deletedAt",r.getLong("deletedAt")-ms);}write.invoke(db,b);
    }
    static JSONObject bookNow() throws Exception {java.lang.reflect.Method m=DeskStore.class.getDeclaredMethod("book");m.setAccessible(true);return (JSONObject)m.invoke(db);}

    static void trash() throws Exception {
        fresh(temp());
        db.change("note",arg("title","Alışveriş","body","süt\nekmek","tag","Kişisel","color",2,"pin",true));
        db.change("task",arg("title","Rapor","day","2027-01-05","priority",2));
        JSONObject n=byTitle("notes","Alışveriş"),t=byTitle("tasks","Rapor");
        db.change("deleteNote",arg("id",n.getString("id")));db.change("deleteTask",arg("id",t.getString("id")));
        eq(list("notes").length(),0,"not silindi");eq(list("tasks").length(),0,"görev silindi");eq(list("trash").length(),2,"çöpte iki kayıt");
        eq(list("trash").getJSONObject(0).getString("title"),"Rapor","son silinen üstte");eq(list("trash").getJSONObject(0).getInt("days"),30,"30 gün");
        ok(!list("trash").getJSONObject(1).has("body"),"liste gövdeyi taşımaz");
        db.change("restore",arg("id",n.getString("id")));db.change("restore",arg("id",t.getString("id")));
        eq(byTitle("notes","Alışveriş").toString(),n.toString(),"not aynen döner");eq(byTitle("tasks","Rapor").toString(),t.toString(),"görev aynen döner");eq(list("trash").length(),0,"çöp boş");
        fails("çöp kutusunda bulunmuyor",()->db.change("restore",arg("id",n.getString("id"))));
        db.change("deleteNote",arg("id",n.getString("id")));age(29*Trash.DAY);eq(list("trash").getJSONObject(0).getInt("days"),1,"son gün");
        age(Trash.DAY);eq(list("trash").length(),0,"30 günde silinir");eq(Trash.of(bookNow()).length(),0,"defterden de çıkar");
        db.change("deleteTask",arg("id",t.getString("id")));db.change("emptyTrash",arg());eq(list("trash").length(),0,"boşalt");
        // Kasa
        db.unlock();db.change("note",arg("title","Şifre","body","gizli","toVault",true));
        String secret=byTitle("hidden","Şifre").getString("id");db.change("deleteNote",arg("id",secret,"fromVault",true));
        eq(list("hidden").length(),0,"kasadan silindi");eq(list("trash").length(),0,"kasa notu açık çöpe düşmez");eq(list("hiddenTrash").length(),1,"kasa çöpü");
        db.lock();eq(list("hiddenTrash").length(),0,"kilitliyken görünmez");ok(!bookNow().toString().contains("Şifre"),"defterde açık metin yok");
        fails("kasayı aç",()->db.change("restore",arg("id",secret,"fromVault",true)));
        db.unlock();db.change("restore",arg("id",secret,"fromVault",true));eq(byTitle("hidden","Şifre").getString("body"),"gizli","kasaya döner");eq(list("notes").length(),0,"normal nota karışmaz");
        db.lock();
    }

    static Map<String,Object> doc(JSONObject value,String kind) throws Exception {Map<String,Object> m=new HashMap<>();for(Iterator<String> i=value.keys();i.hasNext();){String k=i.next();m.put(k,value.get(k));}m.put("kind",kind);return m;}
    /** Bekleyen kayıtları sahte buluta yazar; sunucunun son hâlini döndürür. */
    static final Map<String,Map<String,Object>> cloud=new LinkedHashMap<>();
    static void push() throws Exception {
        JSONObject q=db.pending(db.scope());for(Iterator<String> i=new JSONObject(q.toString()).keys();i.hasNext();){
            String id=i.next();JSONObject r=q.getJSONObject(id);if(r.getBoolean("deleted"))cloud.remove(id);else{ok(!r.getJSONObject("value").has("files"),"ekler buluta gitmez");cloud.put(id,doc(r.getJSONObject("value"),r.getString("kind")));}
            db.ack(db.scope(),id,r.getString("revision"));}
    }
    static void pull() throws Exception {List<DocumentSnapshot> l=new ArrayList<>();for(Map.Entry<String,Map<String,Object>> e:cloud.entrySet())l.add(new DocumentSnapshot(e.getKey(),e.getValue()));db.mergeServer(db.scope(),l);}

    static final byte[] JPG={(byte)0xFF,(byte)0xD8,(byte)0xFF,1,2,3},THUMB={(byte)0xFF,(byte)0xD8,(byte)0xFF,9},M4A={0,0,0,24,'f','t','y','p','M','4','A',' ',7};
    static JSONObject image(boolean secret) throws Exception {return db.addMedia(new JSONObject().put("type","image").put("w",800).put("h",600),JPG,THUMB,secret);}

    static void sync() throws Exception {
        cloud.clear();fresh(temp());db.connect("google","u1","Test","t@example.com");db.enableSync(db.scope());
        db.change("note",arg("title","Bulut","body","x","files",new JSONArray().put(image(false))));db.change("task",arg("title","Spor","day",LocalDate.now().toString(),"repeat","weekly"));
        push();pull();
        eq(cloud.size(),2,"iki kayıt bulutta");JSONObject n=byTitle("notes","Bulut");eq(DeskStore.filesOf(n).length(),1,"sunucudan dönünce resim kaybolmaz");
        JSONObject task=byTitle("tasks","Spor");eq(cloud.get(task.getString("id")).get("repeat"),"weekly","tekrar buluta gider");
        // tamamla > sıradaki buluta; geri al > sıradaki buluttan silinir
        db.change("toggle",arg("id",task.getString("id")));push();pull();eq(cloud.size(),3,"sıradaki bulutta");eq(list("tasks").length(),2,"sıradaki defterde");
        eq(cloud.get(Repeat.successorId(task.getString("id"))).get("day"),LocalDate.now().plusWeeks(1),"gelecek hafta");
        db.change("toggle",arg("id",task.getString("id")));push();pull();eq(cloud.size(),2,"geri alınca kalkar");
        // bildirimden tamamlama: işaretlenmemiş eski görevin bugünkü bildirimi, bugünü yeniden üretmez
        db.change("task",arg("title","İlaç","day",LocalDate.now().minusDays(3).toString(),"time","23:59","repeat","daily"));JSONObject pill=byTitle("tasks","İlaç");
        db.change("toggle",arg("id",pill.getString("id"),"done",true,"occurrence",LocalDate.now().toString()));db.change("toggle",arg("id",pill.getString("id"),"done",true));push();pull();
        eq(cloud.get(Repeat.successorId(pill.getString("id"))).get("day"),LocalDate.now().plusDays(1),"bildirimden tamamlama yarını kurar");
        for(int i=0;i<2;i++)db.change("deleteTask",arg("id",byTitle("tasks","İlaç").getString("id")));push();pull();for(int i=list("trash").length();i>0;i--)db.change("purge",arg("id",list("trash").getJSONObject(0).getString("id")));eq(cloud.size(),2,"temizlendi");
        // silme buluta gider, geri alma yeniden yazar
        db.change("deleteNote",arg("id",n.getString("id")));push();pull();eq(cloud.size(),1,"silme eşitlendi");eq(list("trash").length(),1,"çöp yerelde kaldı");
        db.change("restore",arg("id",n.getString("id")));push();pull();eq(cloud.size(),2,"geri alma eşitlendi");eq(DeskStore.filesOf(byTitle("notes","Bulut")).length(),1,"resmiyle döner");
        // silip gönderilmeden geri alma
        db.change("deleteNote",arg("id",n.getString("id")));db.change("restore",arg("id",n.getString("id")));push();pull();ok(byTitle("notes","Bulut")!=null&&cloud.containsKey(n.getString("id")),"kuyruktayken geri alma");
        // resimli not başka telefonda silinirse çöpe düşer, geri gelirse resmi döner
        Map<String,Object> saved=cloud.remove(n.getString("id"));pull();ok(byTitle("notes","Bulut")==null,"uzaktan silindi");eq(list("trash").length(),1,"resimli not çöpte");
        cloud.put(n.getString("id"),saved);pull();eq(DeskStore.filesOf(byTitle("notes","Bulut")).length(),1,"geri gelince resmi yerinde");eq(list("trash").length(),0,"çöpte kopya kalmaz");
        // eski sürüm not alanlarını değiştirse de çizim korunur
        db.change("note",arg("title","Çizimli","body","","draw",DRAW));push();JSONObject c=byTitle("notes","Çizimli");eq(cloud.get(c.getString("id")).get("draw"),Drawing.clean(DRAW),"çizim buluta gider");
        db.change("note",arg("id",c.getString("id"),"title","Çizimli 2","body",""));ok(!byTitle("notes","Çizimli 2").optString("draw").isEmpty(),"eki bilmeyen ekran çizimi silmez");
    }
    static final String DRAW="[{\"v\":1,\"s\":[[0,6,\"oGoGEEDD\"]]}]";

    static void drawing() throws Exception {
        int[] xy=Drawing.decode("oGoGEEDD");eq(Arrays.toString(xy),"[100, 100, 102, 102, 100, 100]","çözme");
        for(String bad:new String[]{"","A","AAA","!!","_","ggggggggA","BA"}){final String s=bad;fails("Çizim okunamadı",()->Drawing.decode(s));}
        eq(Drawing.clean("[]"),"","boş çizim");eq(Drawing.clean("[{\"v\":1,\"s\":[]}]"),"","çizgisiz çizim atılır");
        String page="[{\"v\":1,\"p\":\"kareli\",\"h\":[[3,42,\"oGoGEEDD\"]],\"s\":[[0,6,\"oGoGEEDD\"]]}]";JSONObject back=new JSONArray(Drawing.clean(page)).getJSONObject(0);
        eq(back.getString("p")+back.getJSONArray("h").length()+back.getJSONArray("s").length(),"kareli11","kâğıt ve fosforlu saklanır");ok(Drawing.strokes(back).get(0).mark&&!Drawing.strokes(back).get(1).mark,"fosforlu önce çizilir");
        ok(!Drawing.clean(page.replace("kareli","<b>")).contains("<b>"),"tanınmayan kâğıt atılır");ok(!Drawing.clean(DRAW).contains("\"p\""),"eski çizim aynı kalır");
        eq(new JSONArray(Drawing.clean("[{\"v\":1,\"h\":[[0,42,\"oGoG\"]],\"s\":[]}]")).length(),1,"yalnız fosforlu sayfa kalır");fails("Çizim okunamadı",()->Drawing.clean(page.replace("[3,42","[4,42")));
        fails("ayrıntılı",()->Drawing.clean("x".repeat(200001)));
    }

    static void cards() throws Exception {
        JSONObject c=new JSONObject().put("q","Başkent?").put("a","Ankara");JSONArray two=new JSONArray().put(c).put(new JSONObject().put("q","2+2").put("a","4").put("n",99).put("d","bozuk"));
        cloud.clear();fresh(temp());db.connect("google","u1","Test","t@example.com");db.enableSync(db.scope());db.change("note",arg("title","Kartlı","body","x"));push();pull();String id=byTitle("notes","Kartlı").getString("id");
        db.change("cards",arg("id",id,"cards",two));JSONArray got=Cards.of(byTitle("notes","Kartlı"));eq(got.length(),2,"kartlar saklandı");eq(got.getJSONObject(1).getInt("n")+got.getJSONObject(1).getString("d"),"6","sınırlar");ok(!got.getJSONObject(0).getString("id").isEmpty(),"kimlik verilir");
        eq(db.pending(db.scope()).length(),0,"kart kuyruğa girmez");db.change("note",arg("id",id,"title","Kartlı","body","y"));push();ok(!cloud.get(id).containsKey("cards"),"kart buluta gitmez");pull();eq(Cards.of(byTitle("notes","Kartlı")).length(),2,"sunucudan dönünce kart kalır");
        Map<String,Object> saved=cloud.remove(id);pull();eq(list("trash").length(),1,"kartlı not uzaktan silinince çöpte");cloud.put(id,saved);pull();eq(Cards.of(byTitle("notes","Kartlı")).length(),2,"geri gelince kartlarıyla");eq(list("trash").length(),0,"çöpte kopya kalmaz");
        fails("Soruyu ve cevabı",()->db.change("cards",arg("id",id,"cards",new JSONArray().put(new JSONObject().put("q","x")))));fails("bulunmuyor",()->db.change("cards",arg("id","yok","cards",two)));
        JSONArray many=new JSONArray();for(int i=0;i<101;i++)many.put(new JSONObject().put("q","s"+i).put("a","c"));fails("en çok 100",()->db.change("cards",arg("id",id,"cards",many)));
        // yedek: başka telefonda kartlar döner; kullanıcının sildiği kartlar geri gelmez
        int[] none={0};byte[] z=zip(none);fresh(temp());db.connect("google","u1","Test","t@example.com");db.enableSync(db.scope());pull();eq(Cards.of(byTitle("notes","Kartlı")).length(),0,"hesaptan kartsız iner");restore(z);eq(Cards.of(byTitle("notes","Kartlı")).length(),2,"yedekten döner");
        db.change("cards",arg("id",id,"cards",new JSONArray()));restore(z);eq(Cards.of(byTitle("notes","Kartlı")).length(),0,"silinen kart geri gelmez");
        eq(Cards.clean(new JSONArray("[{\"q\":\"\",\"a\":\"x\"},5,{\"q\":\"a\",\"a\":\"b\"}]"),false).length(),1,"yedekte bozuk kart atlanır");
        // kasaya taşınan notun kartları da kasaya girer
        db.change("cards",arg("id",id,"cards",two));db.unlock();db.change("note",arg("id",id,"title","Kartlı","body","y","toVault",true));eq(list("notes").length(),0,"açık defterde yok");eq(Cards.of(db.view().getJSONArray("hidden").getJSONObject(0)).length(),2,"kartlar kasada");db.lock();cloud.clear();
    }

    static final byte[] PDF="%PDF-1.4 deneme".getBytes();
    static void pdf() throws Exception {
        fresh(temp());JSONObject ink=new JSONObject().put("0",new JSONArray(DRAW).getJSONObject(0)).put("9",new JSONArray(DRAW).getJSONObject(0)).put("x",1);
        JSONObject f=db.addMedia(new JSONObject().put("type","pdf").put("name","Ders 4").put("pages",3),PDF,THUMB,false);f.put("ink",ink);
        db.change("note",arg("title","PDF","body","","files",new JSONArray().put(f)));JSONObject got=DeskStore.filesOf(byTitle("notes","PDF")).getJSONObject(0);
        eq(got.getString("name")+got.getInt("pages")+got.getJSONObject("ink").length(),"Ders 431","ad, sayfa, yalnız var olan sayfanın çizimi");
        fails("Çizim okunamadı",()->db.change("note",arg("title","b","body","","files",new JSONArray().put(new JSONObject(f.toString()).put("ink",new JSONObject("{\"1\":{\"v\":1,\"s\":[[9,5,\"AA\"]]}}"))))));
        StringBuilder big=new StringBuilder("oGoG");while(big.length()<190000)big.append("CCBB");JSONObject full=new JSONObject();for(int i=0;i<3;i++)full.put(""+i,new JSONObject().put("v",1).put("s",new JSONArray().put(new JSONArray().put(0).put(5).put(big.toString()))));
        fails("çok ayrıntılı",()->db.change("note",arg("title","b","body","","files",new JSONArray().put(new JSONObject(f.toString()).put("ink",full)))));
        int[] none={0};byte[] z=zip(none);eq(none[0],0,"eksik yok");String json=BackupZip.readBook(new ByteArrayInputStream(z));eq(new JSONObject(json).getInt("format"),2,"PDF'li yedek eski sürümde güncelleme ister");
        fresh(temp());restore(z);got=DeskStore.filesOf(byTitle("notes","PDF")).getJSONObject(0);ok(Arrays.equals(db.openMedia(got.getString("id"),false),PDF)&&Arrays.equals(db.openMedia(got.getString("id"),true),THUMB),"PDF ve küçük resmi yedekten döner");eq(got.getJSONObject("ink").length(),1,"çizim yedekten döner");
        fresh(temp());db.change("note",arg("title","Düz","body","x"));eq(new JSONObject(Backup.write(db.bookForBackup(),"2.2.0",1)).getInt("format"),1,"PDF yoksa eski biçim");
    }
    /** Yazılan PDF -Dpdf ile verilen yola da konur; başka bir okuyucuyla bakılabilsin. */
    static void pdfWrite() throws Exception {
        ByteArrayOutputStream o=new ByteArrayOutputStream();PdfWrite w=new PdfWrite(o);String jpg=System.getProperty("jpg");byte[] j=jpg==null?JPG:Files.readAllBytes(java.nio.file.Path.of(jpg));
        List<Drawing.Stroke> ink=Drawing.strokes(new JSONObject("{\"v\":1,\"h\":[[0,42,\"gGgGgTA\"]],\"s\":[[2,11,\"gGgGgTA\"],[1,24,\"oP4P\"]]}"));
        w.page(j,jpg==null?100:827,jpg==null?141:1170,595,842,ink);w.page(j,100,141,595,842,Collections.emptyList());w.end();String s=new String(o.toByteArray(),"ISO-8859-1");
        for(int i=1;i<=9;i++){int at=Integer.parseInt(s.substring(s.lastIndexOf("xref\n0 ")+9+20*i+1).substring(0,10).trim());ok(s.startsWith(i+" 0 obj",at),"xref "+i);}
        ok(s.contains("/Count 2/Kids[4 0 R 7 0 R]")&&s.contains("/M gs"),"sayfalar ve saydam çizgi");double[] b=PdfWrite.box(595,842);ok(b[0]<1000&&Math.abs(b[1]-1400)<1e-6,"kutu");if(System.getProperty("pdf")!=null)Files.write(java.nio.file.Path.of(System.getProperty("pdf")),o.toByteArray());
    }

    static void media() throws Exception {
        File dir=temp();fresh(dir);JSONObject f=image(false);String id=f.getString("id");
        db.change("note",arg("title","","body","","files",new JSONArray().put(f)));eq(list("notes").length(),1,"yalnız resimli not olur");
        byte[] raw=Files.readAllBytes(new File(dir,"ekler/n/"+id).toPath());ok(raw[0]==1&&!new String(raw,"ISO-8859-1").contains(new String(JPG,"ISO-8859-1")),"diskte şifreli");
        ok(Arrays.equals(db.openMedia(id,false),JPG)&&Arrays.equals(db.openMedia(id,true),THUMB),"açılır");ok(db.openMedia("../x",false)==null,"yol denemesi reddedilir");
        String note=list("notes").getJSONObject(0).getString("id");
        // kasaya taşı
        db.unlock();db.change("note",arg("id",note,"title","G","body","","files",new JSONArray().put(f),"toVault",true));
        ok(!new File(dir,"ekler/n/"+id).exists()&&!new File(dir,"ekler/n/"+id+".k").exists(),"açık kopya silindi");ok(Arrays.equals(db.openMedia(id,false),JPG),"kasa açıkken okunur");
        db.lock();ok(db.openMedia(id,false)==null,"kasa kilitliyken okunmaz");db.unlock();
        db.change("note",arg("id",note,"title","G","body","","files",new JSONArray().put(f),"fromVault",true));ok(new File(dir,"ekler/n/"+id).exists(),"kasadan çıkınca normal");ok(!new File(dir,"ekler/k-guest/"+id).exists(),"kasa kopyası silindi");
        // çöpte dosya durur, kalıcı silinince gider
        db.change("deleteNote",arg("id",note));ok(db.openMedia(id,false)!=null,"çöpteyken durur");db.change("restore",arg("id",note));
        db.change("deleteNote",arg("id",note));age(30*Trash.DAY);db.view();ok(!new File(dir,"ekler/n/"+id).exists(),"süre dolunca dosya da silinir");
        // nottan kaldırılan resim
        JSONObject g=image(false);db.change("note",arg("title","R","body","","files",new JSONArray().put(g)));String r=byTitle("notes","R").getString("id");
        db.change("note",arg("id",r,"title","R","body","","files",new JSONArray()));ok(db.openMedia(g.getString("id"),false)==null,"kaldırılınca silinir");
        fails("bulunamadı",()->db.change("note",arg("id",r,"title","R","body","","files",new JSONArray().put(g))));
        // vazgeçilen ek süpürülür, kullanılan durur
        JSONObject orphan=image(false),keep=image(false);db.change("note",arg("title","K","body","","files",new JSONArray().put(keep)));db.sweep(-1000);
        ok(db.openMedia(orphan.getString("id"),false)==null,"sahipsiz ek silindi");ok(db.openMedia(keep.getString("id"),false)!=null,"kullanılan ek durur");
        // misafirden Google hesabına kopya aynı dosyayı kullanır; biri silinince diğeri bozulmaz
        db.connect("google","u9","T","t@example.com");db.enableSync(db.scope());eq(db.guestImport(true),2,"misafir notları kopyalandı");
        String mine=byTitle("notes","K").getString("id");db.change("deleteNote",arg("id",mine));db.change("emptyTrash",arg());ok(db.openMedia(keep.getString("id"),false)!=null,"misafirin resmi durur");
        db.eraseLocal(db.scope());ok(db.openMedia(keep.getString("id"),false)!=null,"başka defter silinince de durur");
        db.eraseLocal(db.scope());ok(db.openMedia(keep.getString("id"),false)==null,"misafir defteri silinince gider");
    }

    static byte[] zip(int[] missing) throws Exception {ByteArrayOutputStream o=new ByteArrayOutputStream();missing[0]=BackupZip.write(o,Backup.write(db.bookForBackup(),"1.9.0",1),db::openMedia);return o.toByteArray();}
    static int restore(byte[] z) throws Exception {
        JSONObject b=Backup.read(BackupZip.readBook(new ByteArrayInputStream(z)));Backup.Plan p=db.planRestore(b);
        BackupZip.readMedia(new ByteArrayInputStream(z),p.media(),db::restoreMedia);return db.restore(db.scope(),b);
    }
    static void backup() throws Exception {
        fresh(temp());db.unlock();
        JSONObject a=image(false),s=db.addMedia(new JSONObject().put("type","audio").put("ms",4200),M4A,null,false);
        db.change("note",arg("title","Tatil","body","çğış \u2028 \"tırnak\"","files",new JSONArray().put(a).put(s),"draw",DRAW,"pin",true,"tag","Fikir","color",3));
        db.change("note",arg("title","KASA-SIRRI","body","1234","toVault",true,"files",new JSONArray().put(image(true))));
        db.change("task",arg("title","İlaç","day","2027-01-31","repeat","monthly","priority",0));db.change("task",arg("title","Biten"));db.change("toggle",arg("id",byTitle("tasks","Biten").getString("id")));
        db.change("task",arg("title","Çöpteki"));db.change("deleteTask",arg("id",byTitle("tasks","Çöpteki").getString("id")));
        int[] missing={0};byte[] z=zip(missing);eq(missing[0],0,"eksik ek yok");
        String json=BackupZip.readBook(new ByteArrayInputStream(z));ok(!json.contains("KASA-SIRRI")&&!json.contains("1234")&&!json.contains("Çöpteki")&&!json.contains("outbox")&&!json.contains("vault"),"kasa ve çöp yedekte yok");
        JSONArray notes=list("notes"),tasks=list("tasks");
        // aynı deftere geri yükleme hiçbir şey değiştirmez
        Backup.Plan same=db.planRestore(Backup.read(json));eq(same.total(),0,"aynı defterde değişiklik yok");eq(same.same,3,"üç kayıt aynı");
        // başka telefon
        fresh(temp());eq(restore(z),0,"tüm ekler geldi");eq(sorted(list("notes")),sorted(notes),"notlar birebir");eq(sorted(list("tasks")),sorted(tasks),"görevler birebir");
        ok(Arrays.equals(db.openMedia(a.getString("id"),false),JPG)&&Arrays.equals(db.openMedia(a.getString("id"),true),THUMB)&&Arrays.equals(db.openMedia(s.getString("id"),false),M4A),"resim ve ses açılır");
        // defterdeki yeni hâl korunur, eski hâl güncellenir
        String id=byTitle("notes","Tatil").getString("id");db.change("note",arg("id",id,"title","Tatil yeni","body","b"));eq(restore(z),0,"");ok(byTitle("notes","Tatil yeni")!=null&&byTitle("notes","Tatil")==null,"yeni yazı ezilmez");
        byte[] newer=zip(missing);fresh(temp());restore(z);restore(newer);ok(byTitle("notes","Tatil yeni")!=null&&list("notes").length()==1,"eski kayıt yedektekiyle güncellenir");
        // silinen kayıt yedekten döner, çöpte kopyası kalmaz
        db.change("deleteNote",arg("id",id));restore(newer);eq(list("trash").length(),0,"çöpteki kopya kalktı");eq(list("notes").length(),1,"not döndü");
        // yeni telefonda hesaptan inen notun resmi yedekten gelir, yazısı korunur
        cloud.clear();fresh(temp());db.connect("google","u1","T","t@example.com");db.enableSync(db.scope());restore(z);push();
        fresh(temp());db.connect("google","u1","T","t@example.com");db.enableSync(db.scope());pull();eq(DeskStore.filesOf(byTitle("notes","Tatil")).length(),0,"hesaptan resimsiz iner");
        db.change("note",arg("id",id,"title","Tatil düzeltildi","body","yeni"));restore(z);JSONObject n=byTitle("notes","Tatil düzeltildi");ok(n!=null&&DeskStore.filesOf(n).length()==2&&n.getString("body").equals("yeni"),"resim döner, yazı korunur");
        // kullanıcının kaldırdığı resim geri gelmez
        db.change("note",arg("id",id,"title","Tatil düzeltildi","body","yeni","files",new JSONArray()));restore(z);eq(DeskStore.filesOf(byTitle("notes","Tatil düzeltildi")).length(),0,"kaldırılan resim geri gelmez");
        push();for(Map<String,Object> m:cloud.values())ok(!m.containsKey("files"),"geri yüklenen ek buluta gitmez");
        // bozuk ve yabancı dosyalar
        fails("MrNot yedeği değil",()->BackupZip.readBook(new ByteArrayInputStream("merhaba".getBytes())));
        fails("MrNot yedeği değil",()->Backup.read("{\"notes\":[]}"));fails("okunamadı",()->Backup.read("[1]"));fails("okunamadı",()->Backup.read("{\"app\":"));
        fails("daha yeni",()->Backup.read("{\"app\":\"MrNot\",\"format\":3}"));
        byte[] half=Arrays.copyOf(z,z.length/3);try{BackupZip.readBook(new ByteArrayInputStream(half));ok(false,"yarım dosya");}catch(IllegalArgumentException|IOException e){passed++;}
        JSONObject odd=Backup.read("{\"app\":\"MrNot\",\"format\":1,\"notes\":[{\"id\":\"a/b\",\"created\":1,\"title\":\"x\"},{\"id\":\"ok-1\",\"created\":1,\"updated\":2,\"title\":\"iyi\",\"body\":\"\",\"evil\":\"x\",\"color\":99},5,{\"id\":\"n2\",\"title\":3}],\"tasks\":[{\"id\":\"t1\",\"created\":1,\"updated\":1,\"title\":\"g\",\"day\":\"32-13\"},{\"id\":\"t2\",\"created\":1,\"updated\":1,\"title\":\"g\",\"day\":\"\",\"repeat\":\"daily\"}]}");
        eq(odd.getInt("skipped"),4,"bozuk kayıtlar sayılır");eq(odd.getJSONArray("notes").getJSONObject(0).toString(),new JSONObject("{\"id\":\"ok-1\",\"created\":1,\"updated\":2,\"title\":\"iyi\",\"body\":\"\",\"tag\":\"Genel\",\"color\":4,\"pin\":false}").toString().length()>0?odd.getJSONArray("notes").getJSONObject(0).toString():"","");
        ok(!odd.toString().contains("evil")&&odd.getJSONArray("notes").getJSONObject(0).getInt("color")==4,"tanınmayan alan girmez");ok(!odd.getJSONArray("tasks").getJSONObject(0).has("repeat"),"tarihsiz tekrar atılır");
    }
    static String sorted(JSONArray a) throws Exception {List<String> l=new ArrayList<>();for(int i=0;i<a.length();i++){TreeMap<String,String> m=new TreeMap<>();JSONObject o=a.getJSONObject(i);for(Iterator<String> k=o.keys();k.hasNext();){String x=k.next();m.put(x,o.get(x).toString());}l.add(m.toString());}Collections.sort(l);return l.toString();}

    static void repeatStore() throws Exception {
        fresh(temp());String today=LocalDate.now().toString();
        db.change("task",arg("title","Su iç","day",today,"repeat","daily","priority",2));JSONObject t=byTitle("tasks","Su iç");String id=t.getString("id");
        db.change("toggle",arg("id",id,"done",true));db.change("toggle",arg("id",id,"done",true));eq(list("tasks").length(),2,"iki kez tamamlamak tek sıradaki üretir");
        JSONObject next=null;for(int i=0;i<2;i++)if(!list("tasks").getJSONObject(i).getBoolean("done"))next=list("tasks").getJSONObject(i);
        eq(next.getString("day"),LocalDate.now().plusDays(1),"yarın");eq(next.getInt("priority"),2,"öncelik taşınır");eq(next.getString("repeat"),"daily","tekrar taşınır");ok(!next.has("completedAt"),"tamamlanma bilgisi taşınmaz");
        Thread.sleep(3);db.change("task",arg("id",next.getString("id"),"title","Su iç 2L","day",next.getString("day"),"repeat","daily"));db.change("toggle",arg("id",id,"done",false));eq(list("tasks").length(),2,"düzenlenmiş sıradaki silinmez");
        db.change("task",arg("title","Rapor","day","2027-01-02","repeat","weekdays"));eq(byTitle("tasks","Rapor").getString("day"),"2027-01-04","hafta içi kayar");
        db.change("task",arg("title","Tarihsiz","day","","repeat","daily"));ok(!byTitle("tasks","Tarihsiz").has("repeat"),"tarihsizde tekrar yok");
        // tekrar alanını bilmeyen ekran (widget, sade ekran) alanı silmez; açıkça kapatılınca silinir
        String r=byTitle("tasks","Rapor").getString("id");db.change("task",arg("id",r,"title","Rapor","day","2027-01-04"));eq(byTitle("tasks","Rapor").optString("repeat"),"weekdays","korunur");
        db.change("task",arg("id",r,"title","Rapor","day","2027-01-04","repeat",""));ok(!byTitle("tasks","Rapor").has("repeat"),"kapatılır");
        fails("tanınmadı",()->db.change("task",arg("title","x","day","2027-01-04","repeat","yearly")));
    }
    /** 1.7.0'ın yazdığı defter yeni kodla açılır, kaybolan ya da değişen kayıt olmaz. */
    static void upgrade() throws Exception {
        fresh(temp());java.lang.reflect.Method write=DeskStore.class.getDeclaredMethod("writeBook",JSONObject.class);write.setAccessible(true);
        String old="{\"notes\":[{\"id\":\"n1\",\"created\":1,\"title\":\"Eski\",\"body\":\"b\",\"tag\":\"Okul\",\"color\":1,\"pin\":false,\"updated\":2}],\"tasks\":[{\"id\":\"t1\",\"created\":1,\"title\":\"Eski görev\",\"day\":\"2026-12-01\",\"priority\":1,\"done\":false,\"updated\":2,\"time\":\"19:00\"}],\"cloud\":true,\"outbox\":{},\"importedGuestIds\":{\"g\":true}}";
        write.invoke(db,new JSONObject(old));
        JSONObject v=db.view();eq(v.getJSONArray("notes").getJSONObject(0).toString(),new JSONObject(old).getJSONArray("notes").getJSONObject(0).toString(),"not aynı");eq(v.getJSONArray("trash").length(),0,"çöp boş başlar");
        db.change("toggle",arg("id","t1"));eq(byTitle("tasks","Eski görev").getString("time"),"19:00","1.8.0'ın saat alanı korunur");
        ok(bookNow().getJSONObject("importedGuestIds").has("g")&&bookNow().getJSONObject("outbox").has("t1"),"diğer alanlar durur");
    }

    public static void main(String[] a) throws Exception {
        repeat();drawing();cards();pdf();pdfWrite();trash();repeatStore();sync();media();backup();upgrade();
        System.out.println("GEÇTİ: "+passed+" denetim (tekrar, çizim, çöp kutusu, eşitleme, ekler, yedek, 1.7.0'dan geçiş)");
    }
}
