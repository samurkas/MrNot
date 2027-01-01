package app.katman.notes;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import com.google.android.play.agesignals.*;
import com.google.android.play.agesignals.model.*;
import com.google.firebase.auth.FirebaseAuth;

/**
 * Yaş bilgisini mağazadan istemenin yasayla zorunlu olduğu yerlerde (Kaliforniya, Teksas, Brezilya gibi) Google Play'e sorar.
 * Başka yerde hiçbir şey istemez, pencere açmaz. Gelen aralık saklanmaz ve hiçbir yere gönderilmez; yalnızca hesabın açık olup olmadığı tutulur.
 */
final class AgeCheck {
    private AgeCheck(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("hesap-kapisi",Context.MODE_PRIVATE);}
    /** Denemede Play yanıt vermez; sanal telefon yaşı ve ülkeyi buradan verir. Play'deki uygulamada okunmaz. */
    private static String trial(Context c,String key){return c.getPackageName().endsWith(".plan")?Settings.Global.getString(c.getContentResolver(),key):null;}
    static String country(Context c){
        String t=trial(c,"mrnot_ulke");if(t!=null&&t.length()==2)return t;
        String sim=null,net=null,zone=null;
        try{TelephonyManager m=c.getSystemService(TelephonyManager.class);if(m!=null){sim=m.getSimCountryIso();net=m.getNetworkCountryIso();}}catch(RuntimeException ignored){}
        try{zone=android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().getID());}catch(RuntimeException ignored){}
        return AccountGate.country(sim,net,zone);
    }
    static boolean signedIn(){return FirebaseAuth.getInstance().getCurrentUser()!=null;}
    static String reason(Context c){return AccountGate.reason(prefs(c).getString("yas",""),country(c),signedIn());}
    /** Yaş kuralı eşitlemeyi de durdurur mu? */
    static boolean stops(Context c){String y=prefs(c).getString("yas","");return y.equals(AccountGate.CHILD)||y.equals(AccountGate.VERIFY);}
    private static void keep(Activity a,String age){
        SharedPreferences p=prefs(a);if(age.equals(p.getString("yas","")))return;
        p.edit().putString("yas",age).apply();
        if(Cloud.instance!=null)Cloud.instance.bind();
        if(a instanceof DeskActivity)((DeskActivity)a).event("refresh","");
    }
    /** Her açılışta ve girişten önce. Play yanıt vermezse son bilinen sonuç kalır; done her durumda bir kez çalışır. */
    static void refresh(Activity a,Runnable done){
        boolean[] ended={false};Runnable end=()->{if(!ended[0]){ended[0]=true;if(!a.isDestroyed())done.run();}};
        String t=trial(a,"mrnot_yas");if(t!=null){keep(a,t.equals("child")||t.equals("verify")?t:AccountGate.OPEN);end.run();return;}
        new Handler(Looper.getMainLooper()).postDelayed(end,6000);
        try{
            AgeSignalsManager m=AgeSignalsManagerFactory.create(a.getApplicationContext());
            m.getApplicableAgeFeatures(ApplicableAgeFeaturesRequest.builder().build()).addOnCompleteListener(f->{
                if(!f.isSuccessful()||a.isDestroyed()){end.run();return;}
                if(!f.getResult().features().contains(ApplicableAgeFeature.MANDATORY_SHARING)){keep(a,AccountGate.OPEN);end.run();return;}
                m.requestAgeSignalsAccess(AgeSignalsAccessRequest.builder().setActivity(a).build()).addOnCompleteListener(x->{
                    if(!x.isSuccessful()){end.run();return;}
                    int status=x.getResult().ageSignalsStatus();
                    if(status==AgeSignalsStatus.VERIFICATION_REQUIRED){keep(a,AccountGate.VERIFY);end.run();return;}
                    if(status!=AgeSignalsStatus.SHARED){keep(a,AccountGate.OPEN);end.run();return;}
                    m.checkAgeSignals(AgeSignalsRequest.builder().build()).addOnCompleteListener(r->{
                        if(r.isSuccessful())keep(a,AccountGate.fromAge(r.getResult().ageLower(),r.getResult().ageUpper()));
                        end.run();
                    });
                });
            });
        }catch(RuntimeException e){android.util.Log.w("MrNot","yas",e);end.run();}
    }
}
