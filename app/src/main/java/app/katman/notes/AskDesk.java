package app.katman.notes;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Asistanın telefondaki kapısı: açık mı, onay verildi mi, günlük sınır doldu mu, kasa kilitli mi. Defteri ekrandan değil doğrudan DeskStore'dan okur. */
final class AskDesk {
    /** Seçilen model uygulama açılırken burada kurulur. Boşken asistan uygulamanın hiçbir yerinde görünmez. */
    static volatile AskModel model;
    /** Gönderilen bilgi değişirse artırılır; kullanıcıya yeniden sorulur. */
    static final int CONSENT=1,DAILY=60;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();private static volatile int latest;
    private AskDesk(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("asistan",Context.MODE_PRIVATE);}
    static boolean ready(){return model!=null;}
    static boolean on(Context c){return ready()&&prefs(c).getBoolean("askOn",true);}
    static boolean needsConsent(Context c){AskModel m=model;return m!=null&&m.online()&&!prefs(c).getString("askConsent","").equals(String.valueOf(CONSENT));}
    /** accept: onay ver, off: kapat ve onayı geri al, on: yeniden aç (onay yeniden sorulur). */
    static void set(Context c,String what){
        SharedPreferences.Editor e=prefs(c).edit();
        if(what.equals("accept"))e.putString("askConsent",String.valueOf(CONSENT)).putBoolean("askOn",true);
        else if(what.equals("off")){latest++;e.putBoolean("askOn",false).putString("askConsent","");}
        else if(what.equals("on"))e.putBoolean("askOn",true);
        e.apply();
    }
    private static int used(Context c,String today){String s=prefs(c).getString("askCount","");return s.startsWith(today+"|")?Integer.parseInt(s.substring(today.length()+1)):0;}
    static void cancel(){latest++;}
    /** Sonuç arka plan iş parçacığında döner. Yeni istek gelirse ya da ekran kapanırsa eskisinin cevabı atılır. */
    static void run(Context c,DeskStore store,String request,Consumer<String> done){
        int mine=++latest;AskModel m=model;
        IO.execute(()->{
            JSONObject out;int id=0;
            try{
                JSONObject req=new JSONObject(request);id=req.optInt("id");String today=LocalDate.now().toString();
                if(m==null||!on(c))out=new JSONObject().put("state","kapali");
                else if(needsConsent(c))out=new JSONObject().put("state","onay");
                else if(store.opened())out=error("Kasa açıkken asistan çalışmaz. Kasayı kilitleyip yeniden dene.");
                else if(m.online()&&used(c,today)>=DAILY)out=error("Bugünlük soru sınırına ulaştın. Asistan yarın yeniden çalışır.");
                else{
                    JSONObject book=store.publicView();if(m.online())prefs(c).edit().putString("askCount",today+"|"+(used(c,today)+1)).apply();
                    out=Ask.run(m,book.getJSONArray("notes"),book.getJSONArray("tasks"),req,LocalDateTime.now(),ZoneId.systemDefault());
                    if(!store.scope().equals(book.getString("scope")))return;
                }
            }catch(IllegalArgumentException e){out=error(e.getMessage());}
            catch(java.io.IOException e){out=error("İnternet bağlantısı kurulamadı. Bağlantını kontrol edip yeniden dene.");}
            catch(Exception|LinkageError|OutOfMemoryError e){out=error("Asistan şu an cevap veremedi. Biraz sonra yeniden dene.");}
            if(mine!=latest)return;
            try{done.accept(out.put("id",id).toString());}catch(org.json.JSONException ignored){}
        });
    }
    private static JSONObject error(String text){try{return new JSONObject().put("state","hata").put("message",text);}catch(org.json.JSONException e){return new JSONObject();}}
}
