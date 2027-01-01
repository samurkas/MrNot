package app.katman.notes;
import org.json.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
/** Uydurma konuşmalarla sesle plan ölçümü: görev, not, gün ve saat ayrı sayılır. -Dset=gelistirme.txt ya da olcme.txt */
public final class PlanTalkTest {
    static boolean in(String text,String roots){String f=SmartDate.fold(text);for(String r:roots.trim().split(" "))if(!r.isEmpty()&&!f.contains(r))return false;return true;}
    public static void main(String[] a) throws Exception {
        Dil.en=System.getProperty("set","").startsWith("en-");Dil.monthFirst=Dil.en;
        PlanTalk.read("ayın 99 toplantı var ayın 2027 sunum",LocalDateTime.parse("2027-01-06T21:00"));   // bir zamanlar sonsuz döngüye giriyordu
        int say=0,whole=0,tw=0,tf=0,tx=0,dw=0,dr=0,hr=0,nw=0,nf=0,nx=0;
        for(String l:Files.readAllLines(Path.of(System.getProperty("sesplan"),System.getProperty("set","gelistirme.txt")))){
            if(l.startsWith("#")||l.isBlank())continue;String[] p=l.split(" => ");say++;boolean ok=true;
            List<JSONObject> got=new ArrayList<>();JSONArray r=PlanTalk.hear(p[0],LocalDateTime.parse("2027-01-06T21:00"));for(int i=0;i<r.length();i++)got.add(r.getJSONObject(i));
            for(String e:p[1].split(" ; ")){String[] x=e.trim().split("\\|",-1);boolean task=x[0].equals("G");if(task)tw++;else nw++;JSONObject hit=null;
                for(JSONObject o:got)if(o.getString("kind").equals(task?"task":"note")&&in(task?o.getString("title"):o.getString("body"),x[x.length-1])&&(hit==null||task&&("2027-"+x[1]).equals(o.getString("day"))&&!("2027-"+x[1]).equals(hit.getString("day"))))hit=o;
                if(hit==null){ok=false;continue;}got.remove(hit);
                if(task){tf++;if((x[1].isEmpty()?"":"2027-"+x[1]).equals(hit.getString("day")))dr++;else ok=false;if(x[2].equals(hit.getString("time")))hr++;else ok=false;}else nf++;}
            for(JSONObject o:got){ok=false;if(o.getString("kind").equals("task"))tx++;else nx++;}
            if(ok)whole++;if(!ok||Boolean.getBoolean("hepsi")){System.out.println((ok?"   ":"XX ")+p[0]+"\n      beklenen "+p[1]);for(int i=0;i<r.length();i++){JSONObject o=r.getJSONObject(i);System.out.println("      -> "+(o.getString("kind").equals("task")?o.getString("day")+" "+o.getString("time")+" "+o.getString("repeat")+" | "+o.getString("title"):"NOT | "+o.getString("body").replace("\n"," / ")));}}
        }
        System.out.printf("%s: %d konuşma, %d tanesi eksiksiz. Görev %d/%d (fazla %d), bulunanlarda gün %d, saat %d. Not %d/%d (fazla %d)%n",System.getProperty("set","gelistirme.txt"),say,whole,tf,tw,tx,dr,hr,nf,nw,nx);
    }
}
