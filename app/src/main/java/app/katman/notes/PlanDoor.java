package app.katman.notes;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Kutucuğun açtığı görünmez ara ekran. MrNot zaten öndeyken Android bildirim panelini kapatmaz; yeni bir ekran açılınca kapanır. */
public final class PlanDoor extends Activity {
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);PlanTile.ask();
        startActivity(new Intent(this,DeskActivity.class).setAction("app.katman.OPEN").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .setData(new Uri.Builder().scheme("katman").authority("desk").appendPath("plan").appendQueryParameter("s",DeskStore.get(this).scope()).build()));
        finish();
    }
}
