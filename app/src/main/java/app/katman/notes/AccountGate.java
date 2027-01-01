package app.katman.notes;

import java.util.*;

/**
 * Google hesabıyla eşitleme ve ekip defterleri açılabilir mi? Kural burada, telefona sorma AgeCheck içinde.
 * Not, görev, kasa, sesle plan ve asistan yalnızca telefonda çalıştığı için hiçbir zaman kapanmaz.
 */
final class AccountGate {
    /** Saklanan ve ekrana verilen değerler: açık, 13 yaş altı, Play Store'da yaş doğrulanmamış, hesabın sunulmadığı bölge. */
    static final String OPEN="",CHILD="child",VERIFY="verify",REGION="region";
    /** AB veri kuralları bu ülkelerde bir temsilci ister; temsilci olunca false yapılır. */
    static final boolean NO_EUROPE=true;
    private static final Set<String> EUROPE=new HashSet<>(Arrays.asList("AT","BE","BG","HR","CY","CZ","DK","EE","FI","FR","DE","GR","HU","IE","IT","LV","LT","LU","MT","NL","PL","PT","RO","SK","SI","ES","SE","IS","LI","NO","GB",
        "GP","MQ","GF","RE","YT","MF","AX","GI")); // son sıra: aynı kuralların geçtiği denizaşırı yerler
    private AccountGate(){}
    /** Play'in yaş aralığı: üst sınır 13'ün altındaysa çocuk. Aralık yoksa yaş varsayılmaz. */
    static String fromAge(Integer lower,Integer upper){return lower!=null&&upper!=null&&upper<13?CHILD:OPEN;}
    static boolean europe(String country){return country!=null&&EUROPE.contains(country.toUpperCase(Locale.ROOT));}
    /** Önce hattın ülkesi, hat yoksa bağlı şebekeninki, o da yoksa saat diliminin ülkesi. */
    static String country(String sim,String network,String zone){for(String s:new String[]{sim,network,zone})if(s!=null&&s.length()==2)return s.toUpperCase(Locale.ROOT);return "";}
    /** Bölge kuralı yalnızca yeni girişi kapatır; yaş kuralı açık hesabın eşitlemesini de durdurur. */
    static String reason(String age,String country,boolean signedIn){
        if(CHILD.equals(age)||VERIFY.equals(age))return age;
        return NO_EUROPE&&!signedIn&&europe(country)?REGION:OPEN;
    }
    static String text(String reason){
        switch(reason){
            case CHILD: return Dil.t("Yaşın nedeniyle Google hesabıyla eşitleme ve ekip defterleri kapalı. Notların ve görevlerin bu telefonda çalışmaya devam eder.");
            case VERIFY: return Dil.t("Google hesabıyla eşitleme ve ekip defterleri için önce Play Store’da yaşını doğrula. Notların ve görevlerin bu telefonda çalışır.");
            case REGION: return Dil.t("Google hesabıyla eşitleme ve ekip defterleri bulunduğun ülkede henüz açık değil. Notlarını yedek dosyasıyla başka telefona taşıyabilirsin.");
            default: return "";
        }
    }
}
