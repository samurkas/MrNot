package app.katman.notes;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.*;
import org.json.*;

/** Asistanın telefondaki kapısı: açık mı, model inmiş mi, kasa kilitli mi. Defteri ekrandan değil doğrudan DeskStore'dan okur. */
final class AskDesk {
    /** Denemelerde sahte model koymak için. Boşken indirilen model kullanılır; o da yoksa yalnızca bulunan kayıtlar gösterilir. */
    static volatile AskModel test;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();private static volatile int latest;private static volatile AskPhone running;
    private AskDesk(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("asistan",Context.MODE_PRIVATE);}
    static boolean on(Context c){return prefs(c).getBoolean("askOn",true);}
    static void set(Context c,boolean on){if(!on)cancel();prefs(c).edit().putBoolean("askOn",on).apply();}
    static void cancel(){latest++;AskPhone p=running;if(p!=null)p.cancel();}
    /** Sonuç arka plan iş parçacığında döner; model okurken "ara" durumları da gelir. Yeni istek gelirse ya da ekran kapanırsa eskisinin cevabı atılır. */
    static void run(Context c,DeskStore store,String request,Consumer<String> done){
        cancel();int mine=latest;
        IO.execute(()->{
            JSONObject out;int id=0;
            try{
                if(mine!=latest)return;
                JSONObject req=new JSONObject(request);id=req.optInt("id");int no=id;
                if(!on(c))out=error(Dil.t("Asistan kapalı. Profil ve ayarlar bölümünden açabilirsin."));
                else if(store.opened())out=error(Dil.t("Kasa açıkken asistan çalışmaz. Kasayı kilitleyip yeniden dene."));
                else{
                    JSONArray[] near={null};IntConsumer step=p->{if(mine==latest)send(done,no,step(near[0],p));};
                    AskModel m=test;if(m==null&&AskPack.ready(c)){AskPhone p=new AskPhone(c,step);running=p;m=p;}
                    JSONObject book=store.publicView();
                    JSONArray notes=book.getJSONArray("notes"),tasks=book.getJSONArray("tasks");
                    try{out=Ask.run(m,notes,tasks,req,LocalDateTime.now(),ZoneId.systemDefault(),items->{near[0]=items;step.accept(0);});}
                    // Model çalışamadıysa soruyla ilgili kayıtlar yine gösterilir.
                    catch(AskPhone.Down e){out=req.optString("noteId").isEmpty()?Ask.run(null,notes,tasks,req,LocalDateTime.now(),ZoneId.systemDefault(),null).put("down",true):error(Dil.t("Telefonunda yeterli boş bellek yok. Açık uygulamaları kapatıp yeniden dene."));}
                    if(!store.scope().equals(book.getString("scope")))return;
                }
            }catch(IllegalArgumentException e){out=error(Dil.t(e.getMessage()));}
            catch(CancellationException e){return;}
            catch(Exception|LinkageError|OutOfMemoryError e){android.util.Log.w("Asistan",e);out=error(Dil.t("Asistan şu an çalışamadı. Açık uygulamaları kapatıp yeniden dene."));}
            finally{running=null;}
            if(mine==latest)send(done,id,out);
        });
    }
    private static JSONObject step(JSONArray near,int percent){try{return new JSONObject().put("state","ara").put("near",near==null?new JSONArray():near).put("percent",percent);}catch(JSONException e){return new JSONObject();}}
    private static void send(Consumer<String> done,int id,JSONObject o){try{done.accept(o.put("id",id).toString());}catch(JSONException ignored){}}
    private static JSONObject error(String text){try{return new JSONObject().put("state","hata").put("message",text);}catch(JSONException e){return new JSONObject();}}
}
