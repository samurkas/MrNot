package app.katman.notes;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.*;

/**
 * Nota eklenen PDF'nin sayfalarını resme çevirir. Telefonun kendi PDF okuyucusunu kullanır, uygulamaya kitaplık eklemez.
 * Okuyucu dosya ister: şifresi çözülen PDF, adı hemen silinen bir dosyaya yazılır; diskte açılabilecek bir kopya kalmaz.
 */
final class PdfPages implements Closeable {
    static final int LONG_SIDE=2200,THUMB=480;
    private final ParcelFileDescriptor file;private final PdfRenderer reader;
    PdfPages(byte[] pdf,File dir) throws IOException {
        File f=File.createTempFile("pdf",".tmp",dir);ParcelFileDescriptor d;
        try{d=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_WRITE);}finally{f.delete();}
        PdfRenderer r=null;
        try{new FileOutputStream(d.getFileDescriptor()).write(pdf);r=new PdfRenderer(d);}finally{if(r==null)d.close();}
        file=d;reader=r;
    }
    int count(){return reader.getPageCount();}
    /** Sayfanın nokta (1/72 inç) olarak boyutu. */
    float[] size(int n){try(PdfRenderer.Page p=reader.openPage(n)){return new float[]{p.getWidth(),p.getHeight()};}}
    byte[] jpeg(int n,int side,int quality){
        try(PdfRenderer.Page p=reader.openPage(n)){
            float k=side/(float)Math.max(p.getWidth(),p.getHeight());
            Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*k)),Math.max(1,Math.round(p.getHeight()*k)),Bitmap.Config.ARGB_8888);
            try{b.eraseColor(Color.WHITE);p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);ByteArrayOutputStream o=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.JPEG,quality,o);return o.toByteArray();}
            finally{b.recycle();}
        }
    }
    @Override public void close(){try{reader.close();}catch(IllegalStateException ignored){}try{file.close();}catch(IOException ignored){}}
    static boolean looks(byte[] b){int n=Math.min(b.length-4,1024);for(int i=0;i<n;i++)if(b[i]=='%'&&b[i+1]=='P'&&b[i+2]=='D'&&b[i+3]=='F')return true;return false;}
}
