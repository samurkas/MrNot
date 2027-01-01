package app.katman.notes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * Saati olan görevler için 30 dakika önce bildirim gösterir. Sunucu kullanılmaz: telefonda her an tek bir
 * alarm kuruludur (sıradaki bildirim). Alarm çaldığında, görevler değiştiğinde ve telefon yeniden
 * başladığında {@link #sync} vakti gelenleri gösterir, sonraki alarmı kurar.
 */
@android.annotation.SuppressLint({"ApplySharedPref","UnsafeProtectedBroadcastReceiver"}) // arka planda çalışır; hangi yayın gelirse gelsin yalnızca yeniden hesaplar
public final class TaskReminder extends BroadcastReceiver {
    private static final String CHANNEL="task-time";
    private static final int NOTIFICATION_ID=4300;
    private static final String DONE="app.katman.TASK_DONE", SNOOZE="app.katman.TASK_SNOOZE";
    private static final long MINUTE=ReminderPlan.MINUTE, LEAD=ReminderPlan.LEAD, WINDOW=ReminderPlan.WINDOW;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();

    @Override public void onReceive(Context c,Intent i){
        PendingResult result=goAsync();Context app=c.getApplicationContext();String action=i.getAction();Uri u=i.getData();
        IO.execute(()->{try{if(DONE.equals(action)||SNOOZE.equals(action))press(app,action,u);sync(app);}catch(Exception ignored){}finally{result.finish();}});
    }
    static void refresh(Context c){
        Context app=c.getApplicationContext();
        IO.execute(()->{try{sync(app);}catch(Exception ignored){}});
    }
    static boolean canNotify(Context c){return c.getSystemService(NotificationManager.class).areNotificationsEnabled();}
    /** Android 12+: tam saatinde alarm özel izin ister; Android 14'ten beri yeni kurulumda kapalı gelir. */
    static boolean canExact(Context c){
        return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    /** Kaydedilen görev için bildirimin ne zaman geleceğini anlatır; bildirim gelmeyecekse boş döner. */
    static String describe(String day,String time){
        if(day.isEmpty()||time.isEmpty())return "";
        long left=ReminderPlan.start(day,time,ZoneId.systemDefault())-System.currentTimeMillis();
        if(left<=0)return "";
        return left>LEAD?Dil.t("30 dakika önce bildirim gelecek: {0}",Dil.time(LocalTime.parse(time).minusMinutes(30))):Dil.t("30 dakikadan az kaldı, bildirim görev saatinde gelecek: {0}",Dil.time(time));
    }

    private static void sync(Context c) throws Exception{
        SharedPreferences prefs=c.getSharedPreferences("task-reminder",Context.MODE_PRIVATE);
        JSONObject data=DeskStore.get(c).publicView();long now=System.currentTimeMillis();
        ReminderPlan p=ReminderPlan.of(data.getJSONArray("tasks"),new JSONObject(prefs.getString("plan","{}")),new JSONObject(prefs.getString("snooze","{}")),
            now,canExact(c)?0:ReminderPlan.WINDOW,canNotify(c),ZoneId.systemDefault());
        for(ReminderPlan.Show s:p.show)show(c,s,now,data.optString("scope"));
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        for(String key:p.cancel)nm.cancel(key,NOTIFICATION_ID);
        prefs.edit().putString("plan",p.plan.toString()).putString("snooze",p.snooze.toString()).commit();
        schedule(c,p.next,now);
    }
    /** Bildirimdeki düğmeler: uygulama açılmadan tamamlar ya da bir saat sonraya bırakır. */
    private static void press(Context c,String action,Uri u) throws Exception{
        if(u==null||u.getPathSegments().size()!=3)return;
        String scope=u.getPathSegments().get(0),id=u.getPathSegments().get(1),when=u.getPathSegments().get(2),key=id+"@"+when;
        c.getSystemService(NotificationManager.class).cancel(key,NOTIFICATION_ID);
        if(action.equals(DONE)){
            // Tekrarlı görevde sıradaki, bildirimi gelen günden sonrası olur.
            try{DeskStore.get(c).change("toggle",new JSONObject().put("scope",scope).put("id",id).put("done",true).put("occurrence",when.substring(0,10)));}
            catch(IllegalArgumentException|IllegalStateException gone){/* görev silinmiş ya da defter değişmiş */}
            Widgets.refresh(c);Cloud.screenRefresh();
        }else{
            SharedPreferences prefs=c.getSharedPreferences("task-reminder",Context.MODE_PRIVATE);
            JSONObject later=new JSONObject(prefs.getString("snooze","{}")).put(key,System.currentTimeMillis()+60*MINUTE);
            prefs.edit().putString("snooze",later.toString()).commit();
        }
    }

    private static void schedule(Context c,long at,long now){
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent wake=PendingIntent.getBroadcast(c,0,new Intent(c,TaskReminder.class).setAction("app.katman.TASK_REMINDER"),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        if(at==Long.MAX_VALUE){am.cancel(wake);return;}
        if(canExact(c))try{am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,wake);return;}catch(SecurityException revoked){/* izin bu sırada kapandı */}
        // İzin yoksa: geç kalmaması için 10 dakikalık pencere bildirim vaktinde biter.
        am.setWindow(AlarmManager.RTC_WAKEUP,Math.max(now,at-WINDOW),WINDOW,wake);
    }

    private static void show(Context c,ReminderPlan.Show s,long now,String scope){
        String time=s.task.optString("time");
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,Dil.t("Görev hatırlatması"),NotificationManager.IMPORTANCE_HIGH));
        nm.notify(s.key,NOTIFICATION_ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.mark)
            .setContentTitle(s.task.optString("title")).setContentText(ReminderPlan.text(time,s.start,now))
            .setCategory(Notification.CATEGORY_REMINDER).setWhen(s.start).setShowWhen(false)
            .addAction(button(c,Dil.t("Tamamlandı"),DONE,scope,s)).addAction(button(c,Dil.t("1 saat ertele"),SNOOZE,scope,s))
            .setContentIntent(Widgets.launch(c,"tasks","",scope)).setAutoCancel(true).build());
    }
    private static Notification.Action button(Context c,String label,String action,String scope,ReminderPlan.Show s){
        Uri u=new Uri.Builder().scheme("katman").authority("reminder").appendPath(scope).appendPath(s.task.optString("id")).appendPath(s.day+"T"+s.task.optString("time")).build();
        PendingIntent tap=PendingIntent.getBroadcast(c,0,new Intent(c,TaskReminder.class).setAction(action).setData(u),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c,R.drawable.mark),label,tap).build();
    }
}
