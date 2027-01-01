package app.katman.notes;

import android.os.CancellationSignal;

import androidx.credentials.*;
import androidx.credentials.exceptions.*;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import org.json.JSONObject;
import java.security.GeneralSecurityException;

final class GoogleLogin {
    private final DeskActivity activity;
    private final CredentialManager manager;
    private CancellationSignal active;
    GoogleLogin(DeskActivity a) { activity=a; manager=CredentialManager.create(a); }
    void close() { if(active!=null)active.cancel(); }
    void clear() {
        if(active!=null) active.cancel();
        manager.clearCredentialStateAsync(new ClearCredentialStateRequest(), null, activity::runOnUiThread,
          new CredentialManagerCallback<Void,ClearCredentialException>() {
            public void onResult(Void ignored) {}
            public void onError(ClearCredentialException ignored) {}
        });
    }
    void start() {
        if(active!=null) return;
        String client=DeskStore.get(activity).client();
        GetSignInWithGoogleOption opt=new GetSignInWithGoogleOption.Builder(client).build();
        GetCredentialRequest req=new GetCredentialRequest.Builder().addCredentialOption(opt).build();
        active=new CancellationSignal();
        manager.getCredentialAsync(activity,req,active,activity::runOnUiThread,new CredentialManagerCallback<GetCredentialResponse,GetCredentialException>() {
            public void onResult(GetCredentialResponse result) {
                try {
                    Credential credential=result.getCredential();
                    if(!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) throw new GeneralSecurityException();
                    String token=GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken();
                    com.google.firebase.auth.FirebaseAuth.getInstance().signInWithCredential(
                        com.google.firebase.auth.GoogleAuthProvider.getCredential(token,null)
                    ).addOnCompleteListener(task->{
                        active=null;
                        if(activity.isDestroyed())return;
                        if(!task.isSuccessful() || task.getResult().getUser()==null) {
                            fail(Dil.t("Google oturumu doğrulanamadı. Bağlantını kontrol edip tekrar dene."));return;
                        }
                        for(com.google.firebase.auth.UserInfo profile:task.getResult().getUser().getProviderData()) {
                            if(!"google.com".equals(profile.getProviderId()))continue;
                            try {
                                JSONObject identity=new JSONObject().put("sub",profile.getUid()).put("email",profile.getEmail()).put("name",profile.getDisplayName());
                                activity.googleConnected(identity);
                            } catch(org.json.JSONException ex){fail(Dil.t("Profil okunamadı."));}
                            return;
                        }
                        fail(Dil.t("Google profili bulunamadı."));
                    });
                } catch(Exception e) { fail(Dil.t("Google tarafından geçerli bir kimlik döndürülmedi.")); }
            }
            public void onError(GetCredentialException e) {
                if(e instanceof NoCredentialException) fail(Dil.t("Google hesabı bulunamadı. Telefon ayarlarında bir Google hesabı ekleyip tekrar dene."));
                else if(e instanceof GetCredentialCancellationException) fail(Dil.t("Google girişi tamamlanmadı. Hesap seçimini yeniden açabilirsin."));
                else fail(Dil.t("Google girişi açılamadı. Google Play Hizmetleri, cihazdaki Google hesabı ve bu sürümün OAuth kaydı gerekli. (Hata: {0})",e.getClass().getSimpleName()));
            }
        });
    }
    private void fail(String message) { active=null; if(!activity.isDestroyed()) activity.event("error",message); }
}
