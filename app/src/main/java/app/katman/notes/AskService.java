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
            engine=AskLlama.open(model,CONTEXT,threads());
        }
        if(stopped)return null;
        File dir=new File(getCacheDir(),"asistan");dir.mkdirs();byte[] rules=head.getBytes(StandardCharsets.UTF_8);
        String state=new File(dir,job+"-"+Integer.toHexString((model+head).hashCode())+".hal").getPath();
        return AskLlama.complete(engine,rules,input.getBytes(StandardCharsets.UTF_8),tail.getBytes(StandardCharsets.UTF_8),grammar,job,max,state,p->{
            Parcel d=Parcel.obtain();try{d.writeInt(p);step.transact(STEP,d,null,IBinder.FLAG_ONEWAY);}catch(RemoteException e){AskLlama.stop(engine);}finally{d.recycle();}});
    }
    /** Yalnızca hızlı çekirdekler: yavaşlar katılınca hepsi yavaşları bekler. */
    private static int threads(){
        int n=Runtime.getRuntime().availableProcessors();long[] f=new long[n];long low=Long.MAX_VALUE;
        for(int i=0;i<n;i++){try(BufferedReader r=new BufferedReader(new FileReader("/sys/devices/system/cpu/cpu"+i+"/cpufreq/cpuinfo_max_freq"))){f[i]=Long.parseLong(r.readLine().trim());}catch(Exception e){f[i]=0;}low=Math.min(low,f[i]);}
        int fast=0;for(long x:f)if(x>low)fast++;
        return Math.max(2,Math.min(fast==0?4:Math.max(fast,Math.min(4,n)),6));
    }
}
