package app.katman.notes;

import org.json.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/** Uydurma defterdeki 100 soruda doğru not ve görevlerin bulunma oranı. Defteri ve soruları Claude yazdı. */
public final class AskBench {
    static final LocalDateTime NOW=LocalDateTime.parse("2027-01-13T10:00");static final ZoneId ZONE=ZoneId.of("Europe/Istanbul");
    static final JSONArray notes=new JSONArray(),tasks=new JSONArray();static JSONObject vault;
    /** Soru dosyasının adı "en-" ile başlıyorsa İngilizce defter ve kurallar kullanılır. */
    static boolean en(){return System.getProperty("sorular","").startsWith("en-");}
    static void load(Path dir) throws Exception {
        if(en())Dil.english("{}",Locale.US,true);
        for(String l:Files.readAllLines(dir.resolve(en()?"en-defter.txt":"defter.txt"))){if(l.startsWith("#")||l.isBlank())continue;String[] p=l.split("\\|",-1);
            if(p[0].startsWith("G")){JSONObject t=new JSONObject().put("id",p[0]).put("day",p[1]).put("priority",Integer.parseInt(p[3])).put("done",p[4].equals("1")).put("title",p[6]);if(!p[2].isEmpty())t.put("time",p[2]);if(!p[5].isEmpty())t.put("repeat",p[5]);tasks.put(t);}
            else{JSONObject n=new JSONObject().put("id",p[0]).put("updated",LocalDate.parse(p[1]).atTime(12,0).atZone(ZONE).toInstant().toEpochMilli()).put("tag",p[2]).put("title",p[3]).put("body",p[4].replace("\\n","\n"));if(p[0].startsWith("K"))vault=n;else notes.put(n);}}
    }
    static boolean covered(String need,Collection<String> got){for(String all:need.split(",")){boolean any=false;for(String x:all.split("/"))any|=got.contains(x);if(!any)return false;}return true;}
    public static void main(String[] a) throws Exception {
        Path dir=Path.of(System.getProperty("asistan"));load(dir);int want=0,ok=0,first=0,sent=0,asked=0,empty=0,none=0;long t0=System.nanoTime();
        for(String l:Files.readAllLines(dir.resolve(System.getProperty("sorular","sorular.txt")))){if(l.startsWith("#")||l.isBlank())continue;String[] p=l.split("\\|",-1);
            if(!Arrays.asList("sor","yok","tuzak").contains(p[0]))continue;
            List<AskSearch.Hit> h=AskSearch.find(notes,tasks,p[1],"",Collections.emptyList(),NOW,ZONE);List<String> ids=new ArrayList<>();for(AskSearch.Hit x:h)ids.add(x.id());
            asked++;sent+=ids.size();if(p[0].equals("yok")){none++;if(ids.isEmpty())empty++;continue;}if(p[2].isEmpty())continue;
            want++;boolean good=covered(p[2],ids);if(good)ok++;else System.out.println("  EKSİK "+p[1]+"  gereken "+p[2]+"  bulunan "+ids);
            if(!ids.isEmpty()&&(","+p[2].replace('/',',')+",").contains(","+ids.get(0)+","))first++;
        }
        System.out.printf(Locale.ROOT,"%d sorunun %d tanesinde gereken kayıtların hepsi bulundu (%%%.0f), ilk sırada %d. Soru başına ortalama %.1f kayıt. Cevabı olmayan %d sorunun %d tanesinde hiç kayıt yok. %.0f ms/soru%n",want,ok,100.0*ok/want,first,1.0*sent/asked,none,empty,(System.nanoTime()-t0)/1e6/asked);
        if(ok*10<want*9)throw new AssertionError("Bulma oranı %90'ın altında");
    }
}
