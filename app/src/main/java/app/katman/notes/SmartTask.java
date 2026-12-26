package app.katman.notes;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Yazılan cümleden tarih, saat, kişi ve tekrarı bulan, etiket ve öncelik öneren küçük Türkçe model.
 * Tamamen telefonda çalışır; ek kütüphane ve internet gerekmez. Ağırlıklar 8 bitlik dosyadan okunur.
 */
public final class SmartTask {
    public static final class Span{public final String type,text;public final int from,to;Span(String k,String s,int a,int b){type=k;text=s;from=a;to=b;}}
    public static final class Result{public final List<Span> spans=new ArrayList<>();public String tag,priority;public float tagSure,prioritySure;}
    private static final int MAX=64;
    private final int hidden,heads,layers,inner,unk,cls,sep;private final float eps;
    private final Map<String,Integer> vocab=new HashMap<>();
    private final byte[] word;private final float[] wordScale,position,type0;
    private final float[][] w;private int at;
    private final String[] slots,tags,priorities;

    public SmartTask(InputStream file) throws IOException{
        DataInputStream in=new DataInputStream(new BufferedInputStream(file,1<<16));
        if(in.readInt()!=0x4d524e31)throw new IOException("model");
        int count=in.readInt();hidden=in.readInt();heads=in.readInt();layers=in.readInt();inner=in.readInt();eps=in.readFloat();
        slots=in.readUTF().split(",");tags=in.readUTF().split(",");priorities=in.readUTF().split(",");
        byte[] names=new byte[in.readInt()];in.readFully(names);int n=0;
        for(String s:new String(names,StandardCharsets.UTF_8).split("\n",-1))if(n<count)vocab.put(s,n++);
        unk=vocab.get("[UNK]");cls=vocab.get("[CLS]");sep=vocab.get("[SEP]");
        wordScale=floats(in,count);word=new byte[count*hidden];in.readFully(word);
        position=floats(in,MAX*hidden);type0=floats(in,hidden);
        w=new float[in.readInt()][];
        for(int i=0;i<w.length;i++){int rows=in.readInt(),cols=in.readInt();
            if(rows==0){w[i]=floats(in,cols);continue;}
            float[] scale=floats(in,rows),m=new float[rows*cols];byte[] row=new byte[cols];
            for(int r=0;r<rows;r++){in.readFully(row);for(int c=0;c<cols;c++)m[r*cols+c]=row[c]*scale[r];}w[i]=m;}
    }
    private static float[] floats(DataInputStream in,int n) throws IOException{
        byte[] b=new byte[n*4];in.readFully(b);float[] f=new float[n];java.nio.ByteBuffer.wrap(b).asFloatBuffer().get(f);return f;
    }
    static String lower(String s){return s.replace('I','ı').replace('İ','i').toLowerCase(Locale.ROOT);}
    private static boolean part(char c){return Character.isLetterOrDigit(c)||c=='_';}

    public synchronized Result read(String text){
        String low=lower(text);List<int[]> words=new ArrayList<>();
        for(int i=0;i<low.length();){char c=low.charAt(i);
            if(Character.isWhitespace(c)){i++;continue;}
            int j=i+(Character.isHighSurrogate(c)&&i+1<low.length()?2:1);if(part(c))while(j<low.length()&&part(low.charAt(j)))j++;
            words.add(new int[]{i,j});i=j;}
        int[] ids=new int[MAX],first=new int[words.size()];int n=0,used=0;ids[n++]=cls;
        for(int[] x:words){List<Integer> p=pieces(low.substring(x[0],x[1]));if(n+p.size()+1>MAX)break;first[used++]=n;for(int id:p)ids[n++]=id;}
        ids[n++]=sep;float[] h=encode(ids,n);
        Result out=new Result();int open=-1;String kind=null;
        // çıktı katmanları: etiket sırası dosyadaki sırayla aynı
        for(int i=0;i<=used;i++){
            String label="O";if(i<used)label=slots[best(head(h,first[i],w.length-6,slots.length))];
            boolean goes=label.startsWith("I-")&&label.substring(2).equals(kind);
            if(!goes){if(kind!=null){int a=words.get(open)[0],b=words.get(i-1)[1];out.spans.add(new Span(kind,text.substring(Math.min(a,text.length()),Math.min(b,text.length())),a,b));}
                kind=label.equals("O")?null:label.substring(2);open=i;}
        }
        float[] t=soft(head(h,0,w.length-4,tags.length)),p=soft(head(h,0,w.length-2,priorities.length));
        int a=best(t),b=best(p);out.tag=tags[a];out.tagSure=t[a];out.priority=priorities[b];out.prioritySure=p[b];return out;
    }
    private List<Integer> pieces(String s){
        List<Integer> out=new ArrayList<>();
        for(int i=0;i<s.length();){int j=s.length();Integer id=null;
            for(;j>i;j--){id=vocab.get((i>0?"##":"")+s.substring(i,j));if(id!=null)break;}
            if(id==null)return Collections.singletonList(unk);
            out.add(id);i=j;}
        return out;
    }
    private static int best(float[] a){int b=0;for(int i=1;i<a.length;i++)if(a[i]>a[b])b=i;return b;}
    private static float[] soft(float[] a){float m=a[best(a)],s=0;for(int i=0;i<a.length;i++)s+=a[i]=(float)Math.exp(a[i]-m);for(int i=0;i<a.length;i++)a[i]/=s;return a;}
    private float[] head(float[] h,int token,int i,int out){float[] y=w[i+1].clone();line(h,token*hidden,hidden,w[i],y,0,out);return y;}
    /** y += x · W; W satırları girişe göre dizili olduğundan iç döngü telefonda hızlı çalışır. */
    private static void line(float[] x,int xo,int in,float[] m,float[] y,int yo,int out){
        for(int i=0;i<in;i++){float a=x[xo+i];int r=i*out;for(int j=0;j<out;j++)y[yo+j]+=a*m[r+j];}
    }
    private float[] dense(float[] x,int n,int in,int out){
        float[] m=w[at++],bias=w[at++],y=new float[n*out];
        for(int t=0;t<n;t++){System.arraycopy(bias,0,y,t*out,out);line(x,t*in,in,m,y,t*out,out);}return y;
    }
    private void norm(float[] x,int n){
        float[] g=w[at++],b=w[at++];
        for(int t=0;t<n;t++){int o=t*hidden;double m=0,v=0;for(int i=0;i<hidden;i++)m+=x[o+i];m/=hidden;
            for(int i=0;i<hidden;i++){double d=x[o+i]-m;v+=d*d;}double s=1/Math.sqrt(v/hidden+eps);
            for(int i=0;i<hidden;i++)x[o+i]=(float)((x[o+i]-m)*s)*g[i]+b[i];}
    }
    private static float gelu(float x){
        double z=Math.abs(x)*0.7071067811865476,t=1/(1+0.3275911*z);
        double e=1-(((((1.061405429*t-1.453152027)*t)+1.421413741)*t-0.284496736)*t+0.254829592)*t*Math.exp(-z*z);
        return (float)(0.5*x*(1+(x<0?-e:e)));
    }
    private float[] encode(int[] ids,int n){
        float[] x=new float[n*hidden];at=0;
        for(int t=0;t<n;t++){float s=wordScale[ids[t]];int r=ids[t]*hidden;for(int i=0;i<hidden;i++)x[t*hidden+i]=word[r+i]*s+position[t*hidden+i]+type0[i];}
        norm(x,n);int size=hidden/heads;float root=(float)(1/Math.sqrt(size));
        for(int l=0;l<layers;l++){
            float[] q=dense(x,n,hidden,hidden),k=dense(x,n,hidden,hidden),v=dense(x,n,hidden,hidden),c=new float[n*hidden],score=new float[n];
            for(int h=0;h<heads;h++)for(int a=0;a<n;a++){int qa=a*hidden+h*size;
                for(int b=0;b<n;b++){float s=0;int kb=b*hidden+h*size;for(int i=0;i<size;i++)s+=q[qa+i]*k[kb+i];score[b]=s*root;}
                soft(score);for(int b=0;b<n;b++){float s=score[b];int vb=b*hidden+h*size;for(int i=0;i<size;i++)c[qa+i]+=s*v[vb+i];}}
            float[] y=dense(c,n,hidden,hidden);for(int i=0;i<x.length;i++)x[i]+=y[i];norm(x,n);
            float[] f=dense(x,n,hidden,inner);for(int i=0;i<f.length;i++)f[i]=gelu(f[i]);
            y=dense(f,n,inner,hidden);for(int i=0;i<x.length;i++)x[i]+=y[i];norm(x,n);
        }
        return x;
    }
}
