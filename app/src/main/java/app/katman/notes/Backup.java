package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Defterin dosya yedeği. Yalnızca normal notlar ve görevler yazılır; gizli kasa, çöp kutusu, hesap bilgisi ve
 * eşitleme kuyruğu yedeğe girmez. Geri yükleme hiçbir kaydı silmez. Android'e bağlı değildir.
 */
final class Backup {
    static final int FORMAT=2;   // 2: içinde PDF olan yedek; eski sürümler PDF'li notu atlayacağı için güncelleme ister
    static final String[] KINDS={"notes","tasks"};
    private Backup(){}

    static String write(JSONObject book,String version,long now) throws Exception {
        JSONObject out=new JSONObject().put("app","MrNot").put("format",FORMAT).put("version",version).put("createdAt",now);
        boolean pdf=false;
        for(String kind:KINDS){
            JSONArray source=book.getJSONArray(kind),items=new JSONArray();
            for(int i=0;i<source.length();i++){JSONObject item=clean(kind,source.getJSONObject(i));if(item==null)continue;items.put(item);JSONArray f=DeskStore.filesOf(item);for(int k=0;k<f.length();k++)pdf|=f.getJSONObject(k).getString("type").equals("pdf");}
            out.put(kind,items);
        }
        return out.put("format",pdf?FORMAT:1).toString(1);
    }

    /** Dosyayı okur ve denetler. Okunamayan kayıtlar "skipped" altında sayılır, sessizce kaybolmaz. */
    static JSONObject read(String text) throws Exception {
        JSONObject file;
        try{
            Object root=new JSONTokener(text.startsWith("\uFEFF")?text.substring(1):text).nextValue();
            if(!(root instanceof JSONObject))throw new JSONException("kök");
            file=(JSONObject)root;
        }catch(JSONException e){throw new IllegalArgumentException(Dil.t("Bu dosya okunamadı. MrNot'un kaydettiği yedek dosyasını seç."));}
        if(!"MrNot".equals(file.optString("app"))||file.optInt("format",0)<1)throw new IllegalArgumentException(Dil.t("Bu dosya bir MrNot yedeği değil."));
        if(file.optInt("format")>FORMAT)throw new IllegalArgumentException(Dil.t("Bu yedek daha yeni bir MrNot sürümünden. Önce uygulamayı güncelle."));
        JSONObject out=new JSONObject();int skipped=0;
        for(String kind:KINDS){
            JSONArray source=file.optJSONArray(kind),items=new JSONArray();
            for(int i=0;source!=null&&i<source.length();i++){
                JSONObject raw=source.optJSONObject(i),item=raw==null?null:clean(kind,raw);
                if(item==null)skipped++;else items.put(item);
            }
            out.put(kind,items);
        }
        return out.put("skipped",skipped);
    }

    /** Yedekten deftere eklenecek ya da daha yeni olduğu için güncellenecek kayıtlar. */
    static final class Plan {
        int notes,tasks,updated,same,kept,skipped;
        final List<String> kinds=new ArrayList<>();
        final List<JSONObject> items=new ArrayList<>();
        int total(){return items.size();}
        /** Geri yüklenecek notların resim ve ses kimlikleri. */
        java.util.Set<String> media() throws Exception {
            java.util.Set<String> out=new java.util.HashSet<>();
            for(JSONObject item:items){JSONArray files=DeskStore.filesOf(item);for(int i=0;i<files.length();i++)out.add(files.getJSONObject(i).getString("id"));}
            return out;
        }
    }
    static Plan plan(JSONObject book,JSONObject backup) throws Exception {
        Plan p=new Plan();p.skipped=backup.optInt("skipped");
        java.util.Set<String> seen=new java.util.HashSet<>();
        for(String kind:KINDS){
            JSONArray source=backup.getJSONArray(kind),mine=book.getJSONArray(kind);
            for(int i=0;i<source.length();i++){
                JSONObject item=source.getJSONObject(i);String id=item.getString("id");
                if(!seen.add(id)){p.skipped++;continue;}
                int at=DeskStore.find(mine,id);
                if(at>=0){
                    JSONObject now=mine.getJSONObject(at);
                    if(equal(clean(kind,now),item)){p.same++;continue;}
                    if(stamp(now)>=stamp(item)){
                        // Not hesaptan indi ama resimleri yalnızca yedekte: yazıya dokunmadan ekleri geri koy.
                        // "files" alanı bir kez oluştuysa ekleri kullanıcı kaldırmış olabilir, o zaman karışma.
                        boolean files=!now.has("files")&&item.has("files"),cards=!now.has("cards")&&item.has("cards");   // kartlar da ekler gibidir
                        if(!files&&!cards){p.kept++;continue;}
                        JSONObject both=new JSONObject(now.toString());if(files)both.put("files",item.getJSONArray("files"));if(cards)both.put("cards",item.getJSONArray("cards"));item=both;
                    }
                    p.updated++;
                }else if(kind.equals("notes"))p.notes++;else p.tasks++;
                p.kinds.add(kind);p.items.add(item);
            }
        }
        return p;
    }
    private static long stamp(JSONObject o){return Math.max(o.optLong("updated"),o.optLong("completedAt"));}
    private static boolean equal(JSONObject a,JSONObject b) throws Exception {
        if(a==null||a.length()!=b.length())return false;
        for(java.util.Iterator<String> it=b.keys();it.hasNext();){String k=it.next();if(!a.has(k)||!a.get(k).toString().equals(b.get(k).toString()))return false;}
        return true;
    }

    /** Yalnızca bilinen alanları, uygulamanın ve bulut kurallarının sınırları içinde bırakır; uymuyorsa null. */
    static JSONObject clean(String kind,JSONObject raw){
        try{
            String id=string(raw,"id","",64),title=string(raw,"title","",kind.equals("notes")?140:180);
            if(!id.matches("[A-Za-z0-9_-]{1,64}"))return null;
            long created=raw.getLong("created"),updated=raw.optLong("updated",created);
            if(created<0||updated<0)return null;
            JSONObject o=new JSONObject().put("id",id).put("created",created).put("updated",updated).put("title",title);
            if(kind.equals("notes")){
                String body=string(raw,"body","",160000),draw=Drawing.clean(string(raw,"draw","",Drawing.MAX_CHARS));
                JSONArray source=raw.optJSONArray("files"),files=new JSONArray();
                for(int i=0;source!=null&&i<source.length()&&i<20;i++)files.put(DeskStore.cleanFile(source.getJSONObject(i)));
                if(title.isEmpty()&&body.isEmpty()&&draw.isEmpty()&&files.length()==0)return null;
                if(!draw.isEmpty())o.put("draw",draw);
                if(files.length()>0)o.put("files",files);
                JSONArray cards=Cards.clean(Cards.of(raw),false);if(cards.length()>0)o.put("cards",cards);
                return o.put("body",body).put("tag",string(raw,"tag","Genel",30)).put("color",Math.max(0,Math.min(4,raw.optInt("color",0)))).put("pin",raw.optBoolean("pin"));
            }
            if(title.trim().isEmpty())return null;
            String day=string(raw,"day","",10),time=string(raw,Repeat.TIME,"",5),repeat=string(raw,Repeat.FIELD,"",10);
            if(!day.isEmpty())LocalDate.parse(day);
            o.put("day",day).put("priority",Math.max(0,Math.min(2,raw.optInt("priority",1)))).put("done",raw.optBoolean("done"));
            if(raw.has("completedAt"))o.put("completedAt",Math.max(0,raw.getLong("completedAt")));
            if(!day.isEmpty()&&time.matches("([01][0-9]|2[0-3]):[0-5][0-9]"))o.put(Repeat.TIME,time);
            if(!day.isEmpty()&&!repeat.isEmpty()&&Repeat.valid(repeat))o.put(Repeat.FIELD,repeat);
            return o;
        }catch(Exception e){return null;}
    }
    private static String string(JSONObject o,String key,String fallback,int max){
        Object v=o.opt(key);if(v==null||v==JSONObject.NULL)return fallback;
        if(!(v instanceof String)||((String)v).length()>max)throw new IllegalArgumentException(key);
        return (String)v;
    }
}
