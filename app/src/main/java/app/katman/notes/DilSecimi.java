package app.katman.notes;

import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import android.text.format.DateFormat;
import android.util.Log;
import java.util.Locale;

/** Telefondaki dil seçimi: "" telefonun dili, "tr" ya da "en". Android 13'ten beri seçim sistemde durur; Ayarlar'daki uygulama dili de aynı yerdir. */
final class DilSecimi {
    private DilSecimi(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("dil",Context.MODE_PRIVATE);}
    static String choice(Context c){
        if(Build.VERSION.SDK_INT>=33){LocaleList l=c.getSystemService(LocaleManager.class).getApplicationLocales();return l.isEmpty()?"":l.get(0).getLanguage().equals("tr")?"tr":"en";}
        return prefs(c).getString("secim","");
    }
    /** Android 13 ve sonrasında açık ekranları sistem yeniden açar; öncesinde çağıran açar (true döner). */
    static boolean set(Context c,String choice){
        if(Build.VERSION.SDK_INT>=33){c.getSystemService(LocaleManager.class).setApplicationLocales(choice.isEmpty()?LocaleList.getEmptyLocaleList():LocaleList.forLanguageTags(choice));return false;}
        prefs(c).edit().putString("secim",choice).apply();load(c);return true;
    }
    private static Locale phone(Context c){
        Configuration k=Resources.getSystem().getConfiguration();LocaleList l=k.getLocales();
        if(Build.VERSION.SDK_INT>=33)l=c.getSystemService(LocaleManager.class).getSystemLocales();
        return l.isEmpty()?Locale.getDefault():l.get(0);
    }
    /** Uygulama açılırken ve dil değişince. Telefonun dili Türkçe değilse ekran İngilizcedir. */
    static synchronized void load(Context c){
        try{
            keep(c);String choice=choice(c);Locale phone=phone(c);
            if(choice.equals("tr")||choice.isEmpty()&&phone.getLanguage().equals("tr")){Dil.turkish();return;}
            // Telefonun dili İngilizce değilse gün ve saat biçimi için ülkesi alınır.
            Dil.english(Dil.read(c.getAssets().open("dil/en.json")),phone.getLanguage().equals("en")?phone:new Locale("en",phone.getCountry()),!DateFormat.is24HourFormat(c));
        }catch(Exception e){Log.w("MrNot","dil",e);Dil.turkish();}
    }
    /** 2.0'dan önce uygulama yalnızca Türkçeydi: güncelleyen birinin telefonu başka dildeyse ekranı Türkçe kalır, isterse ayarlardan değiştirir. */
    private static void keep(Context c){
        SharedPreferences p=prefs(c);if(p.getBoolean("bakildi",false))return;
        boolean updated=false;try{android.content.pm.PackageInfo i=c.getPackageManager().getPackageInfo(c.getPackageName(),0);updated=i.firstInstallTime!=i.lastUpdateTime;}catch(Exception ignored){}
        p.edit().putBoolean("bakildi",true).apply();
        if(!updated||!choice(c).isEmpty()||phone(c).getLanguage().equals("tr"))return;
        if(Build.VERSION.SDK_INT>=33)c.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags("tr"));else p.edit().putString("secim","tr").apply();
    }
}
