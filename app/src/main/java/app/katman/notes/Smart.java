package app.katman.notes;

import android.content.Context;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Akıllı öneriler: modeli ilk kullanımda arka planda yükler, her cümle için tek bir öneri paketi hazırlar. Yazılanlar telefondan çıkmaz. */
final class Smart {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static SmartTask model;private static boolean broken;private static volatile int latest;

    /** Sonuç arka plan iş parçacığında döner. Kullanıcı yazmaya devam ettiyse eski istek atlanır. */
    static void suggest(Context c,String text,String day,int id,Consumer<String> done){
        latest=id;Context app=c.getApplicationContext();
        IO.execute(()->{
            if(id!=latest||broken)return;
            try{
                if(model==null)try(InputStream in=app.getAssets().open("akilli-gorev.bin")){model=new SmartTask(in);}
                SmartTask.Result r=model.read(text);SmartDate.When w=SmartDate.of(text,r.spans,LocalDateTime.now(),day);
                done.accept(new JSONObject().put("id",id).put("day",w.day).put("time",w.time).put("rest",w.rest).put("tag",r.tag).put("tagSure",r.tagSure)
                    .put("priority",Arrays.asList("Düşük","Normal","Yüksek").indexOf(r.priority)).put("prioritySure",r.prioritySure).toString());
            }catch(Exception|OutOfMemoryError e){if(model==null)broken=true;}
        });
    }
    /** Ekran kapanınca modelin belleğini bırakır. */
    static void release(){IO.execute(()->model=null);}
}
