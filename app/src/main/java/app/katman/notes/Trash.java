package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Çöp kutusu: silinen kayıtlar bu telefonda 30 gün durur. Buluttan hemen silinir, çöp kutusu eşitlenmez;
 * böylece eski sürüm kullanan başka bir telefonda silinen not yeniden görünmez.
 * Kayıt biçimi: {"kind":"notes|tasks","deletedAt":ms,"item":{...}}
 */
final class Trash {
    static final long DAY=24L*60*60*1000, KEEP=30*DAY;
    private Trash(){}

    static JSONArray of(JSONObject book) throws Exception {
        if(!book.has("trash"))book.put("trash",new JSONArray());
        return book.getJSONArray("trash");
    }
    static void add(JSONArray trash,String kind,JSONObject item,long now) throws Exception {
        take(trash,item.getString("id"));
        trash.put(new JSONObject().put("kind",kind).put("deletedAt",now).put("item",new JSONObject(item.toString())));
    }
    static int find(JSONArray trash,String id) throws Exception {
        for(int i=0;i<trash.length();i++)if(id.equals(trash.getJSONObject(i).getJSONObject("item").getString("id")))return i;
        return -1;
    }
    /** Kaydı çöp kutusundan çıkarıp döndürür, yoksa null. */
    static JSONObject take(JSONArray trash,String id) throws Exception {
        int i=find(trash,id);if(i<0)return null;
        JSONObject row=trash.getJSONObject(i);trash.remove(i);return row;
    }
    /** Süresi dolanları kalıcı olarak siler; bir şey silindiyse true. */
    static boolean purge(JSONArray trash,long now) throws Exception {
        boolean changed=false;
        for(int i=trash.length()-1;i>=0;i--)if(now-trash.getJSONObject(i).getLong("deletedAt")>=KEEP){trash.remove(i);changed=true;}
        return changed;
    }
    /** Ekranda gösterilecek kısa liste, en son silinen üstte. Notun tamamı arayüze taşınmaz. */
    static JSONArray list(JSONArray trash,long now) throws Exception {
        JSONArray out=new JSONArray();
        for(int i=trash.length()-1;i>=0;i--){
            JSONObject row=trash.getJSONObject(i),item=row.getJSONObject("item");
            long left=row.getLong("deletedAt")+KEEP-now;if(left<=0)continue;
            String title=item.optString("title"),body=item.optString("body").trim();
            if(title.isEmpty())title=body.split("\n",2)[0];
            out.put(new JSONObject().put("id",item.getString("id")).put("kind",row.getString("kind"))
                .put("title",title.substring(0,Math.min(90,title.length()))).put("days",Math.min(30,(left+DAY-1)/DAY)));
        }
        return out;
    }
}
