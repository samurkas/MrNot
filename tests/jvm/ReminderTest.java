package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Bildirim hesabı ve puan penceresinin zamanlaması. */
public final class ReminderTest {
    private static final ZoneId TR=ZoneId.of("Europe/Istanbul");
    private static final long M=60_000L;
    private static int checks;
    private static JSONObject plan=new JSONObject(),snooze=new JSONObject();
    private static void ok(boolean b,String what){checks++;if(!b)throw new AssertionError(what);}
    private static void eq(Object a,Object b,String what){ok(String.valueOf(a).equals(String.valueOf(b)),what+": "+a+" ≠ "+b);}
    private static long at(String t){return LocalDateTime.parse(t).atZone(TR).toInstant().toEpochMilli();}
    private static JSONObject task(String id,String day,String time,String repeat) throws Exception {return new JSONObject().put("id",id).put("title",id).put("day",day).put("time",time).put("repeat",repeat).put("done",false);}
    private static ReminderPlan run(String now,long early,boolean allowed,JSONObject... tasks) throws Exception {
        JSONArray a=new JSONArray();for(JSONObject t:tasks)a.put(t);
        // Telefondaki gibi: hesap yazıya çevrilip saklanır, sonra yeniden okunur.
        ReminderPlan p=ReminderPlan.of(a,new JSONObject(plan.toString()),new JSONObject(snooze.toString()),at(now),early,allowed,TR);plan=p.plan;snooze=p.snooze;return p;
    }
    private static ReminderPlan run(String now,JSONObject... tasks) throws Exception {return run(now,0,true,tasks);}
    private static void fresh(){plan=new JSONObject();snooze=new JSONObject();}

    public static void main(String[] args) throws Exception {
        String d="2027-01-05"; // salı
        // Yarım saat önce, bir kez
        JSONObject t=task("a",d,"19:00","");ReminderPlan p=run(d+"T10:00",t);
        ok(p.show.isEmpty(),"erken gösterme");eq(p.next,at(d+"T18:30"),"alarm yarım saat önce");
        p=run(d+"T18:30",t);eq(p.show.size(),1,"vaktinde göster");eq(p.show.get(0).day,d,"günü");eq(p.next,ReminderPlan.NEVER,"başka alarm yok");
        p=run(d+"T18:31",t);ok(p.show.isEmpty()&&p.cancel.isEmpty(),"ikinci kez gösterme");
        // Tamamlanınca bildirim kalkar
        p=run(d+"T18:40",new JSONObject(t.toString()).put("done",true));eq(p.cancel,"[a@"+d+"T19:00]","tamamlanınca kaldır");
        // Zaman değişirse eskisi kalkar, yenisi kurulur
        fresh();run(d+"T10:00",t);run(d+"T18:30",t);p=run(d+"T18:45",task("a",d,"21:00",""));
        ok(p.cancel.contains("a@"+d+"T19:00"),"eski saat kalkar");eq(p.next,at(d+"T20:30"),"yeni saat kurulur");
        p=run(d+"T18:46");ok(p.plan.length()==0&&p.next==ReminderPlan.NEVER,"silinen görevin alarmı kalmaz");
        // Az kala eklenen görev
        fresh();p=run(d+"T18:50",t);eq(p.next,at(d+"T19:00"),"yarım saatten az kala görev saatinde");p=run(d+"T19:00",t);eq(p.show.size(),1,"görev saatinde göster");
        // Telefon kapalıydı
        fresh();run(d+"T10:00",t);p=run(d+"T19:08",t);eq(p.show.size(),1,"8 dakika geç açılan telefon");
        fresh();run(d+"T10:00",t);p=run(d+"T19:20",t);ok(p.show.isEmpty(),"20 dakika geçince gösterme");
        fresh();p=run(d+"T19:05",t);ok(p.show.isEmpty(),"geçmiş saate eklenen görev bildirim vermez");
        // İzin yok, sonra verildi
        fresh();run(d+"T10:00",0,false,t);p=run(d+"T18:35",0,false,t);ok(p.show.isEmpty(),"izinsiz gösterme");p=run(d+"T18:40",t);eq(p.show.size(),1,"izin gelince göster");
        // Tam alarm izni yokken on dakikalık pay
        fresh();run(d+"T10:00",10*M,true,t);p=run(d+"T18:22",10*M,true,t);eq(p.show.size(),1,"pencere içinde göster");
        // Erteleme
        fresh();run(d+"T10:00",t);run(d+"T18:30",t);snooze.put("a@"+d+"T19:00",at(d+"T18:35")+60*M);
        p=run(d+"T18:35",t);ok(p.show.isEmpty(),"ertelenince gösterme");eq(p.next,at(d+"T19:35"),"bir saat sonra");
        p=run(d+"T19:00",t);ok(p.show.isEmpty(),"ertelenen görev saatinde yeniden çalmaz");
        p=run(d+"T19:35",t);eq(p.show.size(),1,"erteleme bitti");eq(p.snooze.length(),0,"erteleme temizlendi");eq(ReminderPlan.text("19:00",p.show.get(0).start,at(d+"T19:35")),"Saat 19:00 · 35 dakika geçti","yazısı");
        p=run(d+"T19:36",t);ok(p.show.isEmpty(),"erteleme bir kez");
        snooze.put("a@"+d+"T19:00",at(d+"T20:36"));p=run(d+"T19:40",new JSONObject(t.toString()).put("done",true));eq(p.next,ReminderPlan.NEVER,"tamamlanan ertelenmiş görev");eq(p.snooze.length(),0,"ertelemesi de gider");
        // Gece yarısını aşan erteleme
        fresh();JSONObject late=task("g",d,"23:45","");run(d+"T10:00",late);run(d+"T23:15",late);snooze.put("g@"+d+"T23:45",at("2027-01-06T00:40"));
        p=run("2027-01-06T00:40",late);eq(p.show.size(),1,"gece yarısından sonra");
        // Tekrarlı görev işaretlenmese de ertesi gün hatırlatır
        fresh();JSONObject r=task("r",d,"19:00","daily");p=run(d+"T10:00",r);eq(p.next,at(d+"T18:30"),"tekrar ilk gün");
        run(d+"T18:30",r);p=run(d+"T19:05",r);eq(p.next,at("2027-01-06T18:30"),"tekrar ertesi gün kurulu");
        p=run("2027-01-06T18:30",r);eq(p.show.size(),1,"ertesi gün göster");eq(p.show.get(0).day,"2027-01-06","ertesi günün adı");ok(p.cancel.contains("r@"+d+"T19:00"),"dünkü bildirim kalkar");
        p=run("2027-01-06T19:01",r);eq(p.next,at("2027-01-07T18:30"),"üçüncü gün");
        fresh();p=run("2027-01-09T09:00",task("h",d,"08:00","weekdays"));eq(p.next,at("2027-01-11T07:30"),"hafta içi cumartesi atlanır");
        // 1.8.0'ın sakladığı biçim: aynı anahtar, aynı değerler
        plan=new JSONObject().put("a@"+d+"T19:00",-1L);snooze=new JSONObject();p=run(d+"T18:45",t);ok(p.show.isEmpty(),"1.8.0'da gösterilmiş bildirim yinelenmez");
        plan=new JSONObject().put("a@"+d+"T19:00",at(d+"T18:30"));p=run(d+"T18:33",t);eq(p.show.size(),1,"1.8.0'da kurulmuş alarm çalar");
        // Bozuk kayıt diğerlerini engellemez
        fresh();p=run(d+"T10:00",task("x","2027-13-45","19:00","daily"),t);eq(p.next,at(d+"T18:30"),"bozuk tarih atlanır");
        eq(ReminderPlan.text("19:00",at(d+"T19:00"),at(d+"T18:30")),"Saat 19:00 · 30 dakika kaldı","kalan süre");eq(ReminderPlan.text("19:00",at(d+"T19:00"),at(d+"T19:02")),"Saat 19:00 · Vakti geldi","vakti");

        // Puan penceresi
        long day=Rating.DAY,now=1000*day;
        ok(Rating.due(now,now-7*day,5,8,0,0),"ilk istek");ok(!Rating.due(now,now-6*day,5,8,0,0),"yeni kurulum");ok(!Rating.due(now,now-30*day,4,8,0,0),"az kullanım");
        ok(!Rating.due(now,now-30*day,9,7,0,0),"az kayıt");ok(!Rating.due(now,now-300*day,99,99,now-119*day,1),"119 gün");ok(Rating.due(now,now-300*day,99,99,now-120*day,1),"120 gün");ok(!Rating.due(now,now-900*day,99,99,now-500*day,3),"en çok üç kez");
        System.out.println("PASS "+checks+" denetim");
    }
}
