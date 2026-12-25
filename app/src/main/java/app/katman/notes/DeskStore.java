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
import java.util.Arrays;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class DeskStore {
    private static DeskStore instance;
    private final SharedPreferences prefs;
    private byte[] vaultKey;
    private String openScope;
    static synchronized DeskStore get(Context c) {
        if (instance == null) instance = new DeskStore(c.getApplicationContext());
        return instance;
    }
    private DeskStore(Context c) { prefs=c.getSharedPreferences("katman.v1",Context.MODE_PRIVATE); }
    synchronized String scope() { return prefs.getString("session","guest"); }
    synchronized String client() { return Cloud.instance.getString(R.string.default_web_client_id); }
    synchronized boolean opened() { return vaultKey!=null && scope().equals(openScope); }
    synchronized void lock() {
        if (vaultKey!=null) Arrays.fill(vaultKey,(byte)0);
        vaultKey=null; openScope=null;
    }
    private static void save(SharedPreferences.Editor edit) {
        if (!edit.commit()) throw new IllegalStateException("Kayıt için yeterli alan bulunamadı.");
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
        if (!opened()) throw new IllegalStateException("İşlem için kasayı aç.");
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
        if(!deleted)row.put("value",new JSONObject(item.toString()));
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
                JSONObject item=new JSONObject(doc.getData());item.remove("kind");item.put("id",doc.getId());merged.put(item);
            }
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
        JSONObject b=book();
        return new JSONObject().put("notes",b.getJSONArray("notes")).put("tasks",b.getJSONArray("tasks"))
                .put("hidden",opened()?hidden(b):new JSONArray()).put("open",opened()).put("scope",scope())
                .put("profile",prefs.getString("name","Misafir")).put("kind",prefs.getString("kind","guest"))
                .put("sync",Cloud.instance.status).put("email",prefs.getString("email","")).put("motion",prefs.getBoolean("motion",true));
    }
    synchronized void connect(String type,String id,String name,String email) throws Exception {
        lock(); save(prefs.edit().putString("session",id.equals("guest")?id:hash(type+":"+id)).putString("name",name).putString("email",email).putString("kind",type));
    }
    synchronized void eraseLocal(String scope) throws Exception {
        if(!scope.equals(scope())) return;
        lock();
        save(prefs.edit().remove("book."+scope).remove("vaultkey."+scope)
                .putString("session","guest").putString("name","Misafir").putString("email","").putString("kind","guest"));
    }
    static int find(JSONArray items,String id) throws Exception {
        for(int i=0;i<items.length();i++) if(id.equals(items.getJSONObject(i).getString("id"))) return i;
        return -1;
    }
    private static String limited(JSONObject a,String name,int max) {
        String v=a.optString(name,"").trim();
        if(v.length()>max) throw new IllegalArgumentException("Metin izin verilen uzunluğu aşıyor.");
        return v;
    }
    synchronized void change(String op,JSONObject a) throws Exception {
        if(!scope().equals(a.optString("scope"))) throw new IllegalStateException("Defter değişti. İşlemi yeniden aç.");
        if(op.equals("motion")) { save(prefs.edit().putBoolean("motion",a.getBoolean("enabled"))); return; }
        JSONObject b=book();
        boolean task=op.equals("task")||op.equals("toggle")||op.equals("deleteTask");
        boolean fromVault=!task&&a.optBoolean("fromVault"),toVault=!task&&a.optBoolean("toVault");
        JSONArray vault=(fromVault||toVault)?hidden(b):null;
        JSONArray notes=b.getJSONArray("notes"),tasks=b.getJSONArray("tasks"),from=task?tasks:(fromVault?vault:notes);
        String id=a.optString("id",""); int i=find(from,id);
        if(!id.isEmpty()&&i==-1) throw new IllegalArgumentException("Bu kayıt artık defterde bulunmuyor.");
        JSONObject item=i==-1?new JSONObject().put("id",UUID.randomUUID().toString()).put("created",System.currentTimeMillis()):from.getJSONObject(i);
        switch(op) {
            case "note":
                String title=limited(a,"title",140),body=limited(a,"body",160000);
                if(title.isEmpty()&&body.isEmpty()) throw new IllegalArgumentException("Bir başlık veya not yaz.");
                item.put("title",title).put("body",body).put("tag",limited(a,"tag",30)).put("color",Math.max(0,Math.min(4,a.optInt("color",0))))
                    .put("pin",a.optBoolean("pin")).put("updated",System.currentTimeMillis());
                if(i>=0) from.remove(i);
                (toVault?vault:notes).put(item); break;
            case "task":
                String label=limited(a,"title",180),day=limited(a,"day",10),time=day.isEmpty()?"":limited(a,"time",5);
                if(label.isEmpty()) throw new IllegalArgumentException("Görevin adını yaz.");
                if(!day.isEmpty()) java.time.LocalDate.parse(day);
                if(!time.isEmpty()) java.time.LocalTime.parse(time);
                item.put("title",label).put("day",day).put("priority",Math.max(0,Math.min(2,a.optInt("priority",1))))
                    .put("done",item.optBoolean("done",false)).put("updated",System.currentTimeMillis());
                // Saatsiz görevde alan hiç yazılmaz; böylece kayıt eski sürümlerle aynı kalır.
                if(time.isEmpty()) item.remove("time"); else item.put("time",time);
                if(i==-1) tasks.put(item); break;
            case "toggle":
                if(i==-1) throw new IllegalArgumentException("Görev bulunamadı.");
                item.put("done",a.has("done")?a.getBoolean("done"):!item.optBoolean("done"));
                item.put("completedAt",item.getBoolean("done")?System.currentTimeMillis():0); break;
            case "deleteNote": case "deleteTask":
                if(i==-1) throw new IllegalArgumentException("Kayıt bulunamadı.");
                from.remove(i); break;
            default: throw new IllegalArgumentException("Bilinmeyen işlem.");
        }
        if(vault!=null) b.put("vault",seal(contentKey(),vault.toString().getBytes(StandardCharsets.UTF_8),"notes."+scope()));
        if(b.optBoolean("cloud")&&(task||!fromVault||!toVault)&&!(fromVault&&op.equals("deleteNote"))){
            boolean deleted=op.startsWith("delete")||toVault;
            enqueue(b,task?"tasks":"notes",item,deleted);
        }
        writeBook(b);Cloud.changed();
    }
}
