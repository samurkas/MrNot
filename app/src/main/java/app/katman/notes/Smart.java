package app.katman.notes;

import android.content.Context;
import android.util.Log;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Akıllı öneriler: modeli arka planda yükler, her cümle için tek bir öneri paketi hazırlar. Yazılanlar telefondan çıkmaz. */
final class Smart {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static SmartTask model;private static volatile int latest;

    private static void load(Context app) throws Exception{
        if(model==null&&!Dil.en)try(InputStream in=app.getAssets().open("akilli-gorev.bin")){model=new SmartTask(in);}
    }
    /** Düzenleyici açılınca model önceden yüklenir; ilk öneri beklemez. */
    static void prepare(Context c){
        Context app=c.getApplicationContext();
        IO.execute(()->{try{load(app);if(model!=null)model.read("yarın akşam 7'de toplantı");}catch(Exception|LinkageError|OutOfMemoryError e){Log.w("MrNot","model",e);}});
    }
    /** Sonuç arka plan iş parçacığında döner. Kullanıcı yazmaya devam ettiyse eski istek atlanır. Hata olursa sonuçta "error" bulunur. */
    static void suggest(Context c,String text,String day,int id,Consumer<String> done){
        latest=id;Context app=c.getApplicationContext();
        IO.execute(()->{
            if(id!=latest)return;
            try{
                if(Dil.en){done.accept(SmartEn.suggest(text,LocalDateTime.now(),day).put("id",id).toString());return;}
                load(app);
                SmartTask.Result r=model.read(text);SmartDate.When w=SmartDate.of(text,r.spans,LocalDateTime.now(),day);
                done.accept(new JSONObject().put("id",id).put("day",w.day).put("time",w.time).put("rest",w.rest).put("repeat",w.repeat).put("tag",r.tag).put("tagSure",r.tagSure)
                    .put("priority",Arrays.asList("Düşük","Normal","Yüksek").indexOf(r.priority)).put("prioritySure",r.prioritySure).toString());
            }catch(Exception|LinkageError|OutOfMemoryError e){
                Log.w("MrNot","öneri",e);if(e instanceof OutOfMemoryError)model=null;
                done.accept("{\"id\":"+id+",\"error\":"+JSONObject.quote(e.getClass().getSimpleName())+"}");
            }
        });
    }
    private static volatile String reading="";
    /** Notun içindeki görevleri arar. Sırada daha yeni bir metin varsa eskisi yarıda bırakılır; hata olursa ekrana bir şey çıkmaz. */
    static void noteTasks(Context c,String text,Consumer<String> done){
        reading=text;Context app=c.getApplicationContext();
        IO.execute(()->{
            if(reading!=text)return;
            try{load(app);org.json.JSONArray found=NoteTasks.find(model,text,LocalDateTime.now(),()->reading!=text);
                if(reading==text)done.accept(new JSONObject().put("text",text).put("items",found).toString());
            }catch(Exception|LinkageError|OutOfMemoryError e){Log.w("MrNot","nottan görev",e);if(e instanceof OutOfMemoryError)model=null;}
        });
    }
    /** Ekran kapanınca modelin belleğini bırakır. */
    static void release(){IO.execute(()->model=null);}
}
