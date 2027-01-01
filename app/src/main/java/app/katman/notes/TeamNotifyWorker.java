package app.katman.notes;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Ekip defterleri için sunucusuz bildirim. Firebase'in ücretsiz planında sunucudan anlık bildirim
 * gönderilemediği için telefon yaklaşık 15 dakikada bir üyesi olduğu ekiplerdeki yeni not ve anketleri
 * kontrol eder, yeni e-posta davetlerini kabul eder ve yerel bildirim gösterir.
 */
public final class TeamNotifyWorker extends Worker {
    static final String CHANNEL="team-posts";
    private static final String WORK="team-notify";

    public TeamNotifyWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}

    /** Uygulama açılışında çağrılır; iş zaten planlıysa dokunmaz. */
    static void schedule(Context c){
        Constraints net=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        PeriodicWorkRequest r=new PeriodicWorkRequest.Builder(TeamNotifyWorker.class,15,TimeUnit.MINUTES).setConstraints(net).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(WORK,ExistingPeriodicWorkPolicy.KEEP,r);
    }

    static SharedPreferences prefs(Context c,String uid){return c.getSharedPreferences("team-options-"+uid,Context.MODE_PRIVATE);}
    static boolean enabled(Context c,String uid){return prefs(c,uid).getBoolean("notify",true);}
    /** Kullanıcı ekip ekranını gördüğünde o ana kadarki paylaşımlar için bildirim gösterilmez. */
    static void markSeen(Context c,String uid){prefs(c,uid).edit().putLong("seen",System.currentTimeMillis()).apply();}

    @NonNull @Override public Result doWork(){
        Context c=getApplicationContext();
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||AgeCheck.stops(c))return Result.success();
        String uid=user.getUid();SharedPreferences p=prefs(c,uid);
        // Ekip kurallarını kabul etmemiş veya bildirimleri kapatmış kullanıcıya hiçbir şey gösterme.
        if(!p.getBoolean("accepted",false)||!enabled(c,uid))return Result.success();
        long now=System.currentTimeMillis(),since=p.getLong("seen",0);
        if(since==0){p.edit().putLong("seen",now).apply();return Result.success();}
        FirebaseFirestore db=FirebaseFirestore.getInstance();
        Set<String> blocked=p.getStringSet("blocked",Collections.emptySet());
        try{
            String mail=user.getEmail()==null?"":user.getEmail().trim().toLowerCase(Locale.ROOT);
            // Davet kontrolü başarısız olsa da paylaşım bildirimleri gelmeye devam etsin.
            if(!mail.isEmpty())try{for(DocumentSnapshot t:Tasks.await(db.collection("teams").whereArrayContains("invited",mail).get(Source.SERVER),30,TimeUnit.SECONDS).getDocuments()){
                Map<String,Object> m=new HashMap<>();m.put("members",FieldValue.arrayUnion(uid));m.put("invited",FieldValue.arrayRemove(mail));m.put("joined."+uid,mail);
                Tasks.await(t.getReference().update(m),30,TimeUnit.SECONDS);
                show(c,t.getId(),null,Dil.t("Yeni ekip: {0}",t.getString("name")),Dil.t("Seni bu ekibe ekledi. Ortak notları görmek için dokun."));
            }}catch(java.util.concurrent.ExecutionException denied){/* sonraki çalışmada yeniden denenir */}
            Timestamp from=new Timestamp(new Date(since));
            for(DocumentSnapshot t:Tasks.await(db.collection("teams").whereArrayContains("members",uid).get(Source.SERVER),30,TimeUnit.SECONDS).getDocuments()){
                String team=t.getString("name");
                for(DocumentSnapshot post:Tasks.await(t.getReference().collection("posts").whereGreaterThan("time",from).get(Source.SERVER),30,TimeUnit.SECONDS).getDocuments()){
                    String author=post.getString("author");
                    if(uid.equals(author)||blocked.contains(author))continue;
                    boolean poll="poll".equals(post.getString("type"));
                    show(c,t.getId(),post.getId(),team+" · "+(poll?Dil.t("Yeni anket"):Dil.t("Yeni ortak not")),post.getString("by")+": "+post.getString("title"));
                }
            }
            p.edit().putLong("seen",now).apply();
            return Result.success();
        }catch(Exception e){return Result.retry();}
    }

    private static void show(Context c,String team,String post,String title,String text){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,Dil.t("Ekip defterleri"),NotificationManager.IMPORTANCE_DEFAULT));
        Intent open=new Intent(c,TeamActivity.class).putExtra("team",team).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if(post!=null)open.putExtra("post",post);
        int id=(team+"/"+post).hashCode();
        PendingIntent tap=PendingIntent.getActivity(c,id,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(id,new android.app.Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.mark).setContentTitle(title)
            .setContentText(text).setStyle(new android.app.Notification.BigTextStyle().bigText(text)).setContentIntent(tap).setAutoCancel(true).build());
    }
}
