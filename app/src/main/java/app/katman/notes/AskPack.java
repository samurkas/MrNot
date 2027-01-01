package app.katman.notes;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.io.*;
import java.security.MessageDigest;
import org.json.*;

/** Asistanın modeli: bu telefon çalıştırabilir mi, indirme, doğrulama ve silme. İndirmeyi sistemin indirme yöneticisi yapar; uygulama kapansa da sürer. */
final class AskPack {
    static final String NAME="Gemma 4 E2B",SITE="Hugging Face",   // Google, Apache 2.0; 4 bit için eğitilmiş (QAT) dosya
        URL="https://huggingface.co/unsloth/gemma-4-E2B-it-qat-GGUF/resolve/66a399f68ddd113b06dff02fca9523e55465d11d/gemma-4-E2B-it-qat-UD-Q4_K_XL.gguf",
        SHA="e531007218dfab990486a5de7676a6932d6ea8dea233d1f698d7c21cf8a16889";
    static final long SIZE=2_620_370_976L,RAM=5_000_000_000L,SPARE=400_000_000L;
    /** Modelin konuşma işaretleri: kuralların önü, kural ile veri arası, verinin sonu. */
    static final String HEAD="<|turn>system\n",MID="<turn|>\n<|turn>user\n",TAIL="<turn|>\n<|turn>model\n";
    private static volatile boolean checking;
    private AskPack(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("asistan",Context.MODE_PRIVATE);}
    private static String mark(){return SHA.isEmpty()?URL:SHA;}
    static File file(Context c){File d=c.getExternalFilesDir("asistan");return d==null?null:new File(d,mark().substring(Math.max(0,mark().length()-12)).replaceAll("[^A-Za-z0-9]","")+".gguf");}
    /** Boşsa bu telefon modeli çalıştırabilir; değilse kullanıcıya gösterilecek neden. */
    static String why(Context c){
        if(Build.VERSION.SDK_INT<28||!android.os.Process.is64Bit())return Dil.t("Bu telefonun işlemcisi ya da Android sürümü yazılı cevap için yeterli değil.");
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();ActivityManager a=c.getSystemService(ActivityManager.class);a.getMemoryInfo(m);
        return m.totalMem<RAM||a.isLowRamDevice()?Dil.t("Yazılı cevap için en az 6 GB bellekli bir telefon gerekiyor."):"";
    }
    static boolean ready(Context c){File f=file(c);return f!=null&&prefs(c).getString("packReady","").equals(mark())&&f.isFile();}
    /** Ekran için durum. state: yok, iniyor, bekliyor (Wi-Fi bekleniyor), denetleniyor, hazir, olmaz. */
    static JSONObject state(Context c) throws JSONException {
        JSONObject o=new JSONObject().put("name",NAME).put("site",SITE).put("size",SIZE);String why=why(c);
        if(!why.isEmpty())return o.put("state","olmaz").put("why",why);
        if(ready(c))return o.put("state","hazir");
        if(checking)return o.put("state","denetleniyor");
        String error=prefs(c).getString("packError","");long id=prefs(c).getLong("packId",-1);
        if(id>=0)try(android.database.Cursor q=c.getSystemService(DownloadManager.class).query(new DownloadManager.Query().setFilterById(id))){
            if(q!=null&&q.moveToFirst()){
                int s=q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),r=q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
                long done=q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));o.put("done",Math.max(0,done));
                if(s==DownloadManager.STATUS_SUCCESSFUL){check(c.getApplicationContext());return o.put("state","denetleniyor");}
                if(s!=DownloadManager.STATUS_FAILED)return o.put("state",s==DownloadManager.STATUS_PAUSED&&r!=DownloadManager.PAUSED_WAITING_TO_RETRY||s==DownloadManager.STATUS_PENDING&&metered(c)&&!prefs(c).getBoolean("packAny",false)?"bekliyor":"iniyor");
                error=r==DownloadManager.ERROR_INSUFFICIENT_SPACE?room():Dil.t("İndirme tamamlanamadı. Bağlantını kontrol edip yeniden dene.");
            }
            // İndirme bildirimden iptal edildiyse kayıt da silinmiştir.
            stop(c);if(!error.isEmpty())prefs(c).edit().putString("packError",error).apply();
        }
        return o.put("state","yok").put("metered",metered(c)).put("error",error);
    }
    private static String room(){return Dil.t("Telefonda yer yok. En az {0} boş yer aç ve yeniden dene.",gb(SIZE+SPARE));}
    static String gb(long n){return String.format(Dil.locale,"%.1f GB",Math.ceil(n/1e8)/10);}
    private static boolean metered(Context c){ConnectivityManager m=c.getSystemService(ConnectivityManager.class);return m.getActiveNetwork()!=null&&m.isActiveNetworkMetered();}
    /** any: mobil veriyle de insin. */
    static void get(Context c,boolean any){
        stop(c);SharedPreferences.Editor e=prefs(c).edit().putBoolean("packAny",any).putString("packError","");File f=file(c);
        try{
            if(!why(c).isEmpty())return;
            if(f==null||f.getParentFile().getUsableSpace()+f.length()<SIZE+SPARE){e.putString("packError",room());return;}
            clean(f.getParentFile());
            DownloadManager.Request r=new DownloadManager.Request(Uri.parse(URL)).setTitle(Dil.t("MrNot asistanı")).setDescription(Dil.t("Bir kez indirilir")).setAllowedOverMetered(any).setAllowedOverRoaming(false)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE).setDestinationUri(Uri.fromFile(f));
            e.putLong("packId",c.getSystemService(DownloadManager.class).enqueue(r));
        }catch(RuntimeException x){e.putString("packError",Dil.t("İndirme başlatılamadı. Telefonun indirme yöneticisi kapalı olabilir."));}
        finally{e.apply();}
    }
    static void stop(Context c){long id=prefs(c).getLong("packId",-1);if(id>=0)try{c.getSystemService(DownloadManager.class).remove(id);}catch(RuntimeException ignored){}prefs(c).edit().remove("packId").apply();}
    /** Modeli ve hazır saklanan kural dosyalarını siler. */
    static void delete(Context c){AskPhone.close();stop(c);prefs(c).edit().remove("packReady").remove("packError").apply();File f=file(c);if(f!=null)clean(f.getParentFile());clean(new File(c.getCacheDir(),"asistan"));}
    private static void clean(File d){File[] all=d==null?null:d.listFiles();if(all!=null)for(File f:all)if(f.isFile())f.delete();}
    /** İnen dosya beklenen dosya mı? Değilse silinir. */
    private static synchronized void check(Context c){
        if(checking)return;checking=true;
        new Thread(()->{
            try{
                File f=file(c);boolean ok=f!=null&&f.isFile();
                if(ok&&!SHA.isEmpty()){
                    MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[1<<20];
                    try(InputStream in=new FileInputStream(f)){for(int n;(n=in.read(b))>0;)d.update(b,0,n);}
                    StringBuilder h=new StringBuilder();for(byte x:d.digest())h.append(String.format("%02x",x));ok=h.toString().equals(SHA);
                }
                // Kayıt silinirse sistem dosyayı da siler; bu yüzden yalnızca bozuk dosyada kaldırılır.
                if(ok)prefs(c).edit().putString("packReady",mark()).remove("packId").putString("packError","").apply();
                else{stop(c);if(f!=null)f.delete();prefs(c).edit().putString("packError",Dil.t("İnen dosya bozuk çıktı. Yeniden indir.")).apply();}
            }catch(Exception e){prefs(c).edit().putString("packError",Dil.t("İnen dosya açılamadı. Yeniden indir.")).apply();stop(c);}
            finally{checking=false;}
        },"asistan-denetim").start();
    }
}
