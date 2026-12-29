package app.katman.notes;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/** Deneme sürümü: açık bırakıldıysa Firebase'i Cloud.onCreate'ten önce yerel öykünücüye (10.0.2.2) bağlar. */
public final class DenemeSunucu extends ContentProvider {
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("deneme-sunucu",0);}
    @Override public boolean onCreate(){
        if(prefs(getContext()).getBoolean("yerel",false)){
            FirebaseAuth.getInstance().useEmulator("10.0.2.2",9099);
            FirebaseFirestore.getInstance().useEmulator("10.0.2.2",8080);
            android.util.Log.i("MrNotDeneme","yerel sunucu açık");
        }
        return true;
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    @Override public String getType(Uri u){return null;}
    @Override public Uri insert(Uri u,ContentValues v){return null;}
    @Override public int delete(Uri u,String s,String[] a){return 0;}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
}
