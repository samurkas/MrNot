package app.katman.notes;

import android.content.*;
import android.os.*;
import android.speech.*;
import android.util.Log;
import android.view.WindowManager;
import java.util.*;
import org.json.JSONObject;

/**
 * Plan anlatılırken kesintisiz dinler. Telefonun konuşma tanıyıcısı her duraklamada biter; kullanıcı Bitti diyene ya da bir süre
 * susana kadar yeniden başlatılır ve parçalar birleştirilir. Sesi MrNot saklamaz.
 */
final class PlanEar implements RecognitionListener {
    private final DeskActivity a;private final Handler main=new Handler(Looper.getMainLooper());
    private SpeechRecognizer ear;private final StringBuilder said=new StringBuilder();private String partial="";private boolean on,finishing;private int silent,failed;
    PlanEar(DeskActivity a){this.a=a;}
    static boolean can(Context c){return SpeechRecognizer.isRecognitionAvailable(c);}
    boolean on(){return on;}
    private void send(String state,String text){try{a.event("plan",new JSONObject().put("state",state).put("text",text).toString());}catch(Exception ignored){}}
    void start(){
        if(on)return;on=true;finishing=false;silent=failed=0;said.setLength(0);partial="";
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);send("on","");listen();
    }
    private void listen(){
        if(!on)return;
        try{
            if(ear==null){ear=SpeechRecognizer.createSpeechRecognizer(a);ear.setRecognitionListener(this);}
            ear.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,Dil.speech()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE,a.getPackageName())
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,3000L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,3000L));
        }catch(RuntimeException e){Log.w("MrNot","dinleme",e);over(Dil.t("Konuşma tanıma başlatılamadı. Planını yazabilirsin."));}
    }
    private void drop(){if(ear!=null){try{ear.destroy();}catch(RuntimeException ignored){}ear=null;}}
    private void again(long wait){main.removeCallbacksAndMessages(null);main.postDelayed(this::listen,wait);}
    private void take(String s){if(!s.trim().isEmpty()){if(said.length()>0)said.append(' ');said.append(s.trim());silent=failed=0;}partial="";}
    private static String first(Bundle b){ArrayList<String> r=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);return r==null||r.isEmpty()||r.get(0)==null?"":r.get(0);}
    private void done(String state){
        if(!on)return;take(partial);on=false;main.removeCallbacksAndMessages(null);drop();a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);send(state,said.toString());
    }
    /** Dinleme sürdürülemiyor: duyulan varsa onunla devam edilir, yoksa nedeni söylenir. */
    private void over(String why){boolean heard=said.length()>0||!partial.isEmpty();if(heard){done("left");a.event("message",why);}else{done("quiet");send("error",why);}}
    /** Bitti: son sözün yazıya dönmesi için kısa süre beklenir. */
    void finish(){if(!on||finishing)return;finishing=true;main.removeCallbacksAndMessages(null);try{if(ear!=null)ear.stopListening();}catch(RuntimeException ignored){}main.postDelayed(()->done("done"),2500);}
    void cancel(){if(!on)return;on=false;main.removeCallbacksAndMessages(null);drop();a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    /** Uygulama arka plana geçti: mikrofon kapanır, duyulan önizlemede bekler. */
    void leave(){if(on)done("left");}

    @Override public void onPartialResults(Bundle b){if(!on)return;partial=first(b);if(!partial.isEmpty())send("live",(said+" "+partial).trim());}
    @Override public void onResults(Bundle b){
        if(!on)return;String s=first(b);take(s.isEmpty()?partial:s);send("live",said.toString());
        if(finishing||said.length()>8000)done("done");else again(60);
    }
    @Override public void onError(int code){
        if(!on)return;if(!partial.isEmpty())take(partial);
        if(finishing){done("done");return;}
        switch(code){
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                if(++silent>=2)done(said.length()>0?"done":"quiet");else again(100);return;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                // İzin penceresi kapanırken uygulama bir an arka planda sayılabilir; izin varsa kısa süre sonra yeniden denenir.
                if(++failed<=2&&a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED){drop();again(600);return;}
                over(Dil.t("Dinlemek için mikrofon izni gerekiyor. İzni telefonun ayarlarından açabilirsin."));return;
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: case SpeechRecognizer.ERROR_SERVER:over(Dil.t("Konuşma tanıma internete ulaşamadı."));return;
            case 12: case 13:over(Dil.t("Telefonunun konuşma tanıması Türkçeyi desteklemiyor ya da Türkçe paketi inmemiş."));return;
            default:                                     // meşgul ya da geçici hata: yeni tanıyıcıyla iki kez daha denenir
                if(++failed>2)over(Dil.t("Konuşma tanıma şu an çalışmıyor. Biraz sonra yeniden dene."));else{drop();again(500);}
        }
    }
    @Override public void onRmsChanged(float db){}
    @Override public void onReadyForSpeech(Bundle b){}
    @Override public void onBeginningOfSpeech(){silent=0;}
    @Override public void onBufferReceived(byte[] b){}
    @Override public void onEndOfSpeech(){}
    @Override public void onEvent(int t,Bundle b){}
}
