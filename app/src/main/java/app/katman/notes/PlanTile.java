package app.katman.notes;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.service.quicksettings.*;

/** Hızlı ayarlardaki "Sesle planla" kutucuğu: MrNot'u dinleyen plan ekranıyla açar. Telefon kilitliyse önce kilit açılır. */
public final class PlanTile extends TileService {
    private static volatile long asked=-60_000;
    /** Dinlemeyi yalnızca kutucuk başlatabilir; başka bir uygulamanın açtığı ekranda mikrofon kendiliğinden açılmaz. */
    static boolean takeAsk(){boolean yes=SystemClock.elapsedRealtime()-asked<30_000;asked=-60_000;return yes;}
    @Override public void onStartListening(){
        Tile t=getQsTile();if(t==null)return;
        t.setState(Tile.STATE_INACTIVE);t.setLabel("Sesle planla");if(Build.VERSION.SDK_INT>=29)t.setSubtitle("MrNot");t.updateTile();
    }
    @Override public void onClick(){if(isLocked())unlockAndRun(this::open);else open();}
    @SuppressWarnings("deprecation") @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private void open(){
        asked=SystemClock.elapsedRealtime();String scope=DeskStore.get(this).scope();
        if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(Widgets.launch(this,"plan","",scope));
        else startActivityAndCollapse(new Intent(this,DeskActivity.class).setAction("app.katman.OPEN").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).setData(new Uri.Builder().scheme("katman").authority("desk").appendPath("plan").appendQueryParameter("s",scope).build()));
    }
    /** Android 13 ve sonrası kutucuğu tek dokunuşla ekletir; öncekilerde yolu söylenir. */
    static void add(DeskActivity a){
        if(Build.VERSION.SDK_INT<33){a.event("message","Bildirim çubuğunu iki kez aşağı çek, kalem simgesine dokun ve Sesle planla kutucuğunu yukarı sürükle.");return;}
        a.getSystemService(StatusBarManager.class).requestAddTileService(new ComponentName(a,PlanTile.class),"Sesle planla",android.graphics.drawable.Icon.createWithResource(a,R.drawable.plan_tile),a.getMainExecutor(),r->{
            if(r==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)a.event("message","Kutucuk eklendi. Bildirim çubuğunu aşağı çekip Sesle planla'ya dokun.");
            else if(r==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)a.event("message","Kutucuk zaten ekli.");
            else if(r>=1000)a.event("message","Kutucuk eklenemedi. Hızlı ayarları düzenleyip Sesle planla'yı elle ekleyebilirsin.");});
    }
}
