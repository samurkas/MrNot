package app.katman.notes;

import java.time.LocalDateTime;
import java.util.regex.Pattern;
import org.json.*;

/** İngilizce akıllı öneriler: gün, saat ve tekrar DateEn'den, etiket ve öncelik açık sözlerden. Türkçe model İngilizcede kullanılmaz. Android'e bağlı değildir. */
final class SmartEn {
    private SmartEn(){}
    private static final Pattern SCHOOL=of("homework|assignment|essay|exam|midterm|quiz|lecture|professor|thesis|dissertation|coursework|semester|campus|study group|lab report|textbook|study for"),
        WORK=of("client|boss|colleague|coworker|invoice|standup|stand-up|quarterly|sprint|deploy|payroll|timesheet|stakeholder|onboarding|job interview|work meeting|team meeting|customer|presentation to|report to|shift at"),
        PERSONAL=of("mom|mum|dad|grandma|grandpa|dentist|doctor|vet|groceries|laundry|gym|haircut|birthday|rent|dishes|pharmacy|medicine|workout|yoga|anniversary|vacuum|kids|passport"),
        IDEA=of("idea|app idea|business idea|brainstorm|what if"),URGENT=of("urgent|urgently|asap|as soon as possible|important|very important|critical|top priority|deadline|don't be late|can't miss"),LOW=of("sometime|some day|someday|maybe|no rush|not urgent|when i have time|if i have time|low priority");
    private static Pattern of(String s){return Pattern.compile("(?i)\\b(?:"+s+")\\b");}
    static JSONObject suggest(String text,LocalDateTime now,String day) throws JSONException {
        SmartDate.When w=DateEn.read(text,now,day);String tag="Genel";int n=0;
        for(Object[] p:new Object[][]{{SCHOOL,"Okul"},{WORK,"İş"},{PERSONAL,"Kişisel"},{IDEA,"Fikir"}})if(((Pattern)p[0]).matcher(text).find()){n++;if(n==1)tag=(String)p[1];}
        boolean low=LOW.matcher(text).find(),high=!low&&URGENT.matcher(text).find();
        return new JSONObject().put("day",w.day).put("time",w.time).put("rest",w.rest).put("repeat",w.repeat).put("tag",tag).put("tagSure",n==1?0.95:0).put("priority",low?0:high?2:1).put("prioritySure",low||high?0.9:0);
    }
}
