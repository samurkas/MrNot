package app.katman.notes;

import android.content.*;
import android.util.Log;
import com.google.firebase.auth.*;

/** adb ile verilen deneme komutları. "giris", GoogleLogin'in belirteci aldıktan sonraki yolunu öykünücü belirteciyle yürür. */
public final class DenemeKomut extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        String k=i.getStringExtra("komut");
        if("yerel".equals(k)){DenemeSunucu.prefs(c).edit().putBoolean("yerel",true).commit();Log.i("MrNotDeneme","yerel yazıldı");return;}
        if(!"giris".equals(k)||!DenemeSunucu.prefs(c).getBoolean("yerel",false))return;
        PendingResult bekle=goAsync();
        String belirtec="{\"sub\":\"deneme-1\",\"email\":\"deneme@example.com\",\"email_verified\":true,\"name\":\"Deneme\"}";
        FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(belirtec,null)).addOnCompleteListener(t->{
            try{
                if(!t.isSuccessful())throw t.getException();
                for(UserInfo p:t.getResult().getUser().getProviderData())if("google.com".equals(p.getProviderId())){
                    DeskStore.get(c).connect("google",p.getUid(),p.getDisplayName(),p.getEmail());Cloud.instance.bind();
                    Log.i("MrNotDeneme","giriş tamam "+t.getResult().getUser().getUid());
                }
            }catch(Exception e){Log.e("MrNotDeneme","giriş olmadı",e);}
            finally{bekle.finish();}
        });
    }
}
