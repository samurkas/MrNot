package app.katman.notes;

import org.json.*;
import java.nio.file.*;
import java.util.*;

/**
 * Seçilen modeli deneme sorularıyla puanlar. Model burada çağrılmaz: gereken istekler -Dcevaplar klasöründe istekler.jsonl'e yazılır,
 * cevaplar aynı "no" ile cevaplar.jsonl'e konur ({"no":"..","cevap":".."}), program yeniden çalıştırılır. "eksik 0" olunca sonuç kesindir.
 */
public final class AskScore {
    public static void main(String[] a) throws Exception {
        Path dir=Path.of(System.getProperty("asistan")),box=Path.of(System.getProperty("cevaplar"));AskBench.load(dir);Files.createDirectories(box);
        Map<String,String> have=new HashMap<>();Path file=box.resolve("cevaplar.jsonl");if(Files.exists(file))for(String l:Files.readAllLines(file))if(!l.isBlank()){JSONObject o=new JSONObject(l);have.put(o.getString("no"),o.getString("cevap"));}
        List<String> missing=new ArrayList<>();Set<String> listed=new HashSet<>();
        AskModel m=new AskModel(){public int limit(){return 6000;}
            public String complete(String job,String rules,String input) throws Exception{String no=UUID.nameUUIDFromBytes((rules+"\n"+input).getBytes("UTF-8")).toString(),r=have.get(no);if(r!=null)return r;if(listed.add(no))missing.add(new JSONObject().put("no",no).put("is",job).put("kurallar",rules).put("girdi",input).toString());throw new java.io.IOException("eksik");}};
        // Önce denetim adımı kapalıyken, sonra uygulamadaki gibi açıkken puanlanır.
        for(boolean verify:new boolean[]{false,true}){Ask.verify=verify;
            int[] n=new int[9];StringBuilder bad=new StringBuilder();   // 0 sor,1 doğru,2 kaynak doğru,3 bulamadı,4 yanlış,5 yok,6 yok doğru,7 öteki,8 öteki doğru
            int line=0,part=Integer.getInteger("dilim",0),parts=Integer.getInteger("dilimler",1);   // büyük set birkaç makineye bölünebilir
            for(String l:Files.readAllLines(dir.resolve(System.getProperty("sorular","sorular.txt")))){if(l.startsWith("#")||l.isBlank()||line++%parts!=part)continue;String[] p=l.split("\\|",-1);
                boolean q=Arrays.asList("sor","yok","tuzak").contains(p[0]);JSONObject r;
                try{r=Ask.run(m,AskBench.notes,AskBench.tasks,new JSONObject().put("kind",q?"sor":p[0]).put("question",q?p[1]:p[2]).put("noteId",q?"":p[1]),AskBench.NOW,AskBench.ZONE,null);}catch(java.io.IOException e){continue;}
                StringBuilder t=new StringBuilder(r.optString("text"));JSONArray x=r.optJSONArray("lines");for(int i=0;x!=null&&i<x.length();i++)t.append('\n').append(x.getString(i));x=r.optJSONArray("tasks");for(int i=0;x!=null&&i<x.length();i++)t.append('\n').append(x.getJSONObject(i).getString("title")+" "+x.getJSONObject(i).getString("day"));
                boolean said=r.optString("state").equals("cevap");
                if(r.optString("state").equals("liste")){said=true;x=r.getJSONArray("near");for(int i=0;i<x.length();i++)t.append('\n').append(x.getJSONObject(i).getString("title")).append(": ").append(x.getJSONObject(i).getString("line"));}
                String text=SmartDate.fold(t.toString());boolean right=said;
                for(String need:p[3].split(";")){if(need.isEmpty())continue;boolean any=false;for(String w:need.split("/"))any|=text.contains(w);right&=any;}
                for(String no:p[4].split(";"))if(!no.isEmpty()&&text.contains(no))right=false;
                List<String> from=new ArrayList<>();x=r.optString("state").equals("liste")?r.getJSONArray("near"):r.optJSONArray("sources");for(int i=0;x!=null&&i<x.length();i++)from.add(x.getJSONObject(i).getString("id"));
                if(p[0].equals("yok")){n[5]++;if(!said)n[6]++;else bad.append("  UYDURMA  ").append(p[1]).append(" → ").append(t).append('\n');}
                else if(p[0].equals("sor")){n[0]++;if(right)n[1]++;else if(!said){n[3]++;bad.append("  BULAMADI ").append(p[1]).append('\n');}else{n[4]++;bad.append("  YANLIŞ   ").append(p[1]).append(" → ").append(t).append('\n');}
                    if(said&&!from.isEmpty()&&from.stream().anyMatch(id->(","+p[2].replace('/',',')+",").contains(","+id+",")))n[2]++;}
                else{n[7]++;if(right)n[8]++;else bad.append("  ").append(p[0].toUpperCase(Locale.ROOT)).append(' ').append(p[1]).append(" → ").append(t).append('\n');}
            }
            if(verify)Files.write(box.resolve("istekler.jsonl"),missing);
            if(verify||Boolean.getBoolean("ikisi"))System.out.print(bad);
            System.out.printf(Locale.ROOT,"%s: cevabı olan %d soru: doğru %d, doğru kaynak %d, cevap verilmedi %d, yanlış %d. Cevabı olmayan %d soru: uydurmayan %d. Tuzak, özet, düzeltme, plan %d: doğru %d. Eksik istek %d%n",verify?"Denetimli":"Denetimsiz",n[0],n[1],n[2],n[3],n[4],n[5],n[6],n[7],n[8],missing.size());
        }
    }
}
