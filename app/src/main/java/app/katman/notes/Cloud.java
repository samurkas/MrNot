package app.katman.notes;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import org.json.*;
import java.util.*;

public final class Cloud extends Application {
    static Cloud instance;
    private DeskStore db;
    private FirebaseFirestore fs;
    private ListenerRegistration listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private CollectionReference records;
    private String activeScope="",activeUid="";
    private int generation, writeSequence;
    private boolean writing,scheduled;
    private final Set<String> failed=new HashSet<>(); // bu turda gönderilemeyenler; diğer kayıtlar beklemesin
    DeskActivity screen;
    volatile String status=/*durum*/"Bu telefon";
    @Override public void onCreate(){
        super.onCreate();
        // Asistanın modeli ayrı süreçte çalışır (AskService); orada defter ve bulut açılmaz.
        if(android.os.Build.VERSION.SDK_INT>=28&&!getPackageName().equals(getProcessName()))return;
        instance=this;DilSecimi.load(this);db=DeskStore.get(this);fs=FirebaseFirestore.getInstance();
        fs.setFirestoreSettings(new FirebaseFirestoreSettings.Builder().setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build());
        FirebaseAuth.getInstance().addAuthStateListener(auth->bind());
        TeamNotifyWorker.schedule(this);
        DailyReminder.ensure(this);
        TaskReminder.refresh(this);
    }
    /** Telefonun ya da uygulamanın dili değişti: bildirim, widget ve kutucuk yazıları da yenilenir. */
    @Override public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);if(instance==null)return;boolean en=Dil.en,h12=Dil.h12;DilSecimi.load(this);if(en!=Dil.en||h12!=Dil.h12)Widgets.refresh(this);}
    /** Bildirimden yapılan değişiklik açık ekranda da görünsün. */
    static void screenRefresh(){Cloud c=instance;if(c!=null)c.main.post(()->{if(c.screen!=null)c.screen.event("refresh","");});}
    static void changed(){Cloud c=instance;if(c!=null)c.main.post(c::drain);}
    void bind(){
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();String scope=db.scope(),uid=user==null?"":user.getUid();
        boolean matches=false;
        if(user!=null)for(UserInfo p:user.getProviderData())try{
            if(p.getProviderId().equals("google.com")&&scope.equals(DeskStore.hash("google:"+p.getUid())))matches=true;
        }catch(Exception ignored){}
        if(!matches||AgeCheck.stops(this)){if(records!=null)detach();return;}
        if(records!=null&&activeScope.equals(scope)&&activeUid.equals(uid)){drain();return;}
        detach();activeScope=scope;activeUid=uid;records=fs.collection("users").document(uid).collection("records");
        try{db.enableSync(scope);}catch(Exception e){status=/*durum*/"Yerel defter okunamadı";return;}
        status=/*durum*/"Eşitleniyor";int serial=generation;
        listener=records.addSnapshotListener(MetadataChanges.INCLUDE,(snap,error)->{
            if(serial!=generation)return;
            if(error!=null){status=/*durum*/"Bulut erişimi başarısız";refresh();main.postDelayed(()->{if(serial==generation){detach();bind();}},30000);return;}
            if(snap==null||snap.getMetadata().isFromCache()||snap.getMetadata().hasPendingWrites())return;
            applySnapshot(snap,serial);
        });drain();
    }
    void detach(){generation++;if(listener!=null)listener.remove();listener=null;records=null;activeScope="";activeUid="";writing=false;scheduled=false;failed.clear();status=/*durum*/"Bu telefon";}
    private void refresh(){Widgets.refresh(this);if(screen!=null)screen.event("refresh","");}
    private void applySnapshot(QuerySnapshot snap,int serial){
        if(serial!=generation||!activeScope.equals(db.scope()))return;
        try{db.mergeServer(activeScope,snap.getDocuments());status=db.pending(activeScope).length()==0?"Eşitlendi":"Gönderim bekliyor"/*durum*/;refresh();}
        catch(Exception e){status=/*durum*/"Eşitleme tamamlanamadı";refresh();}
    }
    private void drain(){
        if(records==null||writing||!activeScope.equals(db.scope()))return;
        try{
            JSONObject queue=db.pending(activeScope);String id=null;
            for(Iterator<String> it=queue.keys();it.hasNext()&&id==null;){String k=it.next();if(!failed.contains(k+queue.getJSONObject(k).getString("revision")))id=k;}
            if(id==null){if(queue.length()>0)retry(generation);return;}
            final String key=id;JSONObject row=queue.getJSONObject(id);String rev=row.getString("revision");
            int serial=generation;int sequence=++writeSequence;writing=true;status=/*durum*/"Gönderim bekliyor";
            DocumentReference ref=records.document(id);
            com.google.android.gms.tasks.Task<Void> write;
            if(row.optBoolean("deleted"))write=ref.delete();
            else {
                JSONObject payload=row.getJSONObject("value");Map<String,Object> fields=new HashMap<>();
                for(Iterator<String> keys=payload.keys();keys.hasNext();){String k=keys.next();fields.put(k,payload.get(k));}
                fields.put("kind",row.getString("kind"));write=ref.set(fields);
            }
            write.addOnCompleteListener(result->{
                if(serial!=generation)return;writing=false;
                try{
                    if(!result.isSuccessful()){failed.add(key+rev);drain();return;}
                    db.ack(activeScope,key,rev);
                    if(db.pending(activeScope).length()>0){drain();return;}
                    records.get(Source.SERVER).addOnSuccessListener(snapshot->{if(serial==generation&&sequence==writeSequence&&!writing)applySnapshot(snapshot,serial);});
                }catch(Exception e){retry(serial);}
            });
        }catch(Exception e){writing=false;retry(generation);}
    }
    private void retry(int serial){status=/*durum*/"Gönderim bekliyor";refresh();if(scheduled)return;scheduled=true;main.postDelayed(()->{if(serial==generation){scheduled=false;failed.clear();drain();}},30000);}
}
