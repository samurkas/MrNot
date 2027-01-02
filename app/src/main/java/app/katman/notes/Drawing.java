package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Kalemle çizim. Resim olarak değil, çizgilerin noktaları olarak saklanır; bu yüzden birkaç KB tutar ve notla
 * birlikte eşitlenebilir. Notun "draw" alanı metindir:
 * [{"v":1,"p":"kareli","h":[[renk,kalınlık,"noktalar"],...],"s":[...aynısı...]},...]
 * p kâğıt türü (yoksa boş), h fosforlu kalem çizgileri (mürekkebin altına çizilir), s mürekkep. 2.1 ve öncesi p ile h'yi atlar.
 * Tuval 1000 x 1400 birimdir. Noktalar bir öncekine göre fark olarak, assets/draw.js ile aynı biçimde kodlanır.
 */
final class Drawing {
    static final int WIDTH=1000,HEIGHT=1400,COLORS=6,MARKS=4,MAX_DRAWINGS=10,MAX_CHARS=200000;
    private static final String CODE="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    static final java.util.Set<String> PAPERS=java.util.Set.of("cizgili","kareli","noktali");
    private Drawing(){}

    static final class Stroke {int color,width;int[] xy;boolean mark;}

    static int[] decode(String s){
        List<Integer> v=new ArrayList<>();int value=0,shift=0;
        for(int i=0;i<s.length();i++){
            int c=CODE.indexOf(s.charAt(i));if(c<0||shift>25)throw new IllegalArgumentException(Dil.t("Çizim okunamadı."));
            value|=(c&31)<<shift;
            if((c&32)!=0)shift+=5;else{v.add((value>>>1)^-(value&1));value=0;shift=0;}
        }
        if(shift!=0||v.size()<2||v.size()%2!=0)throw new IllegalArgumentException(Dil.t("Çizim okunamadı."));
        int[] xy=new int[v.size()];int x=0,y=0;
        for(int i=0;i<xy.length;i+=2){
            x+=v.get(i);y+=v.get(i+1);
            if(x<0||x>WIDTH||y<0||y>HEIGHT)throw new IllegalArgumentException(Dil.t("Çizim okunamadı."));
            xy[i]=x;xy[i+1]=y;
        }
        return xy;
    }
    /** Çizim sırasıyla: önce fosforlu, sonra mürekkep. */
    static List<Stroke> strokes(JSONObject drawing) throws Exception {
        if(drawing.optInt("v")!=1)throw new IllegalArgumentException(Dil.t("Çizim okunamadı."));
        List<Stroke> out=new ArrayList<>();if(drawing.has("h"))read(drawing.getJSONArray("h"),true,out);read(drawing.getJSONArray("s"),false,out);
        return out;
    }
    private static void read(JSONArray rows,boolean mark,List<Stroke> out) throws Exception {
        for(int i=0;i<rows.length();i++){
            JSONArray r=rows.getJSONArray(i);Stroke s=new Stroke();s.color=r.getInt(0);s.width=r.getInt(1);s.xy=decode(r.getString(2));s.mark=mark;
            if(s.color<0||s.color>=(mark?MARKS:COLORS)||s.width<1||s.width>60)throw new IllegalArgumentException(Dil.t("Çizim okunamadı."));
            out.add(s);
        }
    }
    static String paper(JSONObject drawing){String p=drawing.optString("p");return PAPERS.contains(p)?p:"";}
    /** Alanı baştan sona denetler; boş çizimleri atar. Geçersizse hata verir. */
    static String clean(String draw) throws Exception {
        if(draw==null||draw.isEmpty())return "";
        if(draw.length()>MAX_CHARS)throw new IllegalArgumentException(Dil.t("Bu nottaki çizimler çok ayrıntılı. Yeni bir not aç."));
        JSONArray all=new JSONArray(draw),out=new JSONArray();
        for(int i=0;i<all.length();i++){
            JSONObject d=all.getJSONObject(i);if(strokes(d).isEmpty())continue;
            JSONObject page=new JSONObject().put("v",1);if(!paper(d).isEmpty())page.put("p",paper(d));
            if(d.has("h")&&d.getJSONArray("h").length()>0)page.put("h",d.getJSONArray("h"));
            out.put(page.put("s",d.getJSONArray("s")));
        }
        if(out.length()>MAX_DRAWINGS)throw new IllegalArgumentException(Dil.t("Bir nota en çok {0} çizim eklenebilir.",MAX_DRAWINGS));
        return out.length()==0?"":out.toString();
    }
    static int count(String draw){try{return draw.isEmpty()?0:new JSONArray(draw).length();}catch(Exception e){return 0;}}
}
