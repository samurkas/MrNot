package app.katman.notes;

import org.json.*;
import java.nio.file.*;
import java.util.*;

/** Soru kartı ölçümü: -Dsorular dosyasındaki her not için asistandan kart ister ve denetimden geçenleri, geçmeyenleriyle birlikte yazar. İstek ve cevap dosyaları AskScore ile aynıdır. Doğruluğa elle bakılır. */
public final class CardScore {
    public static void main(String[] a) throws Exception {
        Path box=Path.of(System.getProperty("cevaplar"));Files.createDirectories(box);if(System.getProperty("sorular").startsWith("en-"))Dil.english("{}",Locale.US,true);
        Map<String,String> have=new HashMap<>();Path file=box.resolve("cevaplar.jsonl");if(Files.exists(file))for(String l:Files.readAllLines(file))if(!l.isBlank()){JSONObject o=new JSONObject(l);have.put(o.getString("no"),o.getString("cevap"));}
        List<String> missing=new ArrayList<>(),raw=new ArrayList<>();Set<String> listed=new HashSet<>();
        AskModel m=new AskModel(){public int limit(){return 6000;}
            public String complete(String job,String rules,String input) throws Exception{String no=UUID.nameUUIDFromBytes((rules+"\n"+input).getBytes("UTF-8")).toString(),r=have.get(no);if(r!=null){raw.add(r);return r;}if(listed.add(no))missing.add(new JSONObject().put("no",no).put("is",job).put("kurallar",rules).put("girdi",input).toString());throw new java.io.IOException("eksik");}};
        JSONArray notes=new JSONArray();
        for(String l:Files.readAllLines(Path.of(System.getProperty("asistan")).resolve(System.getProperty("sorular")))){if(l.startsWith("#"))continue;
            if(l.startsWith("== "))notes.put(new JSONObject().put("id","N"+notes.length()).put("title",l.substring(3)).put("body","").put("updated",0));else if(notes.length()>0){JSONObject n=notes.getJSONObject(notes.length()-1);n.put("body",(n.getString("body")+"\n"+l).trim());}}
        int shown=0,made=0,empty=0,part=Integer.getInteger("dilim",0),parts=Integer.getInteger("dilimler",1);
        for(int i=0;i<notes.length();i++){if(i%parts!=part)continue;JSONObject n=notes.getJSONObject(i),r;raw.clear();
            // İkinci tur: eklenen kartlardan sonra yenileri istenince yineleniyor mu?
            for(int turn=0;turn<2;turn++){
                try{r=Ask.run(m,notes,new JSONArray(),new JSONObject().put("kind","kart").put("noteId",n.getString("id")),AskBench.NOW,AskBench.ZONE,null);}catch(java.io.IOException e){break;}
                JSONArray cards=r.optJSONArray("cards");int all=0;for(String x:raw)try{all+=Ask.parse(x).optJSONArray("kartlar").length();}catch(Exception e){System.out.println("  BOZUK "+x);}
                System.out.println("## "+n.getString("title")+" tur "+(turn+1)+": "+r.getString("state")+", modelin yazdığı "+all+", gösterilen "+(cards==null?0:cards.length()));
                Set<String> kept=new HashSet<>();for(int k=0;cards!=null&&k<cards.length();k++){JSONObject c=cards.getJSONObject(k);kept.add(c.getString("q"));System.out.println("  + "+c.getString("q")+" → "+c.getString("a"));}
                for(String x:raw)try{JSONArray w=Ask.parse(x).getJSONArray("kartlar");for(int k=0;k<w.length();k++){JSONObject c=w.getJSONObject(k);if(!kept.contains(c.getString("soru").trim()))System.out.println("  - "+c.getString("soru")+" → "+c.getString("cevap")+"   ["+c.getString("alinti")+"]");}}catch(Exception e){}
                made+=all;shown+=cards==null?0:cards.length();if(cards==null||cards.length()==0){empty++;break;}raw.clear();
                n.put("cards",Cards.clean(new JSONArray(cards.toString()),false));
            }
        }
        Files.write(box.resolve("istekler.jsonl"),missing);System.out.println("Toplam: modelin yazdığı "+made+", gösterilen "+shown+", kartsız tur "+empty+". Eksik istek "+missing.size());
    }
}
