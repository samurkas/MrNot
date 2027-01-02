package app.katman.notes;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Üstüne yazılmış PDF'yi paylaşmak için yeni bir PDF yazar: her sayfa bir JPEG resim, üstünde çizgiler. Sayfalar sırayla yazılır,
 * hepsi birden bellekte durmaz. Sayfadaki yazı resme dönüştüğü için yeni dosyada seçilemez. Android'e bağlı değildir.
 */
final class PdfWrite {
    private static final int[] INKS={0x1f2b26,0x2464c4,0xcf3f34,0x22804f,0xd98a12,0x8446b8},MARKS={0xf2cf1d,0x63cf72,0xff86b6,0x62b5f4};
    private final OutputStream out;private long at;private final java.util.List<Long> where=new java.util.ArrayList<>();private final StringBuilder kids=new StringBuilder();private int pages;
    /** 1 katalog, 2 sayfa listesi, 3 fosforlu kalemin saydamlığı; sonra sayfa başına üç nesne. */
    PdfWrite(OutputStream out) throws IOException {this.out=out;put("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");object(3,"<</Type/ExtGState/CA 0.45>>");}
    private void put(String s) throws IOException {put(s.getBytes(StandardCharsets.ISO_8859_1));}
    private void put(byte[] b) throws IOException {out.write(b);at+=b.length;}
    private void mark(int no){while(where.size()<=no)where.add(0L);where.set(no,at);}
    private void object(int no,String body) throws IOException {mark(no);put(no+" 0 obj\n"+body+"\nendobj\n");}
    private void stream(int no,String head,byte[] data) throws IOException {mark(no);put(no+" 0 obj\n<<"+head+"/Length "+data.length+">>\nstream\n");put(data);put("\nendstream\nendobj\n");}
    private static String n(double v){String s=String.format(Locale.ROOT,"%.2f",v);return s.endsWith(".00")?s.substring(0,s.length()-3):s;}

    /** Çizim sayfasının birimleri: en çok 1000 x 1400'e sığan, sayfayla aynı oranda kutu. assets/draw.js ile aynıdır. */
    static double[] box(double w,double h){double k=Math.min(Drawing.WIDTH/w,Drawing.HEIGHT/h);return new double[]{w*k,h*k};}
    void page(byte[] jpeg,int pixelW,int pixelH,float w,float h,List<Drawing.Stroke> ink) throws IOException {
        int no=4+3*pages++;kids.append(no).append(" 0 R ");double k=w/box(w,h)[0];
        StringBuilder c=new StringBuilder("q "+n(w)+" 0 0 "+n(h)+" 0 0 cm /I Do Q\n");
        if(!ink.isEmpty())c.append("q ").append(String.format(Locale.ROOT,"%.5f 0 0 %.5f 0 %.3f cm 1 J 1 j\n",k,-k,h));
        for(Drawing.Stroke s:ink){int rgb=(s.mark?MARKS:INKS)[s.color];
            c.append("q ").append(s.mark?"/M gs ":"").append(String.format(Locale.ROOT,"%.3f %.3f %.3f RG %d w\n",(rgb>>16&255)/255.0,(rgb>>8&255)/255.0,(rgb&255)/255.0,s.width));path(c,s.xy);c.append("S Q\n");}
        if(!ink.isEmpty())c.append("Q\n");
        object(no,"<</Type/Page/Parent 2 0 R/MediaBox[0 0 "+n(w)+" "+n(h)+"]/Resources<</XObject<</I "+(no+1)+" 0 R>>/ExtGState<</M 3 0 R>>>>/Contents "+(no+2)+" 0 R>>");
        stream(no+1,"/Type/XObject/Subtype/Image/Width "+pixelW+"/Height "+pixelH+"/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode",jpeg);
        stream(no+2,"",c.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
    /** Ekrandaki yumuşak çizginin aynısı; PDF'de ikinci derece eğri olmadığı için üçüncü dereceye çevrilir. */
    private static void path(StringBuilder c,int[] p){
        double x=p[0],y=p[1];c.append(n(x)).append(' ').append(n(y)).append(" m ");
        if(p.length==2){c.append(n(x+.1)).append(' ').append(n(y)).append(" l ");return;}
        for(int i=2;i<p.length-2;i+=2){double qx=p[i],qy=p[i+1],ex=(p[i]+p[i+2])/2.0,ey=(p[i+1]+p[i+3])/2.0;
            c.append(n(x+2*(qx-x)/3)).append(' ').append(n(y+2*(qy-y)/3)).append(' ').append(n(ex+2*(qx-ex)/3)).append(' ').append(n(ey+2*(qy-ey)/3)).append(' ').append(n(ex)).append(' ').append(n(ey)).append(" c ");x=ex;y=ey;}
        c.append(p[p.length-2]).append(' ').append(p[p.length-1]).append(" l ");
    }
    void end() throws IOException {
        object(1,"<</Type/Catalog/Pages 2 0 R>>");object(2,"<</Type/Pages/Count "+pages+"/Kids["+kids.toString().trim()+"]>>");
        long table=at;StringBuilder x=new StringBuilder("xref\n0 "+where.size()+"\n0000000000 65535 f \n");for(int i=1;i<where.size();i++)x.append(String.format(Locale.ROOT,"%010d 00000 n \n",where.get(i)));
        put(x+"trailer\n<</Size "+where.size()+"/Root 1 0 R>>\nstartxref\n"+table+"\n%%EOF\n");out.flush();
    }
}
