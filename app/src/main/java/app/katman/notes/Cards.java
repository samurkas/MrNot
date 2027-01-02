package app.katman.notes;

import org.json.*;

/**
 * Notun soru kartları. Notun "cards" alanında durur: [{"id":"..","q":"soru","a":"cevap","n":bilme sayısı,"d":"sıradaki gün"},...]
 * Ekler gibi yalnızca bu telefonda ve yedekte kalır, hesaba gönderilmez. Android'e bağlı değildir.
 */
final class Cards {
    static final int MAX=100,MAX_LEVEL=6;
    private Cards(){}
    static JSONArray of(JSONObject note){JSONArray a=note.optJSONArray("cards");return a==null?new JSONArray():a;}
    /** Ekrandan ya da yedekten gelen kartları denetler. Ekrandan gelende hata söylenir, yedekte bozuk kart atlanır. */
    static JSONArray clean(JSONArray in,boolean strict) throws JSONException {
        JSONArray out=new JSONArray();java.util.Set<String> seen=new java.util.HashSet<>();
        if(strict&&in.length()>MAX)throw new IllegalArgumentException(Dil.t("Bir nota en çok {0} kart eklenebilir.",MAX));
        for(int i=0;i<in.length()&&out.length()<MAX;i++){
            JSONObject c=in.optJSONObject(i);if(c==null)continue;
            String id=c.optString("id"),q=c.optString("q").trim(),a=c.optString("a").trim(),d=c.optString("d");
            if(q.isEmpty()||a.isEmpty()){if(strict)throw new IllegalArgumentException(Dil.t("Soruyu ve cevabı yaz."));continue;}
            if(q.length()>300||a.length()>600){if(strict)throw new IllegalArgumentException(Dil.t("Metin izin verilen uzunluğu aşıyor."));continue;}
            if(!id.matches("[A-Za-z0-9_-]{1,40}")||!seen.add(id)){id=java.util.UUID.randomUUID().toString();seen.add(id);}
            try{if(!d.isEmpty())java.time.LocalDate.parse(d);}catch(java.time.format.DateTimeParseException e){d="";}
            out.put(new JSONObject().put("id",id).put("q",q).put("a",a).put("n",Math.max(0,Math.min(MAX_LEVEL,c.optInt("n")))).put("d",d));
        }
        return out;
    }
}
