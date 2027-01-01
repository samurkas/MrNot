package app.katman.notes;

import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Tekrarlayan görevlerin takvim hesabı. Android'e bağlı değildir, bilgisayarda test edilir.
 *
 * Görevdeki "repeat" alanı: yok, "daily", "weekdays", "weekly" ya da "monthly-GG". Aylık tekrarda ayın günü
 * alanın içinde saklanır; böylece 31 Ocak'ta başlayan görev şubatta 28'ine, martta yine 31'ine düşer.
 */
final class Repeat {
    static final String FIELD="repeat", TIME="time";
    private Repeat(){}

    static boolean valid(String r){
        return r.isEmpty()||r.equals("daily")||r.equals("weekdays")||r.equals("weekly")||r.matches("monthly-(0[1-9]|[12][0-9]|3[01])");
    }

    /** Ekrandan gelen seçimi saklanacak değere çevirir. Gün değişmediyse aylık tekrarın eski günü korunur. */
    static String choose(String choice,LocalDate day,String oldRepeat,String oldDay){
        if(day==null||choice.isEmpty())return "";
        if(choice.startsWith("monthly")){
            if(oldRepeat.startsWith("monthly-")&&valid(oldRepeat)&&day.toString().equals(oldDay))return oldRepeat;
            return String.format(java.util.Locale.ROOT,"monthly-%02d",day.getDayOfMonth());
        }
        if(!valid(choice))throw new IllegalArgumentException(Dil.t("Tekrar seçeneği tanınmadı."));
        return choice;
    }

    /** Hafta içi tekrarı hafta sonuna denk gelirse ilk iş gününe kaydırır. */
    static LocalDate start(String repeat,LocalDate day){
        if(repeat.equals("weekdays"))while(weekend(day))day=day.plusDays(1);
        return day;
    }
    private static boolean weekend(LocalDate d){return d.getDayOfWeek()==DayOfWeek.SATURDAY||d.getDayOfWeek()==DayOfWeek.SUNDAY;}

    /** Verilen günden sonraki ilk tekrar günü. */
    static LocalDate after(String repeat,LocalDate day){
        switch(repeat){
            case "daily":return day.plusDays(1);
            case "weekdays":return start(repeat,day.plusDays(1));
            case "weekly":return day.plusWeeks(1);
            default:
                int anchor=Integer.parseInt(repeat.substring(8));
                LocalDate month=day.withDayOfMonth(1);
                // Elle ileri alınmamış gün, aynı ayın asıl gününden önce kalmış olabilir (28 Şubat için asıl gün 31).
                month=month.plusMonths(1);
                return month.withDayOfMonth(Math.min(anchor,month.lengthOfMonth()));
        }
    }

    /**
     * Görev tamamlanınca sıradaki gün: görevin gününden sonraki, vakti henüz geçmemiş ilk tekrar.
     * Dünkü görev bugün işaretlenirse bugünkü atlanmaz; saati geçmişse bir sonrakine geçilir.
     */
    static LocalDate next(String repeat,LocalDate day,String time,LocalDateTime now){
        LocalDate d=after(repeat,day);
        while(!due(d,time).isAfter(now))d=after(repeat,d);
        return d;
    }
    private static LocalDateTime due(LocalDate day,String time){
        if(!time.isEmpty())try{return day.atTime(LocalTime.parse(time));}catch(Exception ignored){}
        return day.plusDays(1).atStartOfDay();
    }

    /** Aynı görevi iki telefon da tamamlasa sıradaki görevin kimliği aynı olur, çift kayıt oluşmaz. */
    static String successorId(String id){
        return UUID.nameUUIDFromBytes(("mrnot-repeat:"+id).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * Tamamlanan tekrarlı görevden sıradakini üretir. Tekrar yoksa null döner.
     * occurrence: görev daha sonraki bir günün bildiriminden tamamlandıysa o gün; o günün tekrarı yeniden üretilmez.
     */
    static JSONObject successor(JSONObject task,String occurrence,LocalDateTime now,long millis) throws Exception {
        String repeat=task.optString(FIELD,""),day=task.optString("day","");
        if(repeat.isEmpty()||!valid(repeat)||day.isEmpty())return null;
        if(occurrence.compareTo(day)>0)day=occurrence;
        LocalDate next=next(repeat,LocalDate.parse(day),task.optString(TIME,""),now);
        if(next.getYear()>9999)return null;
        JSONObject fresh=new JSONObject(task.toString());
        fresh.remove("completedAt");
        return fresh.put("id",successorId(task.getString("id"))).put("day",next.toString()).put("done",false).put("created",millis).put("updated",millis);
    }

    /** Kendiliğinden oluşan ve kullanıcının hiç dokunmadığı görev; tamamlama geri alınınca kaldırılabilir. */
    static boolean untouched(JSONObject task){
        return !task.optBoolean("done")&&task.optLong("created")==task.optLong("updated");
    }
}
