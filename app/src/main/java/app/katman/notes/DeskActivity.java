package app.katman.notes;

import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.graphics.Color;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

public final class DeskActivity extends Activity {
    private static final String CIHAZ="Cihaz profili"; /*kimlik*/
    private static final String ORIGIN="https://katman.invalid/";
    private WebView web;
    private DeskStore store;
    private GoogleLogin google;
    private DeskExtras extras;private boolean front;
    private boolean ready;
    private CompactDesk compact;
    private String pendingAuth="";
    private CancellationSignal prompt;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable idleLock=()->{ if(store.opened()) lockNow(); };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);DilSecimi.load(this);Cloud.instance.screen=this;
        store=DeskStore.get(this); store.lock(); google=new GoogleLogin(this);extras=new DeskExtras(this,saved);
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(Color.rgb(19,24,25));
        setContentView(frame);
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            frame.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(a.left,a.top,a.right,a.bottom);return WindowInsets.CONSUMED;
            });
            frame.requestApplyInsets();
        }
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        frame.postDelayed(()->{if(!isDestroyed())askNotificationsOnce();},1500);
        AgeCheck.refresh(this,()->{});
        if(saved!=null)setIntent(new Intent(this,DeskActivity.class)); // eski widget isteği yeniden çalışmasın
        if(compactDevice() || webBroken()) {
            openCompact(frame); return;
        }
        try {web=new WebView(this);} catch(RuntimeException unavailable){openCompact(frame);return;}
        web.setBackgroundColor(Color.rgb(19,24,25));
        web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        frame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        WebSettings s=web.getSettings(); s.setJavaScriptEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setDomStorageEnabled(false);s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportMultipleWindows(false);
        web.setSaveEnabled(false);web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r) {
                Uri uri=r.getUrl();String p=uri.getPath();
                if(!"https".equals(uri.getScheme())||!"katman.invalid".equals(uri.getHost())||p==null||!p.matches("/[a-zA-Z0-9_./-]+")||p.contains("..")) return missing();
                if(p.startsWith("/ek/")) {
                    InputStream picture=extras.picture(p.substring(4));if(picture==null)return missing();
                    return new WebResourceResponse("image/jpeg",null,200,"OK",Collections.singletonMap("Cache-Control","no-store"),picture);
                }
                try {
                    String type=p.endsWith(".html")?"text/html":p.endsWith(".css")?"text/css":p.endsWith(".js")?"application/javascript":p.endsWith(".woff2")?"font/woff2":p.endsWith(".webp")?"image/webp":p.endsWith(".png")?"image/png":"text/plain";
                    return new WebResourceResponse(type,type.startsWith("text/")||p.endsWith(".js")?"UTF-8":null,200,"OK",Collections.singletonMap("Cache-Control","no-store"),getAssets().open(p.substring(1)));
                } catch(IOException e) { return missing(); }
            }
            private WebResourceResponse missing(){ return new WebResourceResponse("text/plain","UTF-8",404,"Missing",Collections.emptyMap(),new ByteArrayInputStream(new byte[0])); }
            @Override public boolean onRenderProcessGone(WebView dead,RenderProcessGoneDetail detail) {
                ready=false; store.lock(); handler.removeCallbacks(idleLock); secure(true);
                android.view.ViewParent parent=dead.getParent(); if(parent instanceof ViewGroup)((ViewGroup)parent).removeView(dead);
                dead.destroy(); web=null;
                // Android bellek azalınca bu bileşeni kapatabilir; bu bir arıza değildir, ekran yeniden açılır.
                boolean broken=countCrash(detail.didCrash()?120_000L:20_000L);
                frame.post(()->{if(isDestroyed())return;secure(false);if(broken)openCompact(frame);else recreate();});
                return true;
            }
            @Override public void onPageFinished(WebView w,String url) {
                if((ORIGIN+"index.html").equals(url)){ready=true;for(String[] e:late)event(e[0],e[1]);late.clear();routeIntent();}
            }
        });
        web.addJavascriptInterface(new Bridge(),"Katman"); web.loadUrl(ORIGIN+"index.html");
    }
    /** Art arda iki çökmede hafif arayüze geçilir. Geçiş kalıcı değildir: bir gün sonra ya da güncellemeden sonra yeniden denenir. */
    private boolean countCrash(long window){
        android.content.SharedPreferences p=getSharedPreferences("display",MODE_PRIVATE);long now=System.currentTimeMillis();
        boolean again=now-p.getLong("webCrash",0)<window;
        android.content.SharedPreferences.Editor e=p.edit().putLong("webCrash",now);
        if(again)e.putLong("webBrokenAt",now).putLong("webBrokenIn",installed());e.apply();return again;
    }
    private boolean webBroken(){
        android.content.SharedPreferences p=getSharedPreferences("display",MODE_PRIVATE);
        return p.getLong("webBrokenIn",0)==installed()&&System.currentTimeMillis()-p.getLong("webBrokenAt",0)<24*60*60*1000L;
    }
    private long installed(){try{return getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime;}catch(Exception e){return -1;}}
    /** Android 13+: günlük plan ve ekip bildirimleri için izni bir kez sor. */
    private void askNotificationsOnce(){
        if(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        android.content.SharedPreferences p=getSharedPreferences("display",MODE_PRIVATE);if(p.getBoolean("askedNotify",false))return;
        p.edit().putBoolean("askedNotify",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},41);
    }
    /** Saatli görev kaydedilince bildirimin vaktini söyler, gerekiyorsa izinleri ister. */
    void taskSaved(JSONObject a){
        String info=TaskReminder.describe(a.optString("day"),a.optString("time"));if(info.isEmpty()||isDestroyed())return;
        reminderInfo=Dil.t("Görev kaydedildi.")+" "+info;
        if(TaskReminder.canNotify(this)){event("message",reminderInfo);askExactOnce();}
        else if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},43);
        else event("message",notifyOff());
    }
    private String reminderInfo="";
    private static String notifyOff(){return Dil.t("Görev kaydedildi ama bildirimler kapalı. Hatırlatma için telefonun ayarlarından MrNot bildirimlerini aç.");}
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==DeskExtras.MIC){extras.micAnswer(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);return;}
        if(code==DeskExtras.PLAN){extras.planAnswer(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);return;}
        TaskReminder.refresh(this);if(code!=43)return;
        if(TaskReminder.canNotify(this)){event("message",reminderInfo);askExactOnce();}else event("message",notifyOff());
    }
    private void askExactOnce(){
        android.content.SharedPreferences p=getSharedPreferences("display",MODE_PRIVATE);
        if(TaskReminder.canExact(this)||p.getBoolean("askedExact",false))return;
        p.edit().putBoolean("askedExact",true).apply();
        new AlertDialog.Builder(this).setTitle(Dil.t("Tam vaktinde hatırlat"))
            .setMessage(Dil.t("Bildirimin görevden tam 30 dakika önce gelmesi için açılan ekranda MrNot’a izin ver. İzin vermezsen bildirimin vakti biraz kayabilir."))
            .setNegativeButton(Dil.t("Şimdi değil"),null).setPositiveButton(Dil.t("İzni aç"),(d,w)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}
                catch(ActivityNotFoundException e){event("error",Dil.t("İzin ekranı açılamadı."));}
            }).show();
    }
    private void dailyReminder(){
        boolean on=DailyReminder.enabled(this);
        String[] items=on?new String[]{Dil.t("Hatırlatma saatini değiştir ({0})",Dil.time(DailyReminder.hour(this),DailyReminder.minute(this))),Dil.t("Hatırlatmayı kapat")}:new String[]{Dil.t("Hatırlatmayı aç")};
        new AlertDialog.Builder(this).setTitle(Dil.t("Günlük plan hatırlatması")).setItems(items,(d,i)->{
            if(on&&i==1){DailyReminder.update(this,false,DailyReminder.hour(this),DailyReminder.minute(this));android.widget.Toast.makeText(this,Dil.t("Günlük hatırlatma kapatıldı."),android.widget.Toast.LENGTH_SHORT).show();return;}
            new android.app.TimePickerDialog(this,(v,h,m)->{DailyReminder.update(this,true,h,m);
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},41);
                android.widget.Toast.makeText(this,Dil.t("Her akşam {0}'de yarının planı için hatırlatılacaksın.",Dil.time(h,m)),android.widget.Toast.LENGTH_LONG).show();
                if(web!=null&&ready)web.evaluateJavascript("window.kAccount&&window.kAccount()",null);},DailyReminder.hour(this),DailyReminder.minute(this),!Dil.h12).show();
        }).setNegativeButton(Dil.t("Kapat"),null).show();
    }
    /** Dil seçimi. Seçenekler her dilde aynı yazılır ki yanlış dile geçen geri dönebilsin. */
    private void language(){
        String[] codes={"","tr","en"};
        String now=DilSecimi.choice(this);
        new AlertDialog.Builder(this).setTitle("Dil · Language").setSingleChoiceItems(new String[]{Dil.t("Telefonun dili"),"Türkçe","English"},Arrays.asList(codes).indexOf(now),(d,i)->{ /*kimlik*/
            d.dismiss();if(!codes[i].equals(now))whenSaved(()->{if(DilSecimi.set(this,codes[i])){Widgets.refresh(this);recreate();}});
        }).setNegativeButton(Dil.t("Kapat"),null).show();
    }
    /** Yazılan bir şey yarım kalmışsa önce onu kaydettirir. */
    private void whenSaved(Runnable then){
        if(web==null||!ready){then.run();return;}
        web.evaluateJavascript("!dirty",r->{if("false".equals(r))event("error",Dil.t("Önce açık olan kaydı kaydet ya da kapat."));else then.run();});
    }
    private boolean compactDevice(){
        ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
        return am.isLowRamDevice()||Runtime.getRuntime().availableProcessors()<=2;
    }
    private void openCompact(FrameLayout frame){
        frame.removeAllViews();compact=new CompactDesk(this,frame);ready=true;routeIntent();
    }
    private void back() { if(compact!=null){if(!compact.back())finish();return;} if(ready&&web!=null) web.evaluateJavascript("window.kBack && window.kBack()",r->{ if(!"true".equals(r)) finish(); });else finish(); }
    // API 26–32 use the legacy callback. API 33+ registers OnBackInvokedDispatcher in onCreate.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){back();}
    @Override public void onUserInteraction(){super.onUserInteraction();if(store!=null&&store.opened()) scheduleLock();}
    private void scheduleLock(){handler.removeCallbacks(idleLock);handler.postDelayed(idleLock,5*60*1000L);}
    private void secure(boolean yes){ if(yes)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE); }
    private void lockNow(){store.lock();extras.closePdf();handler.removeCallbacks(idleLock);event("locked","");}
    // Kasadaki nota resim seçilirken açılan ekranda kasa iki dakika açık kalır, yoksa yazılan not kaybolurdu.
    @Override protected void onStop(){ extras.leave();if(store.opened()){if(extras.away()){handler.removeCallbacks(idleLock);handler.postDelayed(idleLock,2*60*1000L);}else lockNow();}super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);extras.save(out);}
    @Override protected void onPause(){front=false;super.onPause();}
    @Override protected void onDestroy(){if(Cloud.instance.screen==this)Cloud.instance.screen=null;handler.removeCallbacks(idleLock);if(prompt!=null)prompt.cancel();google.close();extras.close();store.lock();Smart.release();if(web!=null){web.removeJavascriptInterface("Katman");web.destroy();}super.onDestroy();}
    @Override protected void onResume(){super.onResume();front=true;Rating.visit(this);Cloud.instance.bind();if(ready)event("refresh","");}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(ready)routeIntent();}
    private void routeIntent(){
        Uri u=getIntent().getData();if(u==null)return;
        setIntent(new Intent(this,DeskActivity.class));
        if(!"katman".equals(u.getScheme())||!"desk".equals(u.getAuthority())||u.getPathSegments().isEmpty())return;
        String action=u.getPathSegments().get(0);
        if(!Arrays.asList("tasks","notes","note","newTask","newNote","plan").contains(action))return;
        if(!store.scope().equals(u.getQueryParameter("s"))) { event("error",Dil.t("Bu widget başka bir oturuma ait."));Widgets.refresh(this);return; }
        try {event("route",new JSONObject().put("action",action).put("id",action.equals("plan")?(PlanTile.takeAsk()?"dinle":""):u.getPathSegments().size()>1?u.getPathSegments().get(1):"").toString());}catch(Exception ignored){}
    }
    boolean canVoice(){return extras.can("voice");}
    /** Ekranda açık bir pencere ya da form yoksa çalıştırır. */
    void whenIdle(Runnable then){
        if(web==null||!ready||!front||isFinishing())return;
        web.evaluateJavascript("!window.kIdle||window.kIdle()",r->{if("true".equals(r)&&front&&!isFinishing())then.run();});
    }
    /** Kamera ya da seçici açıkken uygulama kapandıysa sonuç, ekran hazır olmadan gelir. */
    private final List<String[]> late=new ArrayList<>();
    void event(String name,String message) {
        if(!ready&&(name.equals("media")||name.equals("voice"))){late.add(new String[]{name,message});return;}
        if(compact!=null&&!isDestroyed()){compact.event(name,message);return;}
        if(ready&&web!=null&&!isDestroyed()) web.evaluateJavascript("window.kEvent && window.kEvent("+JSONObject.quote(name)+","+JSONObject.quote(message)+")",null);
    }
    /** Sesle plan: onaysız kaydetme seçimi, bu telefonda durur. */
    static boolean planAuto(Context c){return c.getSharedPreferences("display",MODE_PRIVATE).getBoolean("planAuto",false);}
    static void setPlanAuto(Context c,boolean on){c.getSharedPreferences("display",MODE_PRIVATE).edit().putBoolean("planAuto",on).apply();}
    private final class Bridge {
        @JavascriptInterface public boolean compactGraphics(){
            ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
            return am.isLowRamDevice()||Runtime.getRuntime().availableProcessors()<=2||webBroken();
        }
        /** Ekran yazıları, gün ve saat biçimi. Türkçede sözlük gönderilmez. */
        @JavascriptInterface public String texts(){
            try{JSONObject o=new JSONObject().put("choice",DilSecimi.choice(DeskActivity.this));
                return (Dil.en?o.put("words",new JSONObject(Dil.read(getAssets().open("dil/en.json")))).put("locale",Dil.locale.toLanguageTag()).put("h12",Dil.h12):o).toString();}catch(Exception e){return "{}";}
        }
        @JavascriptInterface public String state() {try{return store.view().put("gate",AccountGate.text(AgeCheck.reason(DeskActivity.this))).toString();}catch(Exception e){return "{\"error\":"+JSONObject.quote(Dil.t("Defter okunamadı. Depolamayı ve cihaz kilidini kontrol et."))+"}";}}
        @JavascriptInterface public String mutate(String op,String args) {
            try {JSONObject a=new JSONObject(args);store.change(op,a);Widgets.refresh(DeskActivity.this);if(op.equals("task")&&!a.optBoolean("quiet"))runOnUiThread(()->taskSaved(a));if(op.equals("toggle"))finished(a);return "{\"ok\":true}";}
            catch(Exception e) {String msg=e instanceof IllegalArgumentException||e instanceof IllegalStateException?Dil.t(e.getMessage()):Dil.t("Değişiklik kaydedilemedi. Defterini yeniden açıp dene.");return "{\"error\":"+JSONObject.quote(msg)+"}";}
        }
        /** Görev tamamlandıysa puan penceresi için uygun an olabilir. */
        private void finished(JSONObject a) throws Exception {
            JSONObject b=store.publicView();org.json.JSONArray tasks=b.getJSONArray("tasks");int i=DeskStore.find(tasks,a.optString("id"));
            if(i>=0&&tasks.getJSONObject(i).optBoolean("done")){int n=tasks.length()+b.getJSONArray("notes").length();runOnUiThread(()->Rating.consider(DeskActivity.this,n));}
        }
        @JavascriptInterface public void stash(String text){try{store.stash(text);}catch(Exception e){android.util.Log.w("MrNot","taslak",e);}}
        @JavascriptInterface public String takeStash(){try{return store.takeStash();}catch(Exception e){return "";}}
        @JavascriptInterface public boolean can(String what){return what.equals("ask")?AskDesk.on(DeskActivity.this):extras.can(what);}
        @JavascriptInterface public String askPack(){try{return AskPack.state(DeskActivity.this).toString();}catch(Exception e){return "{\"state\":\"olmaz\",\"why\":\"\"}";}}
        @JavascriptInterface public void ask(String request){AskDesk.run(DeskActivity.this,store,request,json->runOnUiThread(()->event("ask",json)));}
        @JavascriptInterface public void askCancel(){AskDesk.cancel();}
        @JavascriptInterface public void noteTasks(String text){Smart.noteTasks(DeskActivity.this,text,json->runOnUiThread(()->event("noteTasks",json)));}
        @JavascriptInterface public void request(String action){runOnUiThread(()->command(action));}
        @JavascriptInterface public void suggest(String text,String day,int id){Smart.suggest(DeskActivity.this,text,day,id,json->runOnUiThread(()->event("suggest",json)));}
        @JavascriptInterface public void prepareSuggest(){Smart.prepare(DeskActivity.this);}
        @JavascriptInterface public String planRead(String text){try{return PlanTalk.hear(text,java.time.LocalDateTime.now()).toString();}catch(Exception e){android.util.Log.w("MrNot","plan",e);return "[]";}}
        @JavascriptInterface public boolean planAuto(){return DeskActivity.planAuto(DeskActivity.this);}
        @JavascriptInterface public void setPlanAuto(boolean on){DeskActivity.setPlanAuto(DeskActivity.this,on);}
        @JavascriptInterface public String reminder(){return DailyReminder.label(DeskActivity.this);}
    }
    void command(String action) {
        try {
            switch(action){
                case "vault": case "device": authenticate(action);break;
                case "lock": lockNow();break;
                case "publicScreen": if(!store.opened()&&pendingAuth.isEmpty())secure(false);break;
                case "teams":
                    if(closed())break;
                    if (!"google".equals(store.view().optString("kind")) || com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser()==null) {
                        new AlertDialog.Builder(this).setTitle(Dil.t("Ekip defterleri")).setMessage(Dil.t("Bir ekip oluşturmak veya davet almak için Google hesabınla giriş yap.")).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Google ile giriş"),(d,w)->signIn()).show();
                    } else startActivity(new Intent(this,TeamActivity.class));
                    break;
                case "google": signIn();break;
                case "dailyReminder": dailyReminder();break;
                case "language": language();break;
                case "privacy": case "deletion":
                    String path=Dil.en?action.equals("privacy")?"privacy":"delete-account":action.equals("privacy")?"gizlilik":"hesap-silme"; /*kimlik*/
                    startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://mrnot-dd4e8.web.app/"+path)));break;
                case "eraseLocal":
                    String scope=store.scope();
                    new AlertDialog.Builder(this).setTitle(Dil.t("Bu defteri telefondan sil?"))
                        .setMessage(Dil.t("Bu profildeki yerel notlar, görevler, bekleyen değişiklikler, resimler, ses kayıtları, çöp kutusu ve gizli kasa kalıcı olarak silinir. Resimlerin ve ses kayıtlarının bulutta kopyası yoktur. Bulut hesabını silmek için Hesap silme seçeneğini kullan."))
                        .setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Telefondan sil"),(dialog,which)->{
                            if(!scope.equals(store.scope()))return;
                            try{Cloud.instance.detach();com.google.firebase.auth.FirebaseAuth.getInstance().signOut();store.eraseLocal(scope);google.clear();Widgets.refresh(this);secure(false);event("session",Dil.t("Yerel defter silindi."));}
                            catch(Exception ex){event("error",Dil.t("Yerel defter silinemedi."));}
                        }).show();break;
                case "signout": Cloud.instance.detach();com.google.firebase.auth.FirebaseAuth.getInstance().signOut();store.connect("guest","guest",DeskStore.GUEST,"");Widgets.refresh(this);event("session",Dil.t("Misafir defterin açıldı."));google.clear();break;
                case "widgetTasks": case "widgetNotes":
                    AppWidgetManager m=AppWidgetManager.getInstance(this);
                    boolean sent=m.isRequestPinAppWidgetSupported()&&m.requestPinAppWidget(new ComponentName(this,action.equals("widgetTasks")?TaskWidget.class:NoteWidget.class),null,null);
                    if(!sent)event("message",Dil.t("Ana ekranda boş bir alana basılı tut. Widget’lar menüsünden MrNot’u seç.")); break;
                case "ask:off": case "ask:on": AskDesk.set(this,action.equals("ask:on"));event("askState","");break;
                case "pack:wifi": case "pack:any": AskPack.get(this,action.equals("pack:any"));event("askState","");break;
                case "pack:stop": AskPack.stop(this);event("askState","");break;
                case "pack:delete": AskPack.delete(this);event("askState","");break;
                case "planTile": PlanTile.add(this);break;
                default: extras.command(action);
            }
        }catch(Exception e){event("error",Dil.t("İşlem tamamlanamadı. Cihaz ayarlarını kontrol edip yeniden dene."));}
    }
    /** Hesap kapalıysa nedenini gösterir. */
    private boolean closed(){
        String why=AccountGate.text(AgeCheck.reason(this));if(why.isEmpty())return false;
        new AlertDialog.Builder(this).setTitle(Dil.t("Google hesabı ve ekipler")).setMessage(why).setPositiveButton(Dil.t("Kapat"),null).show();return true;
    }
    private void signIn(){AgeCheck.refresh(this,()->{if(!closed())google.start();});}
    private void authenticate(String which) throws Exception {
        if(!pendingAuth.isEmpty())return;
        KeyguardManager k=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(!k.isDeviceSecure()){event("error",Dil.t("Önce telefonun Ayarlar bölümünden bir ekran kilidi belirle, sonra tekrar dene."));return;}
        if(which.equals("vault"))store.prepareVault();
        secure(true);pendingAuth=which;
        String title=which.equals("vault")?Dil.t("MrNot kasasını aç"):Dil.t("Cihaz oturumu aç");
        if(Build.VERSION.SDK_INT>=30){
            prompt=new CancellationSignal();
            new BiometricPrompt.Builder(this).setTitle(title).setSubtitle(Dil.t("Telefonunun ekran kilidiyle doğrula."))
              .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG|BiometricManager.Authenticators.DEVICE_CREDENTIAL)
              .build().authenticate(prompt,getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult ignored){authDone(true);}
                @Override public void onAuthenticationError(int code,CharSequence msg){authDone(false);}
              });
        }else {
            Intent i=k.createConfirmDeviceCredentialIntent(title,Dil.t("Telefonunun ekran kilidini kullan."));
            if(i!=null)startActivityForResult(i,71);else authDone(false);
        }
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(store.opened())scheduleLock();if(extras.result(req,result,data))return;if(req==71)authDone(result==RESULT_OK);}
    private void authDone(boolean success) {
        String which=pendingAuth;pendingAuth="";prompt=null;
        if(!success){if(!store.opened())secure(false);event("error",Dil.t("Doğrulama iptal edildi."));return;}
        try {
            if(which.equals("vault")){store.unlock();scheduleLock();event("unlocked","");}
            else if(which.equals("device")){Cloud.instance.detach();com.google.firebase.auth.FirebaseAuth.getInstance().signOut();store.connect("device","local",CIHAZ,"");secure(false);Widgets.refresh(this);event("session",Dil.t("Cihaz defterin açıldı."));}
        }catch(Exception e){store.lock();secure(false);event("error",Dil.t("Kasa anahtarı açılamadı. Ekran kilidini kontrol et."));}
    }
    void googleConnected(JSONObject id) {
        try {
            String email=id.optString("email","");
            store.connect("google",id.getString("sub"),id.optString("name",email.isEmpty()?Dil.t("Google hesabı"):email) /*ad*/,email);
            Cloud.instance.bind();Widgets.refresh(this);secure(false);event("session",Dil.t("Google defterin açıldı."));
            int count=store.guestImport(false);
            String targetScope=store.scope();
            if(count>0)new android.app.AlertDialog.Builder(this).setTitle(Dil.t("Misafir defterini kopyala"))
                .setMessage(Dil.n(count,"{0} not ve görevi {1} hesabına kopyalamak ister misin? Misafir defterin ve gizli kasan bu telefonda kalır.",email))
                .setNegativeButton(Dil.t("Şimdi değil"),null).setPositiveButton(Dil.t("Kopyala"),(dialog,w)->{
                    try{if(targetScope.equals(store.scope())){store.guestImport(true);Widgets.refresh(this);event("refresh","");}}
                    catch(Exception e){event("error",Dil.t("Kayıtlar kopyalanamadı."));}
                }).show();
        }catch(Exception e){event("error",Dil.t("Oturum kaydedilemedi."));}
    }
}
