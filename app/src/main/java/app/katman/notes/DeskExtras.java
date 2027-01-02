package app.katman.notes;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;
import android.view.WindowManager;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Telefonun başka ekranlarını ya da donanımını kullanan 1.9 işleri: yedek dosyası, resim seçme, kamera, ses kaydı, konuşma. */
final class DeskExtras {
    private static final int SAVE=81,OPEN=82,PICK=83,CAMERA=84,VOICE=85,PDF=86;
    static final int MIC=44,PLAN=45;
    private static final int LIMIT=10*60*1000;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static boolean swept;
    private final DeskActivity a;private final DeskStore store;private final Handler main=new Handler(Looper.getMainLooper());
    /** Kasadaki nota ek seçilirken açılan ekran; kasa bu sırada hemen kilitlenmez. */
    private boolean away,secret;private File photo;

    DeskExtras(DeskActivity a,Bundle saved){
        this.a=a;store=DeskStore.get(a);ear=new PlanEar(a);
        if(saved!=null){secret=saved.getBoolean("ek.kasa");limit=saved.getInt("ek.sayi",1);String f=saved.getString("ek.foto","");if(!f.isEmpty())photo=new File(photos(),f);}
        if(swept)return;swept=true;
        IO.execute(()->{try{File[] left=photos().listFiles();if(left!=null)for(File f:left)if(System.currentTimeMillis()-f.lastModified()>Trash.DAY){File[] in=f.listFiles();if(in!=null)for(File x:in)x.delete();f.delete();}store.sweep(7*Trash.DAY);}catch(Exception e){Log.w("MrNot","temizlik",e);}});
    }
    void save(Bundle out){out.putBoolean("ek.kasa",secret);out.putInt("ek.sayi",limit);if(photo!=null)out.putString("ek.foto",photo.getName());}
    private File photos(){return new File(a.getCacheDir(),"foto");}
    boolean away(){return away;}
    private void error(String s){a.event("error",s);}
    private static JSONObject json(){return new JSONObject();}
    private void send(String event,JSONObject o){main.post(()->a.event(event,o.toString()));}
    private void fail(Exception e,String message){Log.w("MrNot",message,e);main.post(()->error(e instanceof IllegalArgumentException||e instanceof IllegalStateException?Dil.t(e.getMessage()):message));}

    boolean can(String what){
        PackageManager p=a.getPackageManager();
        switch(what){
            case "voice":return speech().resolveActivity(p)!=null;
            case "camera":return p.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)&&new Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(p)!=null;
            case "record":return p.hasSystemFeature(PackageManager.FEATURE_MICROPHONE);
            case "noteTasks":case "pdf":return true;
            case "listen":return p.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)&&PlanEar.can(a);
            default:return false;
        }
    }
    /** Tanınan bir komutsa çalıştırır. */
    boolean command(String action) throws Exception {
        String[] x=action.split(":");
        switch(x[0]){
            case "backup":open(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,Dil.t("MrNot-yedek-{0}",LocalDate.now())+".zip"),SAVE,false);return true;
            case "restoreBackup":open(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),OPEN,false);return true;
            case "pick":pick(x[1].equals("1"),Integer.parseInt(x[2]));return true;
            case "pdf":secret=x[1].equals("1");open(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf"),PDF,secret);return true;
            case "pdfShare":sharePdf(new JSONObject(action.substring(9)));return true;
            case "camera":camera(x[1].equals("1"));return true;
            case "record":secret=x[1].equals("1");
                if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)record();else a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);return true;
            case "planListen":stopSound();
                if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)ear.start();else a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},PLAN);return true;
            case "planStop":ear.finish();return true;
            case "planCancel":ear.cancel();return true;
            case "recordStop":finishRecording(true);return true;
            case "recordCancel":finishRecording(false);return true;
            case "play":play(x[1]);return true;
            case "stopSound":stopSound();return true;
            case "voice":open(speech(),VOICE,false);return true;
        }
        return false;
    }
    private boolean launch(Intent i,int code,boolean vault){
        away=vault;
        try{a.startActivityForResult(i,code);return true;}catch(ActivityNotFoundException|SecurityException e){away=false;return false;}
    }
    private void open(Intent i,int code,boolean vault){if(!launch(i,code,vault))error(Dil.t("Bu telefonda bunu açacak bir uygulama bulunamadı."));}
    private static Intent speech(){
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,Dil.speech()).putExtra(RecognizerIntent.EXTRA_PROMPT,Dil.t("Şimdi konuş"));
    }

    /** Sonuç buraya aitse true. */
    boolean result(int code,int result,Intent data){
        if(code<SAVE||code>PDF)return false;
        away=false;boolean ok=result==android.app.Activity.RESULT_OK;Uri uri=data==null?null:data.getData();
        if(code==CAMERA){File f=photo;photo=null;if(f==null)return true;if(ok&&f.length()>0)add(Collections.singletonList(Uri.fromFile(f)),secret,f);else f.delete();return true;}
        if(!ok)return true;
        switch(code){
            case SAVE:if(uri!=null)save(uri);break;
            case OPEN:if(uri!=null)inspect(uri);break;
            case VOICE:
                ArrayList<String> said=data==null?null:data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if(said!=null&&!said.isEmpty())try{a.event("voice",json().put("text",said.get(0)).toString());}catch(Exception ignored){}
                break;
            case PDF:if(uri!=null)addPdf(uri,secret);break;
            case PICK:
                List<Uri> all=new ArrayList<>();ClipData many=data==null?null:data.getClipData();
                if(many!=null)for(int i=0;i<many.getItemCount();i++)all.add(many.getItemAt(i).getUri());else if(uri!=null)all.add(uri);
                if(!all.isEmpty())add(all.subList(0,Math.min(all.size(),limit)),secret,null);
        }
        return true;
    }

    // ---- Yedek ----
    private void save(Uri to){
        String scope=store.scope();
        IO.execute(()->{
            try{
                String json=Backup.write(store.bookForBackup(),a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName,System.currentTimeMillis());int missing;
                OutputStream out;try{out=a.getContentResolver().openOutputStream(to,"wt");}catch(FileNotFoundException|IllegalArgumentException e){out=a.getContentResolver().openOutputStream(to,"w");}
                if(out==null)throw new IOException("dosya");
                missing=BackupZip.write(new BufferedOutputStream(out,1<<16),json,store::openMedia);
                store.backedUp(scope);JSONObject b=new JSONObject(json);
                send("backedUp",json().put("message",Dil.t("Yedek kaydedildi: {0}, {1}.",Dil.n(b.getJSONArray("notes").length(),Dil.t("{0} not")),Dil.n(b.getJSONArray("tasks").length(),Dil.t("{0} görev")))+(missing>0?" "+Dil.n(missing,"{0} ek okunamadığı için eklenemedi."):"")));
            }catch(Exception e){
                try{DocumentsContract.deleteDocument(a.getContentResolver(),to);}catch(Exception ignored){}   // yarım dosya kalmasın
                fail(e,Dil.t("Yedek kaydedilemedi. Başka bir klasör seçip dene."));
            }
        });
    }
    private InputStream read(Uri from) throws IOException {
        InputStream in=a.getContentResolver().openInputStream(from);if(in==null)throw new IOException("dosya");return new BufferedInputStream(in,1<<16);
    }
    private void inspect(Uri from){
        String scope=store.scope();
        IO.execute(()->{
            try{
                JSONObject backup=Backup.read(BackupZip.readBook(read(from)));Backup.Plan p=store.planRestore(backup);
                if(p.total()==0){main.post(()->a.event("message",Dil.t("Bu yedekteki kayıtların hepsi zaten defterinde.")));return;}
                List<String> parts=new ArrayList<>();if(p.notes>0)parts.add(Dil.n(p.notes,"{0} not"));if(p.tasks>0)parts.add(Dil.n(p.tasks,"{0} görev"));
                String text=(parts.isEmpty()?"":Dil.n(p.notes+p.tasks,"{1} eklenecek.",String.join(Dil.t(" ve "),parts))+" ")+(p.updated>0?Dil.n(p.updated,"{0} kayıt yedekten güncellenecek.")+" ":"")+(p.skipped>0?Dil.n(p.skipped,"{0} kayıt okunamadığı için atlanacak.")+" ":"")+Dil.t("Defterindeki hiçbir kayıt silinmez.");
                main.post(()->{if(!a.isDestroyed()&&!a.isFinishing())new AlertDialog.Builder(a).setTitle(Dil.t("Yedekten geri yükle")).setMessage(text).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Geri yükle"),(d,w)->restore(from,scope,backup,p)).show();});
            }catch(Exception e){fail(e,Dil.t("Yedek dosyası açılamadı. Dosyayı telefona indirip yeniden dene."));}
        });
    }
    private void restore(Uri from,String scope,JSONObject backup,Backup.Plan p){
        IO.execute(()->{
            try{
                BackupZip.readMedia(read(from),p.media(),store::restoreMedia);int missing=store.restore(scope,backup);Widgets.refresh(a);
                send("restored",json().put("message",Dil.n(p.total(),"{0} kayıt geri yüklendi.")+(missing>0?" "+Dil.n(missing,"{0} resim ya da ses yedekte bulunamadı."):"")));
            }catch(Exception e){fail(e,Dil.t("Geri yükleme tamamlanamadı. Telefonda yer açıp yeniden dene."));}
        });
    }

    // ---- Resim ----
    private int limit=1;
    private void pick(boolean vault,int max){
        secret=vault;limit=Math.max(1,max);
        if(Build.VERSION.SDK_INT>=33){
            Intent i=new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");int n=Math.min(limit,MediaStore.getPickImagesMaxLimit());if(n>1)i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,n);
            if(launch(i,PICK,vault))return;
        }
        open(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,limit>1),PICK,vault);
    }
    private void camera(boolean vault) throws Exception {
        secret=vault;File dir=photos();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("foto");
        photo=File.createTempFile("cek",".jpg",dir);Uri to=androidx.core.content.FileProvider.getUriForFile(a,a.getPackageName()+".foto",photo);
        Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,to).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("",to));open(i,CAMERA,vault);
    }
    private void add(List<Uri> pictures,boolean vault,File temporary){
        IO.execute(()->{
            JSONArray files=new JSONArray();int failed=0;
            for(Uri u:pictures)try{Pictures p=Pictures.load(a.getContentResolver(),u);files.put(store.addMedia(json().put("type","image").put("w",p.width).put("h",p.height),p.full,p.small,vault));}
                catch(Exception|OutOfMemoryError e){Log.w("MrNot","resim",e);failed++;}
            if(temporary!=null)temporary.delete();
            try{send("media",json().put("files",files).put("failed",failed));}catch(Exception ignored){}
        });
    }
    /** Arayüzün istediği resim: "KIMLIK" ya da küçük hâli için "KIMLIK.k". */
    InputStream picture(String name){
        int dot=name.indexOf(".p");if(dot>0)return pdfPage(name.substring(0,dot),name.substring(dot+2));
        boolean small=name.endsWith(".k");
        try{byte[] b=store.openMedia(small?name.substring(0,name.length()-2):name,small);return b==null?null:new ByteArrayInputStream(b);}
        catch(Exception e){Log.w("MrNot","resim",e);return null;}
    }

    // ---- PDF ----
    private PdfPages pdf;private String pdfId="";
    private void addPdf(Uri from,boolean vault){
        IO.execute(()->{
            JSONArray files=new JSONArray();
            try{
                byte[] b;try(InputStream in=read(from)){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] part=new byte[65536];for(int n;(n=in.read(part))>0;){if(o.size()+n>Media.MAX_BYTES)throw new IllegalArgumentException(Dil.t("Bu PDF çok büyük. En çok 24 MB eklenebilir."));o.write(part,0,n);}b=o.toByteArray();}
                if(!PdfPages.looks(b))throw new IllegalArgumentException(Dil.t("Bu dosya bir PDF değil."));
                String name="";try(android.database.Cursor c=a.getContentResolver().query(from,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);}catch(Exception ignored){}
                name=name.replaceAll("(?i)\\.pdf$","");
                try(PdfPages p=new PdfPages(b,a.getNoBackupFilesDir())){
                    if(p.count()<1||p.count()>DeskStore.MAX_PAGES)throw new IllegalArgumentException(Dil.t("Bu PDF'nin sayfaları açılamadı."));
                    files.put(store.addMedia(json().put("type","pdf").put("name",name).put("pages",p.count()),b,p.jpeg(0,PdfPages.THUMB,80),vault));
                }catch(SecurityException e){throw new IllegalArgumentException(Dil.t("Parolalı PDF eklenemez. Parolasını kaldırıp yeniden dene."));}
                send("media",json().put("files",files).put("failed",0));
            }catch(OutOfMemoryError e){main.post(()->error(Dil.t("Bu PDF'yi açmak için telefonda yeterli boş bellek yok.")));}
            catch(Exception e){fail(e,Dil.t("PDF açılamadı. Dosyayı telefona indirip yeniden dene."));}
        });
    }
    private InputStream pdfPage(String id,String page){
        if(!page.matches("\\d{1,4}"))return null;
        synchronized(this){
            try{
                if(pdf==null||!pdfId.equals(id)){closePdf();byte[] b=store.openMedia(id,false);if(b==null)return null;pdf=new PdfPages(b,a.getNoBackupFilesDir());pdfId=id;}
                int n=Integer.parseInt(page);return n<pdf.count()?new ByteArrayInputStream(pdf.jpeg(n,PdfPages.LONG_SIDE,88)):null;
            }catch(Exception|OutOfMemoryError e){Log.w("MrNot","pdf",e);closePdf();return null;}
        }
    }
    /** Açık PDF bellekten ve diskten bırakılır; kasa kilitlenince sayfaları artık açılamaz. */
    synchronized void closePdf(){if(pdf!=null)pdf.close();pdf=null;pdfId="";}
    private void sharePdf(JSONObject r) throws Exception {
        String id=r.getString("id"),name=r.optString("name").replaceAll("[^\\p{L}\\p{N} ._-]+"," ").trim();JSONObject ink=r.optJSONObject("ink");
        a.event("message",Dil.t("PDF hazırlanıyor…"));
        IO.execute(()->{
            File to=null;
            try{
                byte[] b=store.openMedia(id,false);if(b==null)throw new IllegalArgumentException(Dil.t("PDF bulunamadı."));
                File dir=new File(photos(),UUID.randomUUID().toString());if(!dir.mkdirs())throw new IOException("klasör");to=new File(dir,(name.isEmpty()?"MrNot":name.length()>80?name.substring(0,80):name)+".pdf");
                try(PdfPages p=new PdfPages(b,a.getNoBackupFilesDir());OutputStream o=new BufferedOutputStream(new FileOutputStream(to),1<<16)){
                    PdfWrite w=new PdfWrite(o);
                    for(int i=0;i<p.count();i++){
                        byte[] j=p.jpeg(i,1800,82);float[] s=p.size(i);android.graphics.BitmapFactory.Options q=new android.graphics.BitmapFactory.Options();q.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(j,0,j.length,q);
                        JSONObject page=ink==null?null:ink.optJSONObject(String.valueOf(i));w.page(j,q.outWidth,q.outHeight,s[0],s[1],page==null?Collections.emptyList():Drawing.strokes(page));
                    }
                    w.end();
                }
                Uri u=androidx.core.content.FileProvider.getUriForFile(a,a.getPackageName()+".foto",to);Intent i=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("",u));
                main.post(()->{if(!a.isDestroyed()&&!a.isFinishing())a.startActivity(Intent.createChooser(i,null));});
            }catch(Exception|OutOfMemoryError e){if(to!=null)to.delete();fail(e instanceof Exception?(Exception)e:new IOException("bellek"),Dil.t("PDF hazırlanamadı. Telefonda yer açıp yeniden dene."));}
        });
    }

    // ---- Sesle plan ----
    private final PlanEar ear;
    void planAnswer(boolean granted){if(granted)ear.start();else try{a.event("plan",json().put("state","error").put("text",Dil.t("Mikrofon izni verilmedi. İzni telefonun ayarlarından açabilirsin.")).toString());}catch(Exception ignored){}}

    // ---- Ses kaydı ----
    private MediaRecorder recorder;private ParcelFileDescriptor tape;private long started;private AudioFocusRequest focus;
    private void hush(boolean on){
        AudioManager m=a.getSystemService(AudioManager.class);
        if(on){focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).build();m.requestAudioFocus(focus);}
        else if(focus!=null){m.abandonAudioFocusRequest(focus);focus=null;}
    }
    void micAnswer(boolean granted){if(granted)record();else error(Dil.t("Ses kaydı için mikrofon izni gerekiyor. İzni telefonun ayarlarından açabilirsin."));}
    @SuppressWarnings("deprecation")
    private void record(){
        if(recorder!=null)return;
        stopSound();
        try{
            // Dosyanın adı hemen silinir: kayıt sürerken bile diskte açılabilecek bir dosya kalmaz.
            File f=File.createTempFile("ses",".tmp",a.getNoBackupFilesDir());tape=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_WRITE);f.delete();
            recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(a):new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(1);recorder.setAudioSamplingRate(44100);recorder.setAudioEncodingBitRate(64000);recorder.setMaxDuration(LIMIT);
            recorder.setOnInfoListener((r,what,extra)->{if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED)main.post(()->finishRecording(true));});
            recorder.setOnErrorListener((r,what,extra)->main.post(()->{finishRecording(false);error(Dil.t("Ses kaydı kesildi."));}));
            recorder.setOutputFile(tape.getFileDescriptor());hush(true);recorder.prepare();recorder.start();started=SystemClock.elapsedRealtime();
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);a.event("record","{\"on\":true}");
        }catch(Exception e){Log.w("MrNot","kayıt",e);drop();error(Dil.t("Ses kaydı başlatılamadı. Mikrofonu kullanan başka uygulama varsa kapat."));}
    }
    private void drop(){
        if(recorder!=null)recorder.release();recorder=null;hush(false);a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(tape!=null)try{tape.close();}catch(IOException ignored){}
        tape=null;
    }
    private void finishRecording(boolean keep){
        if(recorder==null)return;
        long ms=SystemClock.elapsedRealtime()-started;byte[] sound=null;
        try{recorder.stop();if(keep){Os.lseek(tape.getFileDescriptor(),0,OsConstants.SEEK_SET);sound=BackupZip.all(new FileInputStream(tape.getFileDescriptor()),Media.MAX_BYTES);}}
        catch(Exception e){Log.w("MrNot","kayıt",e);}       // çok kısa kayıtta stop() hata verir
        drop();
        if(!keep){a.event("record","{\"on\":false}");return;}
        if(sound==null||!BackupZip.sound(sound)||ms<500){a.event("record","{\"on\":false}");error(Dil.t("Kayıt çok kısa oldu. Yeniden dene."));return;}
        try{a.event("media",json().put("files",new JSONArray().put(store.addMedia(json().put("type","audio").put("ms",Math.min(ms,LIMIT)),sound,null,secret))).toString());}
        catch(Exception e){a.event("record","{\"on\":false}");fail(e,Dil.t("Ses kaydı saklanamadı."));}
    }

    // ---- Ses çalma ----
    private MediaPlayer player;private String playing="";
    private final Runnable tick=new Runnable(){@Override public void run(){if(player!=null&&player.isPlaying()){sound(true);main.postDelayed(this,500);}}};
    private void sound(boolean on){try{a.event("audio",json().put("id",playing).put("on",on).put("pos",player==null?0:player.getCurrentPosition()).toString());}catch(Exception ignored){}}
    private void play(String id) throws Exception {
        if(player!=null&&playing.equals(id)){if(player.isPlaying()){player.pause();sound(false);}else{hush(true);player.start();tick.run();}return;}
        stopSound();byte[] b=store.openMedia(id,false);if(b==null){error(Dil.t("Ses kaydı bulunamadı."));return;}
        playing=id;player=new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        player.setDataSource(new MediaDataSource(){
            @Override public int readAt(long at,byte[] to,int offset,int size){if(at>=b.length)return -1;int n=(int)Math.min(size,b.length-at);System.arraycopy(b,(int)at,to,offset,n);return n;}
            @Override public long getSize(){return b.length;}
            @Override public void close(){}
        });
        player.setOnCompletionListener(p->stopSound());player.setOnErrorListener((p,what,extra)->{stopSound();error(Dil.t("Ses kaydı çalınamadı."));return true;});
        try{player.prepare();}catch(IOException e){stopSound();error(Dil.t("Ses kaydı çalınamadı."));return;}
        hush(true);player.start();tick.run();
    }
    private void stopSound(){
        main.removeCallbacks(tick);if(player==null)return;
        player.release();player=null;hush(false);sound(false);playing="";
    }

    /** Uygulama arka plana geçerken: ses durur, süren kayıt nota eklenir. Kasadaki kayıt, kasa kilitleneceği için bırakılır. */
    void leave(){ear.leave();closePdf();stopSound();finishRecording(!secret);}
    void close(){ear.cancel();closePdf();main.removeCallbacksAndMessages(null);if(player!=null){player.release();player=null;}if(recorder!=null)drop();}
}
