package app.katman.notes;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class DeskStore {
    private static DeskStore instance;
    static final String GUEST="Misafir"; /*kimlik*/ // saklanan ad; ekranda çevrilir
    private final SharedPreferences prefs;
    private final Media media;
    private byte[] vaultKey;
    private String openScope;
    static synchronized DeskStore get(Context c) {
        if (instance == null) instance = new DeskStore(c.getApplicationContext());
        return instance;
    }
    private DeskStore(Context c) { prefs=c.getSharedPreferences("katman.v1",Context.MODE_PRIVATE); media=new Media(c.getFilesDir()); }
    synchronized String scope() { return prefs.getString("session","guest"); }
    synchronized String client() { return Cloud.instance.getString(R.string.default_web_client_id); }
    synchronized boolean opened() { return vaultKey!=null && scope().equals(openScope); }
    synchronized void lock() {
        if (vaultKey!=null) Arrays.fill(vaultKey,(byte)0);
        vaultKey=null; openScope=null;
    }
    private static void save(SharedPreferences.Editor edit) {
        if (!edit.commit()) throw new IllegalStateException(Dil.t("Kayıt için yeterli alan bulunamadı."));
    }
    static String hash(String value) throws Exception {
        return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP|Base64.NO_PADDING|Base64.URL_SAFE);
    }
    private static SecretKey systemKey(String alias,boolean auth) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(alias)) return (SecretKey)store.getKey(alias,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        KeyGenParameterSpec.Builder spec=new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE);
        if (auth) {
            spec.setUserAuthenticationRequired(true);
            if (Build.VERSION.SDK_INT>=30) spec.setUserAuthenticationParameters(90,KeyProperties.AUTH_BIOMETRIC_STRONG|KeyProperties.AUTH_DEVICE_CREDENTIAL);
            else spec.setUserAuthenticationValidityDurationSeconds(90);
        }
        generator.init(spec.build()); return generator.generateKey();
    }
    private static String seal(SecretKey key,byte[] plain,String aad) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key);
        c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(c.doFinal(plain),Base64.NO_WRAP);
    }
    private static byte[] unseal(SecretKey key,String box,String aad) throws Exception {
        String[] parts=box.split("\\.",2);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        c.updateAAD(aad.getBytes(StandardCharsets.UTF_8)); return c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP));
    }
    synchronized void prepareVault() throws Exception { systemKey("katman.vault.wrap.v1",true); }
    synchronized void unlock() throws Exception {
        lock();
        String id=scope(), aad="vaultkey."+id, wrapped=prefs.getString(aad,null);
        SecretKey system=systemKey("katman.vault.wrap.v1",true);
        if (wrapped==null) {
            byte[] fresh=new byte[32]; new SecureRandom().nextBytes(fresh);
            try { save(prefs.edit().putString(aad,seal(system,fresh,aad))); vaultKey=fresh.clone(); }
            finally { Arrays.fill(fresh,(byte)0); }
        } else vaultKey=unseal(system,wrapped,aad);
        openScope=id;
    }
    private SecretKey contentKey() {
        if (!opened()) throw new IllegalStateException(Dil.t("İşlem için kasayı aç."));
        return new SecretKeySpec(vaultKey,"AES");
    }
    private JSONObject book() throws Exception {
        String aad="book."+scope(), box=prefs.getString(aad,null);
        if (box==null) return new JSONObject().put("notes",new JSONArray()).put("tasks",new JSONArray());
        return new JSONObject(new String(unseal(systemKey("katman.book.v1",false),box,aad),StandardCharsets.UTF_8));
    }
    private JSONObject queue(JSONObject b) throws Exception {
        if(!b.has("outbox"))b.put("outbox",new JSONObject());
        return b.getJSONObject("outbox");
    }
    private void enqueue(JSONObject b,String kind,JSONObject item,boolean deleted)throws Exception{
        JSONObject row=new JSONObject().put("kind",kind).put("revision",UUID.randomUUID().toString()).put("deleted",deleted);
        if(!deleted){JSONObject value=new JSONObject(item.toString());value.remove("files");value.remove("cards");row.put("value",value);}
        queue(b).put(item.getString("id"),row);
    }
    synchronized void enableSync(String scope)throws Exception{
        if(!scope.equals(scope()))return;
        JSONObject b=book();if(b.optBoolean("cloud"))return;
        for(String kind:new String[]{"notes","tasks"}){JSONArray items=b.getJSONArray(kind);for(int i=0;i<items.length();i++)enqueue(b,kind,items.getJSONObject(i),false);}
        b.put("cloud",true);writeBook(b);
    }
    synchronized int guestImport(boolean confirmed) throws Exception {
        if (!"google".equals(prefs.getString("kind","guest"))) return 0;
        String encrypted=prefs.getString("book.guest",null);
        if (encrypted==null) return 0;
        JSONObject guest=new JSONObject(new String(unseal(systemKey("katman.book.v1",false),encrypted,"book.guest"),StandardCharsets.UTF_8));
        JSONObject target=book(), imported=target.optJSONObject("importedGuestIds");
        if (imported==null) imported=new JSONObject();
        int count=0;
        for (String kind:new String[]{"notes","tasks"}) {
            JSONArray source=guest.getJSONArray(kind), dest=target.getJSONArray(kind);
            for(int i=0;i<source.length();i++) {
                JSONObject item=source.getJSONObject(i);String id=item.getString("id");
                if(imported.has(id)) continue;
                count++;
                if(confirmed) {
                    if(find(dest,id)<0){dest.put(item);enqueue(target,kind,item,false);}
                    imported.put(id,true);
                }
            }
        }
        if(confirmed && count>0){target.put("importedGuestIds",imported);writeBook(target);Cloud.changed();}
        return count;
    }
    synchronized JSONObject pending(String scope)throws Exception{return scope.equals(scope())?queue(book()):new JSONObject();}
    synchronized void ack(String scope,String id,String rev)throws Exception{
        if(!scope.equals(scope()))return;JSONObject b=book(),q=queue(b),r=q.optJSONObject(id);
        if(r!=null&&rev.equals(r.optString("revision"))){q.remove(id);writeBook(b);}
    }
    synchronized void mergeServer(String scope,java.util.List<com.google.firebase.firestore.DocumentSnapshot> docs)throws Exception{
        if(!scope.equals(scope()))return;JSONObject b=book(),q=queue(b);
        for(String kind:new String[]{"notes","tasks"}){
            JSONArray local=b.getJSONArray(kind),merged=new JSONArray();
            for(int i=0;i<local.length();i++){JSONObject obj=local.getJSONObject(i);if(q.has(obj.getString("id")))merged.put(obj);}
            for(com.google.firebase.firestore.DocumentSnapshot doc:docs){
                if(!kind.equals(doc.getString("kind"))||q.has(doc.getId()))continue;
                JSONObject item=new JSONObject(doc.getData());item.remove("kind");item.put("id",doc.getId());
                int at=find(local,doc.getId());item.remove("cards");if(at>=0)for(String own:new String[]{"files","cards"})if(local.getJSONObject(at).has(own))item.put(own,local.getJSONObject(at).get(own));
                // Not başka telefonda geri alındıysa bu telefondaki resimleri de çöp kutusundan nota döner.
                int bin=at<0?Trash.find(Trash.of(b),doc.getId()):-1;
                if(bin>=0){JSONObject old=Trash.of(b).getJSONObject(bin).getJSONObject("item");if(filesOf(old).length()>0)item.put("files",filesOf(old));if(Cards.of(old).length()>0)item.put("cards",Cards.of(old));if(item.has("files")||item.has("cards"))Trash.take(Trash.of(b),doc.getId());}
                merged.put(item);
            }
            // Ekleri ya da kartları yalnızca bu telefonda duran not başka bir telefonda silindiyse bunlar kaybolmasın.
            for(int i=0;i<local.length();i++){JSONObject old=local.getJSONObject(i);if(filesOf(old).length()+Cards.of(old).length()>0&&find(merged,old.getString("id"))<0)Trash.add(Trash.of(b),kind,old,System.currentTimeMillis());}
            b.put(kind,merged);
        }
        writeBook(b);
    }
    private void writeBook(JSONObject book) throws Exception {
        String aad="book."+scope(); save(prefs.edit().putString(aad,seal(systemKey("katman.book.v1",false),book.toString().getBytes(StandardCharsets.UTF_8),aad)));
    }
    private JSONArray hidden(JSONObject b) throws Exception {
        SecretKey k=contentKey();
        return b.has("vault")?new JSONArray(new String(unseal(k,b.getString("vault"),"notes."+scope()),StandardCharsets.UTF_8)):new JSONArray();
    }
    synchronized JSONObject publicView() throws Exception {
        JSONObject b=book();
        return new JSONObject().put("notes",b.getJSONArray("notes")).put("tasks",b.getJSONArray("tasks")).put("scope",scope());
    }
    synchronized JSONObject view() throws Exception {
        JSONObject b=book();long now=System.currentTimeMillis();
        if(expire(b,now))writeBook(b);
        return new JSONObject().put("notes",b.getJSONArray("notes")).put("tasks",b.getJSONArray("tasks"))
                .put("trash",Trash.list(Trash.of(b),now)).put("hiddenTrash",opened()?Trash.list(hiddenTrash(b),now):new JSONArray()).put("lastBackup",b.optLong("lastBackup"))
                .put("hidden",opened()?hidden(b):new JSONArray()).put("open",opened()).put("scope",scope())
                .put("profile",prefs.getString("name",GUEST)).put("kind",prefs.getString("kind","guest"))
                .put("sync",Cloud.instance.status).put("email",prefs.getString("email","")).put("motion",prefs.getBoolean("motion",true));
    }
    synchronized void connect(String type,String id,String name,String email) throws Exception {
        lock(); save(prefs.edit().putString("session",id.equals("guest")?id:hash(type+":"+id)).putString("name",name).putString("email",email).putString("kind",type));
    }
    synchronized void eraseLocal(String scope) throws Exception {
        if(!scope.equals(scope())) return;
        lock();
        save(prefs.edit().remove("book."+scope).remove("vaultkey."+scope).remove("stash")
                .putString("session","guest").putString("name",GUEST).putString("email","").putString("kind","guest"));
        media.dropVault(scope);sweep(0);
    }
    static int find(JSONArray items,String id) throws Exception {
        for(int i=0;i<items.length();i++) if(id.equals(items.getJSONObject(i).getString("id"))) return i;
        return -1;
    }
    private static String limited(JSONObject a,String name,int max) {
        String v=a.optString(name,"").trim();
        if(v.length()>max) throw new IllegalArgumentException(Dil.t("Metin izin verilen uzunluğu aşıyor."));
        return v;
    }
    synchronized void change(String op,JSONObject a) throws Exception {
        if(!scope().equals(a.optString("scope"))) throw new IllegalStateException(Dil.t("Defter değişti. İşlemi yeniden aç."));
        if(op.equals("motion")) { save(prefs.edit().putBoolean("motion",a.getBoolean("enabled"))); return; }
        JSONObject b=book();long now=System.currentTimeMillis();expire(b,now);
        if(op.equals("restore")||op.equals("purge")||op.equals("emptyTrash")){trash(op,a,b);return;}
        if(op.equals("cards")){
            // Kart çalışmak notu değiştirmiş sayılmaz: gün damgası ve hesap kuyruğu aynı kalır.
            JSONArray all=b.getJSONArray("notes");int at=find(all,a.optString("id"));if(at<0)throw new IllegalArgumentException(Dil.t("Bu kayıt artık defterde bulunmuyor."));
            JSONObject note=all.getJSONObject(at);JSONArray cards=Cards.clean(a.getJSONArray("cards"),true);
            if(cards.length()>0||note.has("cards"))note.put("cards",cards);writeBook(b);return;
        }
        boolean task=op.equals("task")||op.equals("toggle")||op.equals("deleteTask");
        boolean fromVault=!task&&a.optBoolean("fromVault"),toVault=!task&&a.optBoolean("toVault");
        JSONArray vault=(fromVault||toVault)?hidden(b):null;
        JSONArray notes=b.getJSONArray("notes"),tasks=b.getJSONArray("tasks"),from=task?tasks:(fromVault?vault:notes);
        String id=a.optString("id",""); int i=find(from,id);
        if(!id.isEmpty()&&i==-1) throw new IllegalArgumentException(Dil.t("Bu kayıt artık defterde bulunmuyor."));
        JSONObject item=i==-1?new JSONObject().put("id",UUID.randomUUID().toString()).put("created",now):from.getJSONObject(i);
        List<String> dropped=new ArrayList<>();
        switch(op) {
            case "note":
                String title=limited(a,"title",140),body=limited(a,"body",160000);
                // Ekleri göstermeyen ekranlar bu alanları göndermez; o zaman nottakiler olduğu gibi kalır.
                String draw=Drawing.clean(a.has("draw")?a.getString("draw"):item.optString("draw"));
                JSONArray files=attach(a.has("files")?a.getJSONArray("files"):filesOf(item),fromVault,toVault);
                if(title.isEmpty()&&body.isEmpty()&&draw.isEmpty()&&files.length()==0) throw new IllegalArgumentException(Dil.t("Bir başlık veya not yaz."));
                dropped.addAll(ids(filesOf(item)));
                if(files.length()>0||item.has("files"))item.put("files",files);
                if(draw.isEmpty())item.remove("draw");else item.put("draw",draw);
                item.put("title",title).put("body",body).put("tag",limited(a,"tag",30)).put("color",Math.max(0,Math.min(4,a.optInt("color",0))))
                    .put("pin",a.optBoolean("pin")).put("updated",System.currentTimeMillis());
                if(i>=0) from.remove(i);
                (toVault?vault:notes).put(item); break;
            case "task":
                String label=limited(a,"title",180),day=limited(a,"day",10),time=day.isEmpty()?"":limited(a,"time",5);
                if(label.isEmpty()) throw new IllegalArgumentException(Dil.t("Görevin adını yaz."));
                java.time.LocalDate when=day.isEmpty()?null:java.time.LocalDate.parse(day);
                if(!time.isEmpty()) java.time.LocalTime.parse(time);
                // "repeat" göndermeyen eski ekranlar görevin tekrarını bozmasın.
                String repeat=Repeat.choose(a.has("repeat")?a.getString("repeat"):item.optString("repeat"),when,item.optString("repeat"),item.optString("day"));
                if(when!=null) day=Repeat.start(repeat,when).toString();
                if(repeat.isEmpty()) item.remove("repeat"); else item.put("repeat",repeat);
                item.put("title",label).put("day",day).put("priority",Math.max(0,Math.min(2,a.optInt("priority",1))))
                    .put("done",item.optBoolean("done",false)).put("updated",System.currentTimeMillis());
                // Saatsiz görevde alan hiç yazılmaz; böylece kayıt eski sürümlerle aynı kalır.
                if(time.isEmpty()) item.remove("time"); else item.put("time",time);
                if(i==-1) tasks.put(item); break;
            case "toggle":
                if(i==-1) throw new IllegalArgumentException(Dil.t("Görev bulunamadı."));
                boolean before=item.optBoolean("done");
                item.put("done",a.has("done")?a.getBoolean("done"):!before);
                item.put("completedAt",item.getBoolean("done")?now:0);
                if(item.getBoolean("done")!=before) advance(b,item,now,a.optString("occurrence")); break;
            case "deleteNote": case "deleteTask":
                if(i==-1) throw new IllegalArgumentException(Dil.t("Kayıt bulunamadı."));
                from.remove(i);
                Trash.add(fromVault?bin(b):Trash.of(b),task?"tasks":"notes",item,now); break;
            default: throw new IllegalArgumentException(Dil.t("Bilinmeyen işlem."));
        }
        if(vault!=null) b.put("vault",seal(contentKey(),vault.toString().getBytes(StandardCharsets.UTF_8),"notes."+scope()));
        sealBin(b);
        if(b.optBoolean("cloud")&&(task||!fromVault||!toVault)&&!(fromVault&&op.equals("deleteNote"))){
            boolean deleted=op.startsWith("delete")||toVault;
            enqueue(b,task?"tasks":"notes",item,deleted);
        }
        writeBook(b);release(dropped);Cloud.changed();
    }

    // ---- Tekrarlayan görev ----
    /** Tekrarlı görev tamamlanınca sıradakini ekler; tamamlama geri alınınca el değmemiş sıradakini kaldırır. */
    private void advance(JSONObject b,JSONObject task,long now,String occurrence) throws Exception {
        JSONArray tasks=b.getJSONArray("tasks");String id=Repeat.successorId(task.getString("id"));int at=find(tasks,id);
        if(task.getBoolean("done")&&at<0){
            JSONObject next=Repeat.successor(task,occurrence,java.time.LocalDateTime.now(),now);if(next==null)return;
            tasks.put(next);if(b.optBoolean("cloud"))enqueue(b,"tasks",next,false);
        }else if(!task.getBoolean("done")&&at>=0&&Repeat.untouched(tasks.getJSONObject(at))){
            JSONObject next=tasks.getJSONObject(at);tasks.remove(at);if(b.optBoolean("cloud"))enqueue(b,"tasks",next,true);
        }
    }

    // ---- Çöp kutusu ----
    private JSONArray openBin;
    /** Kasadan silinenler kasa anahtarıyla ayrıca şifrelenir; kasa kilitliyken görünmez. */
    private JSONArray hiddenTrash(JSONObject b) throws Exception {
        SecretKey k=contentKey();
        return b.has("vaultTrash")?new JSONArray(new String(unseal(k,b.getString("vaultTrash"),"trash."+scope()),StandardCharsets.UTF_8)):new JSONArray();
    }
    private JSONArray bin(JSONObject b) throws Exception {openBin=hiddenTrash(b);return openBin;}
    private void sealBin(JSONObject b) throws Exception {
        if(openBin==null)return;JSONArray rows=openBin;openBin=null;
        b.put("vaultTrash",seal(contentKey(),rows.toString().getBytes(StandardCharsets.UTF_8),"trash."+scope()));
    }
    /** 30 günü dolanları siler. Defter değiştiyse true döner, kaydetmek çağırana kalır. */
    private boolean expire(JSONObject b,long now) throws Exception {
        List<String> gone=new ArrayList<>();JSONArray rows=Trash.of(b);
        List<String> before=trashFiles(rows);boolean changed=Trash.purge(rows,now);
        if(changed){before.removeAll(trashFiles(rows));gone.addAll(before);}
        if(opened()){
            JSONArray secret=hiddenTrash(b);List<String> old=trashFiles(secret);
            if(Trash.purge(secret,now)){old.removeAll(trashFiles(secret));gone.addAll(old);openBin=secret;sealBin(b);changed=true;}
        }
        if(!gone.isEmpty()){writeBook(b);release(gone);}
        return changed;
    }
    private static List<String> trashFiles(JSONArray rows) throws Exception {
        List<String> out=new ArrayList<>();for(int i=0;i<rows.length();i++)out.addAll(ids(filesOf(rows.getJSONObject(i).getJSONObject("item"))));return out;
    }
    private void trash(String op,JSONObject a,JSONObject b) throws Exception {
        boolean secret=a.optBoolean("fromVault");JSONArray rows=secret?bin(b):Trash.of(b);
        List<String> gone=new ArrayList<>();
        if(op.equals("emptyTrash")){gone.addAll(trashFiles(rows));while(rows.length()>0)rows.remove(rows.length()-1);}
        else{
            JSONObject row=Trash.take(rows,a.optString("id"));
            if(row==null){openBin=null;throw new IllegalArgumentException(Dil.t("Bu kayıt çöp kutusunda bulunmuyor."));}
            JSONObject item=row.getJSONObject("item");
            if(op.equals("purge"))gone.addAll(ids(filesOf(item)));
            else{
                String kind=row.getString("kind");JSONArray dest=secret?hidden(b):b.getJSONArray(kind);
                // Aynı kayıt bu arada başka bir telefondan geri geldiyse ikisini de koru.
                if(find(dest,item.getString("id"))>=0)item.put("id",UUID.randomUUID().toString());
                dest.put(item);
                if(secret)b.put("vault",seal(contentKey(),dest.toString().getBytes(StandardCharsets.UTF_8),"notes."+scope()));
                else if(b.optBoolean("cloud"))enqueue(b,kind,item,false);
            }
        }
        sealBin(b);writeBook(b);release(gone);Cloud.changed();
    }

    // ---- Nota eklenen resim ve sesler ----
    static JSONArray filesOf(JSONObject note){JSONArray f=note.optJSONArray("files");return f==null?new JSONArray():f;}
    private static List<String> ids(JSONArray files) throws Exception {
        List<String> out=new ArrayList<>();for(int i=0;i<files.length();i++)out.add(files.getJSONObject(i).getString("id"));return out;
    }
    /** Kasa dışındaki eklerin anahtarı; sistem anahtarıyla şifreli saklanır. */
    private SecretKey fileKey() throws Exception {
        SecretKey system=systemKey("katman.book.v1",false);String box=prefs.getString("filekey",null);byte[] raw;
        if(box==null){raw=new byte[32];new SecureRandom().nextBytes(raw);save(prefs.edit().putString("filekey",seal(system,raw,"filekey")));}
        else raw=unseal(system,box,"filekey");
        return new SecretKeySpec(raw,"AES");
    }
    /** Yeni eki şifreleyip saklar ve nota yazılacak kısa kaydı döndürür. Not kaydedilmezse sonra temizlenir. */
    synchronized JSONObject addMedia(JSONObject info,byte[] data,byte[] small,boolean secret) throws Exception {
        String id=UUID.randomUUID().toString(),vault=secret?scope():null;SecretKey key=secret?contentKey():fileKey();
        if(small!=null)media.write(id,true,vault,key,small);
        media.write(id,false,vault,key,data);
        return cleanFile(info.put("id",id).put("size",data.length));
    }
    /** Eki açar. Kasadaki ek yalnızca kasa açıkken okunur; bulunamazsa null döner. */
    synchronized byte[] openMedia(String id,boolean small) throws Exception {
        if(!Media.validId(id))return null;
        if(media.has(id,null))return media.read(id,small,null,fileKey());
        return opened()&&media.has(id,scope())?media.read(id,small,scope(),contentKey()):null;
    }
    static JSONObject cleanFile(JSONObject f) throws Exception {
        String type=f.optString("type");
        if(!Media.validId(f.optString("id"))||!(type.equals("image")||type.equals("audio")||type.equals("pdf")))throw new IllegalArgumentException(Dil.t("Ek tanınmadı."));
        JSONObject out=new JSONObject().put("id",f.getString("id")).put("type",type).put("size",Math.max(0,f.optInt("size")));
        if(type.equals("pdf"))return pdf(out,f);
        return type.equals("image")?out.put("w",Math.max(0,f.optInt("w"))).put("h",Math.max(0,f.optInt("h"))):out.put("ms",Math.max(0,f.optInt("ms")));
    }
    static final int MAX_INK=300000,MAX_PAGES=2000;
    /** PDF'nin adı, sayfa sayısı ve üstündeki çizimler: "ink":{"sayfa (0'dan)":çizim sayfası}. */
    private static JSONObject pdf(JSONObject out,JSONObject f) throws Exception {
        String name=f.optString("name").trim();int pages=Math.max(1,Math.min(MAX_PAGES,f.optInt("pages",1)));out.put("name",name.length()>120?name.substring(0,120):name).put("pages",pages);
        JSONObject ink=f.optJSONObject("ink"),kept=new JSONObject();if(ink==null)return out;int size=0;
        for(java.util.Iterator<String> it=ink.keys();it.hasNext();){
            String k=it.next();if(!k.matches("\\d{1,4}")||Integer.parseInt(k)>=pages)continue;
            String page=Drawing.clean(new JSONArray().put(ink.getJSONObject(k)).toString());if(page.isEmpty())continue;
            size+=page.length();if(size>MAX_INK)throw new IllegalArgumentException(Dil.t("Bu PDF'deki çizimler çok ayrıntılı. PDF'yi yeni bir nota ekleyip oradan devam et."));
            kept.put(String.valueOf(Integer.parseInt(k)),new JSONArray(page).getJSONObject(0));
        }
        return kept.length()==0?out:out.put("ink",kept);
    }
    private JSONArray attach(JSONArray files,boolean fromVault,boolean toVault) throws Exception {
        if(files.length()>20)throw new IllegalArgumentException(Dil.t("Bir nota en çok 20 resim, ses ve PDF eklenebilir."));
        JSONArray out=new JSONArray();String to=toVault?scope():null,from=toVault?null:scope();
        for(int i=0;i<files.length();i++){
            JSONObject f=cleanFile(files.getJSONObject(i));String id=f.getString("id");
            if(!media.has(id,to)){
                if((toVault||opened())&&media.has(id,from))media.copy(id,from,toVault?fileKey():contentKey(),to,toVault?contentKey():fileKey());
                else throw new IllegalArgumentException(Dil.t("Nottaki eklerden biri bu telefonda bulunamadı. Onu kaldırıp yeniden kaydet."));
            }
            out.put(f);
        }
        return out;
    }
    /** Defterlerin hiçbirinde ve çöp kutusunda kullanılmayan ekleri diskten siler. */
    private void release(List<String> candidates) {
        // Defter bu noktada kaydedilmiştir; temizlik aksarsa dosya kalır, kullanıcıya hata gösterilmez.
        try{if(!candidates.isEmpty())free(candidates);}catch(Exception ignored){}
    }
    private void free(List<String> candidates) throws Exception {
        java.util.Set<String> used=new java.util.HashSet<>();
        for(String key:prefs.getAll().keySet())if(key.startsWith("book.")){
            JSONObject b=new JSONObject(new String(unseal(systemKey("katman.book.v1",false),prefs.getString(key,""),key),StandardCharsets.UTF_8));
            JSONArray notes=b.getJSONArray("notes");for(int i=0;i<notes.length();i++)used.addAll(ids(filesOf(notes.getJSONObject(i))));
            used.addAll(trashFiles(Trash.of(b)));
        }
        for(String id:candidates)if(!used.contains(id))media.delete(id,null);
        if(!opened())return;
        JSONObject b=book();JSONArray secret=hidden(b);used.clear();used.addAll(trashFiles(hiddenTrash(b)));
        for(int i=0;i<secret.length();i++)used.addAll(ids(filesOf(secret.getJSONObject(i))));
        for(String id:candidates)if(!used.contains(id))media.delete(id,scope());
    }
    /** Kaydedilmeden vazgeçilen notların eklerini toplar. */
    synchronized void sweep(long age) throws Exception {
        long limit=System.currentTimeMillis()-age;List<String> all=media.ids(null,limit);
        if(opened())for(String id:media.ids(scope(),limit))if(!all.contains(id))all.add(id);
        release(all);
    }

    // ---- Yarım kalan yazı ----
    /** Kamera ya da resim seçici açıkken Android uygulamayı kapatabilir; açık olan not bu sırada burada bekler. Kasadaki not için kullanılmaz. */
    synchronized void stash(String text) throws Exception {
        if(text.isEmpty()){if(prefs.contains("stash"))save(prefs.edit().remove("stash"));return;}
        save(prefs.edit().putString("stash",seal(systemKey("katman.book.v1",false),text.getBytes(StandardCharsets.UTF_8),"stash")));
    }
    synchronized String takeStash() throws Exception {
        String s=prefs.getString("stash","");if(s.isEmpty())return "";
        stash("");return new String(unseal(systemKey("katman.book.v1",false),s,"stash"),StandardCharsets.UTF_8);
    }

    // ---- Yedek ----
    synchronized JSONObject bookForBackup() throws Exception {return book();}
    synchronized void backedUp(String scope) throws Exception {
        if(!scope.equals(scope()))return;JSONObject b=book();b.put("lastBackup",System.currentTimeMillis());writeBook(b);
    }
    synchronized Backup.Plan planRestore(JSONObject backup) throws Exception {return Backup.plan(book(),backup);}
    /** Yedekteki eki diske yazar; aynı kimlikli ek zaten varsa dokunmaz. */
    synchronized void restoreMedia(String id,boolean small,byte[] data) throws Exception {
        if(small||!media.has(id,null))media.write(id,small,null,fileKey(),data);
    }
    /** Onaylanan yedeği deftere ekler. Dosyası bulunamayan ekler nottan düşülür ve sayısı döndürülür. */
    synchronized int restore(String scope,JSONObject backup) throws Exception {
        if(!scope.equals(scope()))throw new IllegalStateException(Dil.t("Defter değişti. İşlemi yeniden aç."));
        JSONObject b=book();Backup.Plan p=Backup.plan(b,backup);int missing=0;
        for(int i=0;i<p.items.size();i++){
            String kind=p.kinds.get(i);JSONObject item=p.items.get(i);JSONArray mine=b.getJSONArray(kind);
            if(item.has("files")){
                JSONArray all=item.getJSONArray("files"),found=new JSONArray();
                for(int k=0;k<all.length();k++)if(media.has(all.getJSONObject(k).getString("id"),null))found.put(all.getJSONObject(k));else missing++;
                item.put("files",found);
            }
            int at=find(mine,item.getString("id"));if(at>=0)mine.put(at,item);else mine.put(item);
            Trash.take(Trash.of(b),item.getString("id"));
            if(b.optBoolean("cloud"))enqueue(b,kind,item,false);
        }
        writeBook(b);Cloud.changed();return missing;
    }
}
