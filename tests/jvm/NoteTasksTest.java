package app.katman.notes;

import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/** 50 örnek notla "nottan görev" ölçümü ve tekrar ifadeleri. Notları Claude yazdı; gerçek notlarda sonuç farklı olabilir. */
public final class NoteTasksTest {
    static final LocalDateTime NOW=LocalDateTime.parse("2026-12-28T10:00");   // pazartesi
    public static void main(String[] a) throws Exception {
        if(System.getProperty("notlar").contains("en-")){Dil.english("{}",Locale.US,true);measure(null);return;}
        SmartTask model;try(InputStream in=new FileInputStream(System.getProperty("model"))){model=new SmartTask(in);}
        // bölme
        eq(NoteTasks.split("Dr. Ayşe ile görüş. Saat 9.30'da çık!\n- süt al\n2) 15.01.2027 sunum\n"),"[Dr. Ayşe ile görüş., Saat 9.30'da çık!, süt al, 15.01.2027 sunum]");
        // tekrar ifadeleri
        String[][] rep={{"her salı 19:00 spor","weekly 2026-12-29 19:00 Spor"},{"her gün 8'de ilaç iç","daily 2026-12-29 08:00 İlaç iç"},{"her akşam kitap oku","daily 2026-12-28  Kitap oku"},
            {"hafta içi her gün 7'de uyan","weekdays 2026-12-29 07:00 Uyan"},{"her ayın 15'inde kira öde","monthly-15 2027-01-15  Kira öde"},{"her cuma ders çalış","weekly 2027-01-01  Ders çalış"},{"yarın 9'da toplantı"," 2026-12-29 09:00 Toplantı"}};
        int right=0;for(String[] r:rep){SmartDate.When w=SmartDate.of(r[0],model.read(r[0]).spans,NOW,"");String got=w.repeat+" "+w.day+" "+w.time+" "+w.rest;boolean ok=got.equals(r[1]);if(ok)right++;else{StringBuilder s=new StringBuilder();for(SmartTask.Span x:model.read(r[0]).spans)s.append(x.type+"="+x.text+"; ");System.out.println("  tekrar farklı: "+r[0]+" -> ["+got+"] beklenen ["+r[1]+"]  "+s);}}
        System.out.println("Tekrar ifadeleri: "+right+"/"+rep.length);
        measure(model);
    }
    private static void measure(SmartTask model) throws Exception {
        int found=0,good=0,want=0,exact=0;long t=System.nanoTime();int notes=0;
        for(String block:Files.readString(Path.of(System.getProperty("notlar"))).split("\n===\n")){
            notes++;List<String> expected=new ArrayList<>();StringBuilder text=new StringBuilder();
            for(String l:block.split("\n"))if(l.startsWith("@"))expected.add(l.substring(1).trim());else text.append(l).append('\n');
            want+=expected.size();JSONArray out=NoteTasks.find(model,text.toString(),NOW,()->false);
            for(int i=0;i<out.length();i++){JSONObject o=out.getJSONObject(i);found++;String key=o.getString("day")+" "+o.getString("time")+(o.getString("repeat").isEmpty()?"":" "+o.getString("repeat"));
                String hit=null;for(String e:expected){String word=e.substring(e.indexOf('|')+1).trim();if(SmartDate.fold(o.getString("title")).contains(SmartDate.fold(word))){hit=e;break;}}
                if(hit==null){System.out.println("  FAZLA  "+key+" | "+o.getString("title"));continue;}
                good++;expected.remove(hit);if(hit.substring(0,hit.indexOf('|')).trim().replaceAll(" +"," ").equals(key.trim().replaceAll(" +"," ")))exact++;else System.out.println("  TARİH  "+key+" | "+o.getString("title")+"   beklenen "+hit);}
            for(String e:expected)System.out.println("  EKSİK  "+e);
        }
        System.out.printf(Locale.ROOT,"%d not: %d bulundu, %d gerçekten görev (%%%.0f), %d görevin %d tanesi yakalandı (%%%.0f), tarihi de doğru %d. Süre %.1f sn%n",notes,found,good,100.0*good/found,want,good,100.0*good/want,exact,(System.nanoTime()-t)/1e9);
        if(good*10<found*9)throw new AssertionError("Doğruluk %90'ın altında");
    }
    static void eq(Object a,String b){if(!a.toString().equals(b))throw new AssertionError(a+" / "+b);}
}
