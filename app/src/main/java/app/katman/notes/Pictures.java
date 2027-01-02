package app.katman.notes;

import android.content.ContentResolver;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Seçilen ya da çekilen fotoğrafı nota uygun boyuta getirir. Yeniden kaydedildiği için konum gibi gizli bilgiler taşınmaz. */
final class Pictures {
    static final int FULL=2048,SMALL=480;
    byte[] full,small;int width,height;
    private Pictures(){}

    static Pictures load(ContentResolver from,Uri uri) throws Exception {
        Bitmap b=Build.VERSION.SDK_INT>=28?modern(from,uri):old(from,uri);
        if(b==null)throw new java.io.IOException(Dil.t("Resim açılamadı."));
        b=scaled(b,FULL);
        if(b.hasAlpha()){                               // saydam alan JPEG'de siyah çıkmasın
            Bitmap flat=Bitmap.createBitmap(b.getWidth(),b.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(flat);c.drawColor(Color.WHITE);c.drawBitmap(b,0,0,null);b.recycle();b=flat;
        }
        Pictures p=new Pictures();p.width=b.getWidth();p.height=b.getHeight();p.full=jpeg(b,85);
        Bitmap s=scaled(b,SMALL);p.small=jpeg(s,80);if(s!=b)s.recycle();b.recycle();return p;
    }
    @android.annotation.TargetApi(28)
    private static Bitmap modern(ContentResolver from,Uri uri) throws Exception {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(from,uri),(d,info,source)->{
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w=info.getSize().getWidth(),h=info.getSize().getHeight(),long0=Math.max(w,h);
            if(long0>FULL)d.setTargetSize(Math.max(1,(int)((long)w*FULL/long0)),Math.max(1,(int)((long)h*FULL/long0)));
        });
    }
    private static Bitmap old(ContentResolver from,Uri uri) throws Exception {
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=from.openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<=0||o.outHeight<=0)return null;
        o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/(o.inSampleSize*2)>=FULL)o.inSampleSize*=2;
        Bitmap b;try(InputStream in=from.openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}
        if(b==null)return null;
        int turn=0;try(InputStream in=from.openInputStream(uri)){
            int e=new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);turn=e==3?180:e==6?90:e==8?270:0;
        }catch(Exception none){/* yön bilgisi olmayan dosya */}
        if(turn==0)return b;
        Matrix m=new Matrix();m.postRotate(turn);Bitmap r=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(r!=b)b.recycle();return r;
    }
    private static Bitmap scaled(Bitmap b,int max){
        int side=Math.max(b.getWidth(),b.getHeight());if(side<=max)return b;
        Bitmap s=Bitmap.createScaledBitmap(b,Math.max(1,b.getWidth()*max/side),Math.max(1,b.getHeight()*max/side),true);
        if(max==FULL&&s!=b)b.recycle();return s;
    }
    private static byte[] jpeg(Bitmap b,int quality){ByteArrayOutputStream o=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.JPEG,quality,o);return o.toByteArray();}

    /** Çizimi hafif arayüzde göstermek için resme çevirir. */
    static Bitmap drawing(java.util.List<Drawing.Stroke> strokes,String paper,int width){
        int[] inks={0xff1f2b26,0xff2464c4,0xffcf3f34,0xff22804f,0xffd98a12,0xff8446b8},marks={0x73f2cf1d,0x7363cf72,0x73ff86b6,0x7362b5f4};
        Bitmap b=Bitmap.createBitmap(width,width*Drawing.HEIGHT/Drawing.WIDTH,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xfff7f5ec);
        float k=width/(float)Drawing.WIDTH;c.scale(k,k);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(0xffb7cdc1);p.setStrokeWidth(paper.equals("noktali")?7:2);
        if(paper.equals("cizgili"))for(int y=120;y<Drawing.HEIGHT;y+=60)c.drawLine(0,y,Drawing.WIDTH,y,p);
        if(paper.equals("kareli")){for(int x=50;x<Drawing.WIDTH;x+=50)c.drawLine(x,0,x,Drawing.HEIGHT,p);for(int y=50;y<Drawing.HEIGHT;y+=50)c.drawLine(0,y,Drawing.WIDTH,y,p);}
        if(paper.equals("noktali"))for(int y=50;y<Drawing.HEIGHT;y+=50)for(int x=50;x<Drawing.WIDTH;x+=50)c.drawPoint(x,y,p);
        for(Drawing.Stroke s:strokes){Path path=new Path();path.moveTo(s.xy[0],s.xy[1]);if(s.xy.length==2)path.lineTo(s.xy[0]+.1f,s.xy[1]);
            for(int i=2;i<s.xy.length;i+=2)path.lineTo(s.xy[i],s.xy[i+1]);p.setColor(s.mark?marks[s.color]:inks[s.color]);p.setStrokeWidth(s.width);c.drawPath(path,p);}
        return b;
    }
}
