package app.katman.notes;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.google.android.play.core.review.ReviewInfo;
import com.google.android.play.core.review.ReviewManager;
import com.google.android.play.core.review.ReviewManagerFactory;
import java.time.LocalDate;

/**
 * Google Play'in kendi puan verme penceresi. Play'in kuralları gereği öncesinde soru sorulmaz, pencerenin üstüne ya da
 * çevresine bir şey konmaz, düğmeyle çağrılmaz. Pencerenin gerçekten çıkıp çıkmadığını Play söylemez.
 */
final class Rating {
    static final long DAY=24L*60*60*1000;
    private Rating(){}
    /** Kurulalı en az 7 gün, en az 5 ayrı günde kullanım, en az 8 kayıt; istekler arası 120 gün, toplam 3 istek. */
    static boolean due(long now,long installed,int activeDays,int records,long lastAsked,int asked){
        return now-installed>=7*DAY&&activeDays>=5&&records>=8&&asked<3&&(lastAsked==0||now-lastAsked>=120*DAY);
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("rating",Context.MODE_PRIVATE);}
    /** Uygulama her öne geldiğinde: kullanılan gün sayısı. */
    static void visit(Context c){
        SharedPreferences p=prefs(c);String today=LocalDate.now().toString();
        if(!today.equals(p.getString("day","")))p.edit().putString("day",today).putInt("days",p.getInt("days",0)+1).apply();
    }
    /** Bir görev tamamlandıktan sonra, ekranda başka bir şey açılmadıysa. */
    static void consider(DeskActivity a,int records){
        SharedPreferences p=prefs(a);long now=System.currentTimeMillis(),installed;
        try{installed=a.getPackageManager().getPackageInfo(a.getPackageName(),0).firstInstallTime;}catch(Exception e){return;}
        if(!due(now,installed,p.getInt("days",0),records,p.getLong("last",0),p.getInt("asked",0)))return;
        ReviewManager manager=ReviewManagerFactory.create(a);
        manager.requestReviewFlow().addOnCompleteListener(r->{
            if(!r.isSuccessful())return;
            ReviewInfo info=r.getResult();
            // "Görev tamamlandı" iletisi kaybolana kadar bekle; bu arada bir ekran açıldıysa hiç gösterme.
            new Handler(Looper.getMainLooper()).postDelayed(()->a.whenIdle(()->{
                p.edit().putLong("last",System.currentTimeMillis()).putInt("asked",p.getInt("asked",0)+1).apply();
                manager.launchReviewFlow(a,info);
            }),3600);
        });
    }
}
