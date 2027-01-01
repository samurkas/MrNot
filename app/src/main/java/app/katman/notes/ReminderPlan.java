package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Saatli görevlerin bildirim hesabı: şimdi hangisi gösterilecek, sıradaki alarm ne zaman, hangi bildirim kalkacak.
 * Android'e bağlı değildir; {@link TaskReminder} sonucu uygular.
 */
final class ReminderPlan {
    static final long MINUTE=60_000L, LEAD=30*MINUTE, WINDOW=10*MINUTE, DAY=24*60*MINUTE, SHOWN=-1, NEVER=Long.MAX_VALUE;
    static final class Show{JSONObject task;String key,day;long start;}
    final JSONObject plan=new JSONObject(),snooze=new JSONObject();
    final List<Show> show=new ArrayList<>();
    final Set<String> cancel=new HashSet<>();
    long next=NEVER;

    static String key(String id,String day,String time){return id+"@"+day+"T"+time;}
    static long start(String day,String time,ZoneId zone){return LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli();}

    /** old ve waiting: önceki hesabın sonucu. early: tam vaktinde alarm izni yoksa pay. allowed: bildirim gösterilebiliyor mu. */
    static ReminderPlan of(JSONArray tasks,JSONObject old,JSONObject waiting,long now,long early,boolean allowed,ZoneId zone) throws Exception {
        ReminderPlan p=new ReminderPlan();Set<String> open=new HashSet<>();
        for(int i=0;i<tasks.length();i++){
            JSONObject t=tasks.getJSONObject(i);String day=t.optString("day"),time=t.optString("time"),repeat=t.optString("repeat");
            if(day.isEmpty()||time.isEmpty())continue;
            String own=key(t.getString("id"),day,time);
            try{
                p.one(t,day,time,old,waiting,now,early,allowed,zone,open);
                // Tekrarlı görev işaretlenmemiş olsa da sonraki günlerin bildirimi gelmeye devam eder.
                if(t.optBoolean("done")||repeat.isEmpty()||!Repeat.valid(repeat)||start(day,time,zone)>now)continue;
                String later=Repeat.next(repeat,LocalDate.parse(day),time,LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now),zone)).toString();
                p.one(t,later,time,old,waiting,now,early,allowed,zone,open);
                if(p.plan.optLong(key(t.getString("id"),later,time))==SHOWN)open.remove(own);
            }catch(java.time.DateTimeException broken){/* okunamayan gün ya da saat */}
        }
        // Tamamlanan, silinen ya da zamanı değişen görevin ekranda kalan bildirimini kaldır.
        for(Iterator<String> it=old.keys();it.hasNext();){String key=it.next();if(old.optLong(key)==SHOWN&&!open.contains(key))p.cancel.add(key);}
        return p;
    }
    private void one(JSONObject t,String day,String time,JSONObject old,JSONObject waiting,long now,long early,boolean allowed,ZoneId zone,Set<String> open) throws Exception {
        long start=start(day,time,zone);
        // Anahtarda gün ve saat var: görevin zamanı değişirse yeni bir hatırlatma sayılır.
        String key=key(t.getString("id"),day,time);long planned=old.optLong(key,0),later=waiting.optLong(key,0);
        if(planned==SHOWN&&(start>now-DAY||later>0))plan.put(key,SHOWN);
        if(t.optBoolean("done"))return;
        open.add(key);
        if(later>0){                                    // kullanıcı erteledi
            if(later-early>now||!allowed){snooze.put(key,later);if(later>now)next=Math.min(next,later);}
            else add(t,key,day,start);
            plan.put(key,SHOWN);return;
        }
        if(planned==SHOWN)return;
        if(start<=now){
            // Telefon kapalıydı ya da alarm biraz gecikti: planlanmışsa ve çok geçmediyse yine göster.
            if(planned>0&&now-start<=WINDOW){if(allowed)add(t,key,day,start);plan.put(key,allowed?SHOWN:planned);}
            return;
        }
        // Yarım saatten az kala eklenen görevde bildirim görev saatinde gelir.
        long due=start-LEAD,at=due>now?due:planned>0?Math.min(planned,start):start;
        // Bildirim izni yoksa gösterilmiş sayılmaz; izin verilince hemen gelir.
        if(at-early<=now){if(allowed)add(t,key,day,start);plan.put(key,allowed?SHOWN:at);}
        else{plan.put(key,at);next=Math.min(next,at);}
    }
    private void add(JSONObject t,String key,String day,long start){Show s=new Show();s.task=t;s.key=key;s.day=day;s.start=start;show.add(s);}

    static String text(String time,long start,long now){
        long left=Math.floorDiv(start-now+MINUTE/2,MINUTE);
        return Dil.t("Saat {0}",Dil.time(time))+" · "+(left>0?Dil.n((int)left,"{0} dakika kaldı"):left>-5?Dil.t("Vakti geldi"):left>-120?Dil.n((int)-left,"{0} dakika geçti"):Dil.t("Vakti geçti"));
    }
}
