package app.katman.notes;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Modeli ayrı bir süreçte çalıştırır: bellek yetmezse defter değil yalnızca bu süreç kapanır. İnternete bağlanan kod içermez. */
public final class AskService extends Service {
    static final int RUN=1,STOP=2,STEP=1,CONTEXT=6144;
    private long engine;private byte[] grammar;private volatile boolean stopped;
    private final Binder binder=new Binder(){
        @Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags) throws RemoteException {
            if(code==STOP){stopped=true;AskLlama.stop(engine);return true;}
            if(code!=RUN)return super.onTransact(code,in,out,flags);
            String model=in.readString(),job=in.readString(),head=in.readString(),input=in.readString(),tail=in.readString();int max=in.readInt();IBinder step=in.readStrongBinder();
            try{byte[] r=run(model,job,head,input,tail,max,step);out.writeInt(r==null?0:1);out.writeByteArray(r);}
            catch(Exception|LinkageError|OutOfMemoryError e){out.writeInt(-1);out.writeByteArray(null);android.util.Log.w("Asistan",e);}
            return true;
        }
    };
    @Override public IBinder onBind(Intent i){return binder;}
    @Override public void onDestroy(){super.onDestroy();android.os.Process.killProcess(android.os.Process.myPid());}   // modelin belleği hemen geri verilir
    private synchronized byte[] run(String model,String job,String head,String input,String tail,int max,IBinder step) throws IOException {
        stopped=false;
        if(engine==0){
            System.loadLibrary("asistan");if(!AskLlama.ready())throw new IOException("işlemci");
            try(InputStream in=getAssets().open("asistan.gbnf")){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] x=new byte[4096];for(int n;(n=in.read(x))>0;)b.write(x,0,n);grammar=b.toByteArray();}
            android.app.ActivityManager.MemoryInfo m=new android.app.ActivityManager.MemoryInfo();getSystemService(android.app.ActivityManager.class).getMemoryInfo(m);
            engine=AskLlama.open(model,CONTEXT,threads(),m.totalMem>=7_000_000_000L);
        }
        if(stopped)return null;
        File dir=new File(getCacheDir(),"asistan");dir.mkdirs();byte[] rules=head.getBytes(StandardCharsets.UTF_8);
        String state=new File(dir,job+"-"+Integer.toHexString((model+head).hashCode())+".hal").getPath();
        return AskLlama.complete(engine,rules,input.getBytes(StandardCharsets.UTF_8),tail.getBytes(StandardCharsets.UTF_8),grammar,job,max,state,p->{
            Parcel d=Parcel.obtain();try{d.writeInt(p);step.transact(STEP,d,null,IBinder.FLAG_ONEWAY);}catch(RemoteException e){AskLlama.stop(engine);}finally{d.recycle();}});
    }
    /** Yalnızca hızlı çekirdekler, en çok dört: yavaşlar katılınca hepsi yavaşları bekler. Hepsi eşitse biri ekrana bırakılır. */
    private static int threads(){
        int n=Runtime.getRuntime().availableProcessors();
        for(String f:new String[]{"cpu_capacity","cpufreq/cpuinfo_max_freq"}){
            long[] v=new long[n];long top=0,low=Long.MAX_VALUE;for(int i=0;i<n;i++){v[i]=number("/sys/devices/system/cpu/cpu"+i+"/"+f);top=Math.max(top,v[i]);low=Math.min(low,v[i]);}
            if(top==0||low==top)continue;int fast=0;for(long x:v)if(f.equals("cpu_capacity")?x*2>=top:x>low)fast++;return Math.max(2,Math.min(4,fast));
        }
        return Math.max(2,Math.min(4,n-1));
    }
    private static long number(String path){try(BufferedReader r=new BufferedReader(new FileReader(path))){return Long.parseLong(r.readLine().trim());}catch(Exception e){return 0;}}
}
