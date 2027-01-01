package app.sahte;
import android.content.Intent;
import android.os.*;
import android.provider.Settings;
import android.speech.*;
import java.util.*;
/** "sahte_ses" ayarındaki sözleri | ile ayrılmış sırayla duymuş gibi döndürür. "-": sessizlik, "!": ağ hatası. */
public final class Ses extends RecognitionService {
    private static String last="";private static int at;private final Handler h=new Handler(Looper.getMainLooper());
    private static Bundle of(String s){Bundle b=new Bundle();b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,new ArrayList<>(Collections.singletonList(s)));return b;}
    @Override protected void onStartListening(Intent i,Callback c){
        String all=Settings.Global.getString(getContentResolver(),"sahte_ses");if(all==null)all="";if(!all.equals(last)){last=all;at=0;}
        String[] p=all.split("\\|");String s=at<p.length?p[at++]:"-";
        createContext(new android.content.ContextParams.Builder().setNextAttributionSource(c.getCallingAttributionSource()).build());   // mikrofon açılmadığı için veri teslimi denetimi tanıyıcıya kalır
        try{c.readyForSpeech(new Bundle());}catch(RemoteException e){return;}
        h.postDelayed(()->{try{if(s.equals("-")||s.isEmpty())c.error(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);else if(s.equals("!"))c.error(SpeechRecognizer.ERROR_NETWORK);
            else{c.beginningOfSpeech();c.partialResults(of(s.substring(0,s.length()/2)));h.postDelayed(()->{try{c.endOfSpeech();c.results(of(s));}catch(RemoteException e){}},1200);}}catch(RemoteException e){}},1000);
    }
    @Override protected void onCancel(Callback c){h.removeCallbacksAndMessages(null);}
    @Override protected void onStopListening(Callback c){}
}
