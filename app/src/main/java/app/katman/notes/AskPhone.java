package app.katman.notes;

import android.content.*;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Telefondaki modele giden yol: AskService'e bağlanır, iş bitince bir süre bekleyip bırakır. */
final class AskPhone implements AskModel {
    /** Model kapandı ya da açılamadı; çoğu zaman bellek yetmediği içindir. */
    static final class Down extends IOException{Down(String m){super(m);}}
    private static final long IDLE=120_000;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static AskPhone last;
    private final Context app;private final java.util.function.IntConsumer percent;private volatile boolean cancelled;
    private static volatile IBinder service;private static Link link;
    private static final class Link implements ServiceConnection{final CountDownLatch up=new CountDownLatch(1);
        @Override public void onServiceConnected(ComponentName n,IBinder b){service=b;up.countDown();}
        @Override public void onServiceDisconnected(ComponentName n){service=null;}
        @Override public void onNullBinding(ComponentName n){up.countDown();}}
    AskPhone(Context c,java.util.function.IntConsumer percent){app=c.getApplicationContext();this.percent=percent;}
    @Override public int limit(){return 6000;}
    private final Runnable leave=AskPhone::close;
    /** Süreci kapatır; belleği hemen boşaltır. */
    static synchronized void close(){Link l=link;link=null;service=null;AskPhone p=last;if(l!=null&&p!=null)try{p.app.unbindService(l);}catch(IllegalArgumentException ignored){}}
    private static synchronized Link bind(AskPhone p){
        if(last!=null)MAIN.removeCallbacks(last.leave);last=p;if(link!=null&&(service!=null&&service.isBinderAlive()))return link;
        close();link=new Link();if(!p.app.bindService(new Intent(p.app,AskService.class),link,Context.BIND_AUTO_CREATE)){link=null;return null;}return link;
    }
    void cancel(){cancelled=true;IBinder b=service;if(b!=null){Parcel d=Parcel.obtain();try{b.transact(AskService.STOP,d,null,IBinder.FLAG_ONEWAY);}catch(RemoteException ignored){}finally{d.recycle();}}}
    @Override public String complete(String job,String rules,String input) throws Exception {
        Link l=bind(this);if(l==null||!l.up.await(20,TimeUnit.SECONDS)||service==null)throw new Down("hizmet");
        Parcel d=Parcel.obtain(),r=Parcel.obtain();
        try{
            if(cancelled)throw new CancellationException();
            d.writeString(AskPack.file(app).getPath());d.writeString(job);d.writeString(AskPack.HEAD+rules+AskPack.MID);d.writeString(input);d.writeString(AskPack.TAIL);d.writeInt(job.startsWith("duzelt")?2200:job.startsWith("sozcuk")?120:job.startsWith("denetim")?12:job.startsWith("kart")?1000:700);
            d.writeStrongBinder(new Binder(){@Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags) throws RemoteException{if(code!=AskService.STEP)return super.onTransact(code,in,out,flags);if(!job.startsWith("denetim"))percent.accept(in.readInt());return true;}});
            if(job.startsWith("denetim"))percent.accept(101);
            service.transact(AskService.RUN,d,r,0);int s=r.readInt();byte[] b=r.createByteArray();
            if(cancelled||s==0)throw new CancellationException();if(s<0||b==null)throw new Down("model");
            return new String(b,StandardCharsets.UTF_8);
        }catch(DeadObjectException|NullPointerException e){close();if(cancelled)throw new CancellationException();throw new Down("süreç kapandı");}
        finally{d.recycle();r.recycle();MAIN.postDelayed(leave,IDLE);}
    }
}
