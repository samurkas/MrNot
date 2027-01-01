package app.katman.notes;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.work.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.TimeUnit;

/**
 * Her akşam seçilen saatte "yarının planını yap" bildirimi gösterir. Her çalışmada bir sonraki günü
 * yeniden planlar; WorkManager telefon yeniden başlasa da planı korur. Sunucu kullanılmaz.
 */
public final class DailyReminder extends Worker {
    private static final String WORK="daily-plan", CHANNEL="daily-plan";
    private static final int NOTIFICATION_ID=4210;

    public DailyReminder(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("daily-reminder",Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
    static int hour(Context c){return prefs(c).getInt("hour",21);}
    static int minute(Context c){return prefs(c).getInt("minute",0);}
    static String label(Context c){
        return enabled(c)?Dil.t("Her akşam {0} · Açık",Dil.time(hour(c),minute(c))):Dil.t("Kapalı");
    }

    /** Uygulama açılışında çağrılır: plan zaten varsa dokunmaz. */
    static void ensure(Context c){schedule(c,ExistingWorkPolicy.KEEP);}
    /** Ayar değiştiğinde çağrılır: eski planı yenisiyle değiştirir ya da iptal eder. */
    static void update(Context c,boolean on,int h,int m){
        prefs(c).edit().putBoolean("enabled",on).putInt("hour",h).putInt("minute",m).apply();
        schedule(c,ExistingWorkPolicy.REPLACE);
    }
    private static void schedule(Context c,ExistingWorkPolicy policy){
        WorkManager wm=WorkManager.getInstance(c);
        if(!enabled(c)){wm.cancelUniqueWork(WORK);return;}
        LocalDateTime now=LocalDateTime.now(),next=LocalDate.now().atTime(LocalTime.of(hour(c),minute(c)));
        if(!next.isAfter(now.plusMinutes(1)))next=next.plusDays(1);
        long delay=Duration.between(now,next).toMillis();
        wm.enqueueUniqueWork(WORK,policy,new OneTimeWorkRequest.Builder(DailyReminder.class).setInitialDelay(delay,TimeUnit.MILLISECONDS).build());
    }

    @NonNull @Override public Result doWork(){
        Context c=getApplicationContext();
        try{
            String today=LocalDate.now().toString();
            if(enabled(c)&&!today.equals(prefs(c).getString("last","")) ){
                show(c);prefs(c).edit().putString("last",today).apply();
            }
        }catch(Exception ignored){}
        schedule(c,ExistingWorkPolicy.REPLACE);
        return Result.success();
    }

    private static void show(Context c) throws Exception{
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        JSONObject data=DeskStore.get(c).publicView();
        String tomorrow=LocalDate.now().plusDays(1).toString(),first="";int count=0;
        JSONArray tasks=data.getJSONArray("tasks");
        for(int i=0;i<tasks.length();i++){JSONObject t=tasks.getJSONObject(i);
            if(!t.optBoolean("done")&&tomorrow.equals(t.optString("day"))){if(count++==0)first=t.optString("title");}}
        String title,text;
        if(count>0){title=Dil.n(count,"Yarın {0} görevin var");text=count==1?Dil.t("{0}. Hazırlığını şimdiden yap.",first):Dil.n(count-1,"{1} ve {0} görev daha. Sırasını şimdiden belirle.",first);}
        else{
            String[][] ideas={{Dil.t("Yarının planını yap"),Dil.t("Yarın için henüz görev yok. Birkaç dakikanı ayır, yarınki görevlerini yaz.")},
                {Dil.t("Yarın neler var?"),Dil.t("Yarın yapacaklarını şimdi yaz, sabah güne hazır başla.")},
                {Dil.t("Güne hazır başla"),Dil.t("Yarınki görevlerini MrNot'a ekle, aklında tutmak zorunda kalma.")}};
            String[] pick=ideas[LocalDate.now().getDayOfYear()%ideas.length];title=pick[0];text=pick[1];
        }
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,Dil.t("Günlük plan hatırlatması"),NotificationManager.IMPORTANCE_DEFAULT));
        nm.notify(NOTIFICATION_ID,new android.app.Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.mark).setContentTitle(title)
            .setContentText(text).setStyle(new android.app.Notification.BigTextStyle().bigText(text))
            .setContentIntent(Widgets.launch(c,count>0?"tasks":"newTask","",data.optString("scope"))).setAutoCancel(true).build());
    }
}
