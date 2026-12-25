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
import android.os.Build;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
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
    private static final long MINUTE=60_000L, LEAD=30*MINUTE, WINDOW=10*MINUTE, DAY=24*60*MINUTE, SHOWN=-1;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();

    @Override public void onReceive(Context c,Intent i){
        PendingResult result=goAsync();Context app=c.getApplicationContext();
        IO.execute(()->{try{sync(app);}catch(Exception ignored){}finally{result.finish();}});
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
    private static long start(String day,String time){
        return LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    /** Kaydedilen görev için bildirimin ne zaman geleceğini anlatır; bildirim gelmeyecekse boş döner. */
    static String describe(String day,String time){
        if(day.isEmpty()||time.isEmpty())return "";
        long left=start(day,time)-System.currentTimeMillis();
        if(left<=0)return "";
        return left>LEAD?"30 dakika önce bildirim gelecek: "+LocalTime.parse(time).minusMinutes(30):"30 dakikadan az kaldı, bildirim görev saatinde gelecek: "+time;
    }

    private static void sync(Context c) throws Exception{
        SharedPreferences prefs=c.getSharedPreferences("task-reminder",Context.MODE_PRIVATE);
        JSONObject old=new JSONObject(prefs.getString("plan","{}")),plan=new JSONObject(),data=DeskStore.get(c).publicView();
        long now=System.currentTimeMillis(),next=Long.MAX_VALUE,early=canExact(c)?0:WINDOW;
        Set<String> open=new HashSet<>();
        JSONArray tasks=data.getJSONArray("tasks");
        for(int i=0;i<tasks.length();i++){
            JSONObject t=tasks.getJSONObject(i);String id=t.getString("id"),day=t.optString("day"),time=t.optString("time");
            if(day.isEmpty()||time.isEmpty())continue;
            long start;try{start=start(day,time);}catch(RuntimeException broken){continue;}
            // Anahtarda gün ve saat var: görevin zamanı değişirse yeni bir hatırlatma sayılır.
            String key=id+"@"+day+"T"+time;long planned=old.optLong(key,0);
            if(planned==SHOWN&&start>now-DAY)plan.put(key,SHOWN);
            if(t.optBoolean("done"))continue;
            open.add(key);
            if(planned==SHOWN)continue;
            if(start<=now){
                // Telefon kapalıydı ya da alarm biraz gecikti: planlanmışsa ve çok geçmediyse yine göster.
                if(planned>0&&now-start<=WINDOW)plan.put(key,show(c,t,start,now,data.optString("scope"))?SHOWN:planned);
                continue;
            }
            // Yarım saatten az kala eklenen görevde bildirim görev saatinde gelir.
            long due=start-LEAD,at=due>now?due:planned>0?Math.min(planned,start):start;
            // Bildirim izni yoksa gösterilmiş sayılmaz; izin verilince hemen gelir.
            if(at-early<=now)plan.put(key,show(c,t,start,now,data.optString("scope"))?SHOWN:at);
            else{plan.put(key,at);next=Math.min(next,at);}
        }
        // Tamamlanan, silinen ya da zamanı değişen görevin ekranda kalan bildirimini kaldır.
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        for(Iterator<String> it=old.keys();it.hasNext();){String key=it.next();
            if(old.optLong(key)==SHOWN&&!open.contains(key))nm.cancel(key,NOTIFICATION_ID);}
        prefs.edit().putString("plan",plan.toString()).commit();
        schedule(c,next,now);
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

    private static boolean show(Context c,JSONObject t,long start,long now,String scope){
        if(!canNotify(c))return false;
        String time=t.optString("time");long left=(start-now+MINUTE/2)/MINUTE;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Görev hatırlatması",NotificationManager.IMPORTANCE_HIGH));
        nm.notify(t.optString("id")+"@"+t.optString("day")+"T"+time,NOTIFICATION_ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.mark)
            .setContentTitle(t.optString("title")).setContentText("Saat "+time+" · "+(left>0?left+" dakika kaldı":"Vakti geldi"))
            .setCategory(Notification.CATEGORY_REMINDER).setWhen(start).setShowWhen(false)
            .setContentIntent(Widgets.launch(c,"tasks","",scope)).setAutoCancel(true).build());
        return true;
    }
}
