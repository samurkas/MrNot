package app.katman.notes;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import java.util.*;

/** Private, invitation-only notebooks. Owners invite members by e-mail; invitees join automatically
 *  when they sign in with that Google account. Personal and vault records never enter these queries. */
public final class TeamActivity extends ComponentActivity {
    private static final int BG=0xff131917, PANEL=0xff233029, PAPER=0xffdce8d8,
        FG=0xfff0f5eb, MUTE=0xffb4c6b8, INK=0xff1d3225, MINT=0xffbaf2cd;
    private FirebaseUser user;
    private final FirebaseFirestore db=FirebaseFirestore.getInstance();
    private final List<ListenerRegistration> listeners=new ArrayList<>();
    private LinearLayout page, toolbar, feed;
    private TextView title;
    private DocumentReference team, post;
    private String teamName="", owner="";
    private List<String> members=Collections.emptyList(), invited=Collections.emptyList();
    private Map<String,String> joined=Collections.emptyMap();
    private final Set<String> accepting=new HashSet<>();
    private static final java.util.regex.Pattern EMAIL=java.util.regex.Pattern.compile("[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");
    private int generation;
    private FirebaseAuth.AuthStateListener authListener;
    private DocumentSnapshot current;
    private List<DocumentSnapshot> comments=Collections.emptyList(), votes=Collections.emptyList();
    private boolean confirmedMembership, managing;
    private AlertDialog editing;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);DilSecimi.load(this);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){back();}
        });
        user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||AgeCheck.stops(this)){finish();return;}
        if(saved!=null && user.getUid().equals(saved.getString("user")) && saved.getString("team")!=null) {
            team=db.collection("teams").document(saved.getString("team"));
            if(saved.getString("post")!=null)post=team.collection("posts").document(saved.getString("post"));
            managing=saved.getBoolean("managing");
        }
        String fromTeam=getIntent().getStringExtra("team");
        if(saved==null&&fromTeam!=null&&fromTeam.matches("[A-Za-z0-9]{1,64}")){
            team=db.collection("teams").document(fromTeam);String fromPost=getIntent().getStringExtra("post");
            if(fromPost!=null&&fromPost.matches("[A-Za-z0-9]{1,64}"))post=team.collection("posts").document(fromPost);
        }
        authListener=a->{if(a.getCurrentUser()==null||!user.getUid().equals(a.getCurrentUser().getUid()))finish();};
        FirebaseAuth.getInstance().addAuthStateListener(authListener);
    }
    private boolean reopen;
    /** Açık bir form varken ekran yenilenmez: başka uygulamadan adres kopyalayıp dönünce yazılanlar durur. */
    @Override protected void onStart(){super.onStart();if(user==null)return;if(editing!=null&&editing.isShowing())reopen=true;else open();}
    @Override protected void onStop(){clearListeners();if(user!=null&&prefs().getBoolean("accepted",false))TeamNotifyWorker.markSeen(this,user.getUid());super.onStop();}
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){super.onRequestPermissionsResult(code,perms,results);
        if(code==42&&(results.length==0||results[0]!=android.content.pm.PackageManager.PERMISSION_GRANTED))toast(Dil.t("Bildirim izni verilmedi. Android ayarlarından açabilirsin."));
        if(code==42&&team==null)open();}
    private boolean canNotify(){return android.os.Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    private void askNotify(){if(!canNotify())requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},42);}
    private void toggleNotify(){boolean on=!TeamNotifyWorker.enabled(this,user.getUid());prefs().edit().putBoolean("notify",on).apply();
        if(on)askNotify();toast(on?Dil.t("Yeni not ve anketlerde bildirim alacaksın."):Dil.t("Ekip bildirimleri kapatıldı."));open();}
    @Override protected void onDestroy(){if(authListener!=null)FirebaseAuth.getInstance().removeAuthStateListener(authListener);super.onDestroy();}
    @Override public void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(user!=null)b.putString("user",user.getUid());if(team!=null)b.putString("team",team.getId());if(post!=null)b.putString("post",post.getId());b.putBoolean("managing",managing);}
    private void back(){if(managing)managing=false;else if(post!=null)post=null;else if(team!=null)team=null;else{finish();return;}open();}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void pad(View v,int n){int p=dp(n);v.setPadding(p,p,p,p);}
    private GradientDrawable bg(int color,int radius){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;}
    private TextView line(LinearLayout into,String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size<20?Math.max(15,size+2):size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));into.addView(t);return t;
    }
    private void gap(LinearLayout into,int n){into.addView(new View(this),1,dp(n));}
    private void action(LinearLayout into,String text,Runnable fn){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(18);b.setTextColor(INK);b.setBackground(bg(MINT,15));b.setMinHeight(dp(56));into.addView(b,-1,-2);b.setOnClickListener(v->fn.run());gap(into,10);
    }
    /** Ana işlem dışındaki düğmeler: koyu zemin, böylece ekranda tek bir belirgin düğme kalır. */
    private Button secondary(String text,Runnable fn){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(16);b.setTextColor(FG);
        GradientDrawable d=bg(PANEL,15);d.setStroke(dp(1),0xff4d5a52);b.setBackground(d);b.setMinHeight(dp(52));b.setPadding(dp(8),dp(6),dp(8),dp(6));b.setOnClickListener(v->fn.run());return b;
    }
    private void secondaryAction(LinearLayout into,String text,Runnable fn){into.addView(secondary(text,fn),-1,-2);gap(into,10);}
    private void pair(LinearLayout into,Button left,Button right){
        LinearLayout row=new LinearLayout(this);into.addView(row,-1,-2);
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-1,1),b=new LinearLayout.LayoutParams(0,-1,1);b.leftMargin=dp(10);
        row.addView(left,a);row.addView(right,b);gap(into,10);
    }
    private LinearLayout card(int color){
        LinearLayout c=column();pad(c,16);c.setBackground(bg(color,16));feed.addView(c,-1,-2);gap(feed,10);return c;
    }
    private void frame(){
        LinearLayout root=column();root.setBackgroundColor(BG);setContentView(root);
        if(android.os.Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);return in;});
        ScrollView scroll=new ScrollView(this);root.addView(scroll,-1,-1);page=column();pad(page,20);scroll.addView(page);
        TextView back=line(page,"‹   "+(post!=null||managing?Dil.t("Ekip defteri"):team!=null?Dil.t("Ekiplerim"):Dil.t("Çalışma masam")),16,MINT,true);
        back.setMinHeight(dp(48));back.setGravity(Gravity.CENTER_VERTICAL);back.setOnClickListener(v->back());
        title=line(page,team==null?Dil.t("Ekip defterleri"):Dil.t("Ekip defteri"),30,FG,true);gap(page,16);
        toolbar=column();page.addView(toolbar);feed=column();page.addView(feed);line(feed,Dil.t("Yükleniyor…"),14,MUTE,false);
    }
    private void clearListeners(){generation++;for(ListenerRegistration l:listeners)l.remove();listeners.clear();}
    private void open(){
        clearListeners();AlertDialog form=editing;editing=null;if(form!=null)form.dismiss();confirmedMembership=false;current=null;members=Collections.emptyList();comments=Collections.emptyList();votes=Collections.emptyList();
        int g=generation;reopen=false;frame();
        if(!prefs().getBoolean("accepted",false)) {
            title.setText(Dil.t("Ekip defterleri"));feed.removeAllViews();
            line(feed,Dil.t("Ekip üyeleri burada yazdığın notları, yorumları, profil adını ve Google e-posta adresini görebilir. Oylar üye hesabına bağlıdır. Bir ekibe e-posta adresinle davet edildiğinde ekip otomatik olarak listende görünür; istediğin zaman ayrılabilirsin."),16,FG,false);gap(feed,12);
            line(feed,Dil.t("Taciz, tehdit, nefret söylemi, yasa dışı içerik ve izinsiz kişisel bilgi paylaşımı yasaktır. Paylaşım menüsünden içeriği bildirebilir veya yazarını engelleyebilirsin."),15,MUTE,false);gap(feed,16);
            action(feed,Dil.t("Ekip kurallarını kabul et"),()->{prefs().edit().putBoolean("accepted",true).apply();TeamNotifyWorker.markSeen(this,user.getUid());askNotify();open();});return;
        }
        if(team==null){
            String mail=myEmail();
            action(toolbar,Dil.t("Ekip oluştur"),this::createTeam);
            boolean notifyOn=TeamNotifyWorker.enabled(this,user.getUid());
            secondaryAction(toolbar,notifyOn&&canNotify()?Dil.t("Bildirimler açık · kapat"):notifyOn?Dil.t("Bildirim izni ver"):Dil.t("Bildirimler kapalı · aç"),()->{if(notifyOn&&!canNotify())askNotify();else toggleNotify();});
            if(!prefs().getStringSet("blocked",Collections.emptySet()).isEmpty())secondaryAction(toolbar,Dil.t("Engellenen üyeleri yönet"),this::unblock);
            if(mail.isEmpty()){feed.removeAllViews();line(feed,Dil.t("Ekip defterleri için Google hesabınla giriş yapmalısın."),15,MUTE,false);return;}
            line(toolbar,Dil.t("Seni ekibe eklemek isteyen kişi bu adresi yazmalı: {0}",mail),13,MUTE,false);TextView inviteNote=line(toolbar,"",13,0xffffb4a2,false);inviteNote.setVisibility(View.GONE);gap(toolbar,10);
            // Davet edildiğin ekiplere otomatik katıl; katıldıktan sonra aşağıdaki üyelik listesinde görünür.
            // Bu sorgu başarısız olursa yalnızca yeni davet görünmez; ekip listesi çalışmaya devam eder.
            listeners.add(db.collection("teams").whereArrayContains("invited",mail).addSnapshotListener((s,e)->{
                if(g!=generation)return;
                if(e!=null||s==null){inviteNote.setText(Dil.t("Yeni davetler şu an denetlenemiyor.")+" "+reason(e));inviteNote.setVisibility(View.VISIBLE);return;}
                for(DocumentSnapshot r:s.getDocuments())acceptInvite(r,mail);}));
            listen(db.collection("teams").whereArrayContains("members",user.getUid()),rows->{feed.removeAllViews();
                if(rows.isEmpty())line(feed,Dil.t("Henüz bir ekibin yok. Ekip oluştur ya da ekip yöneticisinden seni {0} adresiyle eklemesini iste.",mail),15,MUTE,false);
                for(DocumentSnapshot r:rows){LinearLayout c=card(PAPER);line(c,r.getString("name"),20,INK,true);
                    int waiting=strings(r,"invited").size();
                    line(c,Dil.n(strings(r,"members").size(),"{0} üye")+(waiting>0?" · "+Dil.n(waiting,"{0} davet bekliyor"):"")+(user.getUid().equals(r.getString("owner"))?" · "+Dil.t("Yönetici sensin"):""),14,INK,false);
                    if(user.getUid().equals(r.getString("owner"))){gap(c,10);c.addView(secondary(Dil.t("Ekibi yönet"),()->{team=r.getReference();managing=true;open();}),-1,-2);}
                    c.setOnClickListener(v->{team=r.getReference();open();});}
            });return;
        }
        listeners.add(team.addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{
            if(g!=generation)return;
            if(e!=null||s==null){failed(e);return;}
            if(!confirmedMembership && (s.getMetadata().isFromCache() || s.getMetadata().hasPendingWrites())){
                feed.removeAllViews();line(feed,Dil.t("Üyelik doğrulanıyor. Ekip defterini açmak için internete bağlan."),15,MUTE,false);return;
            }
            if(!s.exists()||!strings(s,"members").contains(user.getUid())){failed(null);return;}
            members=strings(s,"members");invited=strings(s,"invited");joined=emails(s);owner=s.getString("owner");teamName=s.getString("name");title.setText(teamName);toolbar.removeAllViews();
            if(managing){confirmedMembership=true;manage();return;}
            if(post==null){action(toolbar,Dil.t("Ortak not yaz"),()->compose(false,null));
                pair(toolbar,secondary(Dil.t("Anket aç"),()->compose(true,null)),secondary(user.getUid().equals(owner)?Dil.t("Ekibi yönet"):Dil.t("Üyeler ({0})",members.size()),()->{managing=true;open();}));}
            if(!confirmedMembership){confirmedMembership=true;if(post==null)watchFeed();else watchPost();}
        }));
    }
    private interface Rows{void show(List<DocumentSnapshot> rows);}
    private void listen(Query q,Rows draw){
        int g=generation;listeners.add(q.addSnapshotListener((s,e)->{if(g!=generation)return;if(e!=null||s==null){failed(e);return;}draw.show(s.getDocuments());}));
    }
    /** Sunucudan gelen hatayı, ne yapılacağını anlatan bir cümleye çevirir; kod, sorunu bildirirken işe yarar. */
    private String reason(Exception e){
        if(!(e instanceof FirebaseFirestoreException))return Dil.t("Bağlantını kontrol edip tekrar dene.");
        FirebaseFirestoreException.Code code=((FirebaseFirestoreException)e).getCode();
        switch(code){
            case PERMISSION_DENIED: case NOT_FOUND: return Dil.t("Bu işlem için yetkin yok ya da ekip silinmiş. (Hata: {0})",code);
            case UNAVAILABLE: case DEADLINE_EXCEEDED: return Dil.t("Sunucuya ulaşılamadı. İnternetini kontrol et. (Hata: {0})",code);
            default: return Dil.t("Tekrar dene. (Hata: {0})",code);
        }
    }
    private void failed(Exception e){if(editing!=null)editing.dismiss();clearListeners();toolbar.removeAllViews();feed.removeAllViews();line(feed,Dil.t("Bu ekip alanı açılamadı.")+" "+(e==null?Dil.t("Ekip silinmiş ya da ekipten çıkarılmış olabilirsin."):reason(e)),16,FG,false);gap(feed,12);action(feed,Dil.t("Tekrar dene"),this::open);}
    private void watchFeed(){
        listen(team.collection("posts").orderBy("time",Query.Direction.DESCENDING),rows->{feed.removeAllViews();
            if(rows.isEmpty())line(feed,Dil.t("Ekibinin ilk notunu veya anketini ekle."),16,MUTE,false);
            for(DocumentSnapshot r:rows){if(blocked(r))continue;LinearLayout c=card(isPoll(r)?0xffe8dbbd:PAPER);
                line(c,(isPoll(r)?Dil.t("Anket"):Dil.t("Ortak not"))+(Boolean.TRUE.equals(r.getBoolean("marked"))?", "+Dil.t("önemli"):""),12,INK,true);
                gap(c,5);line(c,r.getString("title"),20,INK,true);
                if(!isPoll(r)){TextView body=line(c,r.getString("body"),15,INK,false);body.setMaxLines(3);}
                gap(c,6);line(c,r.getString("by"),13,INK,false);c.setOnClickListener(v->{post=r.getReference();open();});
            }
        });
    }
    private void watchPost(){
        int g=generation;listeners.add(post.addSnapshotListener((s,e)->{if(g!=generation)return;if(e!=null||s==null||!s.exists()){failed(e);return;}boolean first=current==null;current=s;detail();if(first&&isPoll(s))listen(post.collection("votes"),rows->{votes=rows;detail();});}));
        listen(post.collection("comments").orderBy("time"),rows->{comments=rows;detail();});
    }
    private boolean isPoll(DocumentSnapshot r){return "poll".equals(r.getString("type"));}
    private List<String> strings(DocumentSnapshot r,String field){List<String> out=new ArrayList<>();Object a=r.get(field);if(a instanceof List)for(Object s:(List<?>)a)if(s instanceof String)out.add((String)s);return out;}
    private void detail(){
        if(current==null)return;
        feed.removeAllViews();LinearLayout c=card(PAPER);line(c,current.getString("title"),23,INK,true);
        line(c,current.getString("by"),13,INK,false);gap(c,9);
        if(isPoll(current)){
            List<String> options=strings(current,"options");int[] counts=new int[options.size()];int mine=-1;
            for(DocumentSnapshot v:votes){Long idx=v.getLong("choice");if(idx!=null&&idx>=0&&idx<counts.length){counts[idx.intValue()]++;if(v.getId().equals(user.getUid()))mine=idx.intValue();}}
            for(int i=0;i<options.size();i++){final int choice=i;action(c,(i==mine?"✓  ":"")+options.get(i)+"   ·   "+Dil.n(counts[i],"{0} oy"),()->write(()->post.collection("votes").document(user.getUid()).set(Collections.singletonMap("choice",choice))));}
        }else{line(c,current.getString("body"),17,INK,false);
            if(user.getUid().equals(current.getString("author"))){gap(c,10);action(c,Dil.t("Notu düzenle"),()->compose(false,current));}}
        boolean marked=Boolean.TRUE.equals(current.getBoolean("marked"));secondaryAction(feed,marked?Dil.t("Önemli işaretini kaldır"):Dil.t("Önemli olarak işaretle"),()->write(()->post.update("marked",!marked)));
        action(feed,Dil.t("Yorum yaz"),()->input("Yorum yaz",Dil.t("Mesajın"),1200,text->{Map<String,Object> m=author();m.put("text",text);write(()->post.collection("comments").document().set(m));}));
        contentActions(c,current,true);
        for(DocumentSnapshot r:comments){if(blocked(r))continue;LinearLayout comment=card(PANEL);line(comment,r.getString("by"),14,MINT,true);line(comment,r.getString("text"),16,FG,false);
            contentActions(comment,r,false);
            if(owner.equals(user.getUid())||user.getUid().equals(r.getString("author")))line(comment,Dil.t("Yorumu sil"),13,MUTE,false).setOnClickListener(v->confirm(Dil.t("Yorum silinsin mi?"),()->write(()->r.getReference().delete())));}
    }
    private android.content.SharedPreferences prefs(){return getSharedPreferences("team-options-"+user.getUid(),MODE_PRIVATE);}
    private boolean blocked(DocumentSnapshot r){return prefs().getStringSet("blocked",Collections.emptySet()).contains(r.getString("author"));}
    private void unblock(){
        String[] ids=prefs().getStringSet("blocked",Collections.emptySet()).toArray(new String[0]);
        String[] names=new String[ids.length];for(int i=0;i<ids.length;i++)names[i]=prefs().getString("name-"+ids[i],Dil.t("Üye {0}",i+1));
        new AlertDialog.Builder(this).setTitle(Dil.t("Engelini kaldıracağın üye")).setItems(names,(d,i)->setBlock(ids[i],false)).setNegativeButton(Dil.t("Kapat"),null).show();
    }
    private void setBlock(String uid,boolean value){
        Set<String> set=new HashSet<>(prefs().getStringSet("blocked",Collections.emptySet()));if(value)set.add(uid);else set.remove(uid);
        prefs().edit().putStringSet("blocked",set).apply();post=null;open();
    }
    private void contentActions(LinearLayout c,DocumentSnapshot record,boolean isPost){
        boolean self=user.getUid().equals(record.getString("author"));
        List<String> menu=new ArrayList<>();
        String REPORT=Dil.t("İçeriği bildir"),BLOCK=Dil.t("Yazarı engelle");
        if(!self){menu.add(REPORT);menu.add(BLOCK);}
        if(isPost && (self||user.getUid().equals(owner)))menu.add(Dil.t("Paylaşımı kaldır"));
        if(menu.isEmpty())return;
        gap(c,8);Button more=secondary(Dil.t("Seçenekler"),()->new AlertDialog.Builder(this).setItems(menu.toArray(new String[0]),(d,i)->{
            String pick=menu.get(i);
                if(pick.equals(REPORT))input(Dil.t("İçerik bildirimi"),Dil.t("Bildirim nedeni"),500,reason->{
                    Map<String,Object> m=new HashMap<>();m.put("reporter",user.getUid());m.put("reason",reason);m.put("target",record.getReference().getPath());m.put("time",FieldValue.serverTimestamp());
                    write(()->team.collection("reports").document().set(m).addOnSuccessListener(this,unused->toast(Dil.t("Bildirim incelemeye gönderildi."))));});
                else if(pick.equals(BLOCK))confirm(Dil.t("Bu üyenin paylaşımları gizlensin mi?"),()->{prefs().edit().putString("name-"+record.getString("author"),record.getString("by")).apply();setBlock(record.getString("author"),true);});
                else confirm(Dil.t("Paylaşım ve altındaki konuşma ekipten kaldırılsın mı?"),()->{write(()->record.getReference().delete());post=null;open();});
        }).show());c.addView(more,-2,-2);
    }
    private Map<String,Object> author(){Map<String,Object> m=new HashMap<>();m.put("author",user.getUid());String by=user.getDisplayName();m.put("by",by==null||by.isEmpty()?Dil.t("Üye"):by.substring(0,Math.min(100,by.length())));m.put("time",FieldValue.serverTimestamp());return m;}
    private String myEmail(){String e=user.getEmail();return e==null?"":e.trim().toLowerCase(Locale.ROOT);}
    private Map<String,String> emails(DocumentSnapshot r){Map<String,String> out=new HashMap<>();Object m=r.get("joined");
        if(m instanceof Map)for(Map.Entry<?,?> e:((Map<?,?>)m).entrySet())if(e.getKey() instanceof String&&e.getValue() instanceof String)out.put((String)e.getKey(),(String)e.getValue());return out;}
    /** Virgül, boşluk veya satırla ayrılmış adresleri ayıklar; geçersiz olanları hata olarak döndürür. */
    private List<String> parseEmails(String text,List<String> bad){
        LinkedHashSet<String> out=new LinkedHashSet<>();
        // Türkçe klavye baş harfi "İ" yapabilir; e-posta adreslerinde yalnızca "i" vardır.
        for(String part:text.replace('İ','i').replace('I','i').replace('ı','i').toLowerCase(Locale.ROOT).split("[\\s,;]+")){if(part.isEmpty())continue;if(EMAIL.matcher(part).matches())out.add(part);else bad.add(part);}
        return new ArrayList<>(out);
    }
    private void acceptInvite(DocumentSnapshot r,String mail){
        if(!accepting.add(r.getId()))return;
        Map<String,Object> m=new HashMap<>();m.put("members",FieldValue.arrayUnion(user.getUid()));m.put("invited",FieldValue.arrayRemove(mail));m.put("joined."+user.getUid(),mail);
        r.getReference().update(m).addOnCompleteListener(this,t->{if(t.isSuccessful())toast(Dil.t("\"{0}\" ekibine katıldın.",r.getString("name")));else{accepting.remove(r.getId());toast(Dil.t("\"{0}\" davetine katılınamadı.",r.getString("name"))+" "+reason(t.getException()));}});
    }
    private void createTeam(){
        LinearLayout f=column();EditText name=field(f,Dil.t("Ekip adı"),64,false,"");
        line(f,Dil.t("Üyelerin MrNot'a giriş yaptığı Google e-posta adresleri (virgülle veya alt alta). Boş bırakıp sonra da ekleyebilirsin."),13,MUTE,false);
        EditText list=field(f,Dil.t("ornek@gmail.com, arkadas@gmail.com"),4000,true,"");emailInput(list);
        form(Dil.t("Yeni ekip"),f,()->{
            if(value(name).isEmpty()){name.setError(Dil.t("Ekip adı gir"));return false;}
            List<String> bad=new ArrayList<>();List<String> mails=parseEmails(value(list),bad);mails.remove(myEmail());
            if(!bad.isEmpty()){list.setError(Dil.t("Geçersiz adres: {0}",bad.get(0)));return false;}
            if(mails.size()>99){list.setError(Dil.t("En fazla 99 kişi davet edebilirsin."));return false;}
            Map<String,Object> m=new HashMap<>();m.put("name",value(name));m.put("owner",user.getUid());m.put("members",Collections.singletonList(user.getUid()));
            m.put("invited",mails);m.put("joined",Collections.singletonMap(user.getUid(),myEmail()));
            write(()->db.collection("teams").document().set(m).addOnSuccessListener(this,v->toast(mails.isEmpty()?Dil.t("Ekip oluşturuldu."):Dil.t("Ekip oluşturuldu. Davet edilenler giriş yapınca ekibi görecek."))));return false;
        });
    }
    private String label(String uid){String mail=joined.get(uid);String who=mail==null?Dil.t("Üye"):mail;
        if(uid.equals(user.getUid()))who=Dil.t("Sen ({0})",mail==null?myEmail():mail);return uid.equals(owner)?who+" · "+Dil.t("Yönetici"):who;}
    private void inviteMembers(){
        LinearLayout f=column();line(f,Dil.t("Eklemek istediğin kişilerin MrNot'a giriş yaptığı Google e-posta adreslerini yaz. Uygulamayı açtıklarında ekip kendiliğinden görünür."),14,MUTE,false);
        EditText list=field(f,Dil.t("ornek@gmail.com, arkadas@gmail.com"),4000,true,"");emailInput(list);
        form(Dil.t("Kişi ekle"),f,()->{
            List<String> bad=new ArrayList<>();List<String> mails=parseEmails(value(list),bad);
            if(!bad.isEmpty()){list.setError(Dil.t("Geçersiz adres: {0}",bad.get(0)));return false;}
            boolean typed=!mails.isEmpty();mails.removeAll(invited);mails.removeAll(joined.values());mails.remove(myEmail());
            if(mails.isEmpty()){list.setError(typed?Dil.t("Bu kişi zaten ekipte ya da davet edilmiş."):Dil.t("Bir e-posta adresi gir."));return false;}
            if(members.size()+invited.size()+mails.size()>100){list.setError(Dil.t("Bir ekipte en fazla 100 kişi olabilir."));return false;}
            write(()->team.update("invited",FieldValue.arrayUnion(mails.toArray())).addOnSuccessListener(this,v->toast(Dil.n(mails.size(),"{0} kişi davet edildi."))));return false;
        });
    }
    private void renameTeam(){
        LinearLayout f=column();EditText name=field(f,Dil.t("Ekip adı"),64,false,teamName);
        form(Dil.t("Ekip adını değiştir"),f,()->{if(value(name).isEmpty()){name.setError(Dil.t("Ekip adı gir"));return false;}
            write(()->team.update("name",value(name)).addOnSuccessListener(this,v->toast(Dil.t("Ekip adı güncellendi."))));return false;});
    }
    /** Önce paylaşımları alt koleksiyonlarıyla siler, en son ekip belgesini siler. */
    private void deleteTeam(){
        DocumentReference ref=team;clearListeners();toolbar.removeAllViews();feed.removeAllViews();line(feed,Dil.t("Ekip siliniyor…"),16,FG,false);
        ref.collection("posts").get(Source.SERVER).continueWithTask(posts->{
            List<com.google.android.gms.tasks.Task<?>> parts=new ArrayList<>();
            for(DocumentSnapshot p:posts.getResult().getDocuments()){
                parts.add(com.google.android.gms.tasks.Tasks.whenAllSuccess(p.getReference().collection("comments").get(Source.SERVER),
                    isPoll(p)?p.getReference().collection("votes").get(Source.SERVER):com.google.android.gms.tasks.Tasks.forResult(null)).continueWithTask(sub->{
                    WriteBatch b=db.batch();int n=0;
                    for(Object r:sub.getResult())if(r instanceof QuerySnapshot)for(DocumentSnapshot d:((QuerySnapshot)r).getDocuments()){b.delete(d.getReference());if(++n>=400){break;}}
                    b.delete(p.getReference());return b.commit();}));
            }
            return com.google.android.gms.tasks.Tasks.whenAll(parts);
        }).continueWithTask(done->{if(!done.isSuccessful())throw done.getException();return ref.delete();})
        .addOnCompleteListener(this,t->{if(isDestroyed())return;
            if(t.isSuccessful()){toast(Dil.t("Ekip silindi."));team=null;post=null;managing=false;open();}
            else{toast(Dil.t("Ekip silinemedi.")+" "+reason(t.getException()));open();}});
    }
    /** Üyeler ve ekip ayarları tek ekranda; her işlemin kendi düğmesi vardır. */
    private void manage(){
        boolean admin=user.getUid().equals(owner);DocumentReference ref=team;feed.removeAllViews();
        if(admin){action(toolbar,Dil.t("Kişi ekle"),this::inviteMembers);secondaryAction(toolbar,Dil.t("Ekip adını değiştir"),this::renameTeam);}
        line(feed,Dil.t("Üyeler ({0})",members.size()),16,FG,true);gap(feed,8);
        for(String uid:members){LinearLayout c=card(PANEL);line(c,label(uid),15,FG,false);
            if(admin&&!uid.equals(owner)){gap(c,8);c.addView(secondary(Dil.t("Ekipten çıkar"),()->confirm(Dil.t("{0} ekipten çıkarılsın mı?",label(uid)),()->{
                Map<String,Object> m=new HashMap<>();m.put("members",FieldValue.arrayRemove(uid));m.put("joined."+uid,FieldValue.delete());
                write(()->ref.update(m).addOnSuccessListener(this,v->toast(Dil.t("Kişi ekipten çıkarıldı."))));})),-1,-2);}}
        if(!invited.isEmpty()){
            gap(feed,8);line(feed,Dil.t("Davet bekleyenler ({0})",invited.size()),16,FG,true);
            line(feed,Dil.t("Bu kişiler MrNot'ta aynı adresle Google girişi yapıp Ekip defterleri'ni açınca ekibe katılır."),13,MUTE,false);gap(feed,8);
            for(String mail:invited){LinearLayout c=card(PANEL);line(c,mail,15,FG,false);
                if(admin){gap(c,8);c.addView(secondary(Dil.t("Daveti iptal et"),()->confirm(Dil.t("{0} daveti iptal edilsin mi?",mail),()->
                    write(()->ref.update("invited",FieldValue.arrayRemove(mail)).addOnSuccessListener(this,v->toast(Dil.t("Davet iptal edildi.")))))),-1,-2);}}
        }
        gap(feed,14);
        Button leave=secondary(admin?Dil.t("Ekibi sil"):Dil.t("Ekipten ayrıl"),()->{
            if(admin)confirm(Dil.t("\"{0}\" ekibi ve içindeki tüm notlar, anketler, yorumlar ve oylar herkes için kalıcı olarak silinsin mi? Bu işlem geri alınamaz.",teamName),this::deleteTeam);
            else confirm(Dil.t("Ekipten ayrılmak istiyor musun?"),()->{
                Map<String,Object> m=new HashMap<>();m.put("members",FieldValue.arrayRemove(user.getUid()));m.put("joined."+user.getUid(),FieldValue.delete());
                write(()->ref.update(m).addOnSuccessListener(this,v->{toast(Dil.t("Ekipten ayrıldın."));team=null;post=null;managing=false;open();}));});});
        leave.setTextColor(0xffffb4a2);feed.addView(leave,-1,-2);gap(feed,20);
    }
    private interface Value{void accept(String s);}
    private EditText field(LinearLayout f,String label,int max,boolean multiline,String value){EditText e=new EditText(this);e.setTextSize(18);e.setHint(label);e.setSingleLine(!multiline);e.setMaxLines(multiline?8:1);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setText(value);f.addView(e,-1,-2);return e;}
    private void emailInput(EditText e){e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);}
    private String value(EditText e){return e.getText().toString().trim();}
    private interface Submit{boolean send();}
    private void form(String heading,LinearLayout f,Submit submit){
        pad(f,16);ScrollView scroll=new ScrollView(this);scroll.addView(f);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(heading).setView(scroll).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Kaydet"),null).create();editing=d;d.setCanceledOnTouchOutside(false);d.setOnDismissListener(dialog->{if(editing!=d)return;editing=null;if(reopen&&!isFinishing()&&!isDestroyed())open();});d.show();
        d.getButton(-1).setOnClickListener(v->{if(submit.send())d.dismiss();});
    }
    private void input(String heading,String hint,int max,Value callback){LinearLayout f=column();EditText e=field(f,hint,max,max>128,"");form(heading,f,()->{if(value(e).isEmpty()){e.setError(hint);return false;}callback.accept(value(e));return false;});}
    private void compose(boolean poll,DocumentSnapshot existing){
        LinearLayout f=column();EditText name=field(f,poll?Dil.t("Anket sorusu"):Dil.t("Başlık"),140,false,existing==null?"":existing.getString("title"));
        EditText body=poll?null:field(f,Dil.t("Not metni"),16000,true,existing==null?"":existing.getString("body"));
        List<EditText> fields=new ArrayList<>();if(poll)for(int i=1;i<=4;i++)fields.add(field(f,i>2?Dil.t("Seçenek {0} (isteğe bağlı)",i):Dil.t("Seçenek {0}",i),100,false,""));
        form(poll?Dil.t("Yeni anket"):Dil.t("Ortak not"),f,()->{
            if(value(name).isEmpty()){name.setError(Dil.t("Başlık gir"));return false;}
            List<String> choices=new ArrayList<>();for(EditText e:fields)if(!value(e).isEmpty()){if(choices.contains(value(e))){e.setError(Dil.t("Farklı seçenekler gir"));return false;}choices.add(value(e));}
            if(poll&&choices.size()<2){fields.get(1).setError(Dil.t("En az iki seçenek gir"));return false;}
            String text=body==null?"":value(body),subject=value(name);
            if(existing!=null){DocumentReference ref=existing.getReference();write(()->db.runTransaction(tx->{DocumentSnapshot latest=tx.get(ref);
                if(!Objects.equals(latest.get("title"),existing.get("title"))||!Objects.equals(latest.get("body"),existing.get("body")))throw new FirebaseFirestoreException(Dil.t("Not değişti. Yeniden aç."),FirebaseFirestoreException.Code.ABORTED);
                tx.update(ref,"title",subject,"body",text);return null;}));}
            else {Map<String,Object> m=author();m.put("title",subject);m.put("body",text);m.put("type",poll?"poll":"note");m.put("options",choices);m.put("marked",false);write(()->team.collection("posts").document().set(m));}return false;
        });
    }
    private void confirm(String title,Runnable yes){new AlertDialog.Builder(this).setMessage(title).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Onayla"),(d,w)->yes.run()).show();}
    private boolean online(){
        android.net.ConnectivityManager m=getSystemService(android.net.ConnectivityManager.class);android.net.NetworkCapabilities n=m==null?null:m.getNetworkCapabilities(m.getActiveNetwork());
        return n!=null&&n.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    /** İnternet yokken gönderim başlatılmaz; yoksa Firestore sonsuza kadar bekler ve form kilitli kalır. */
    private void write(java.util.function.Supplier<com.google.android.gms.tasks.Task<?>> start){
        if(!online()){toast(Dil.t("İnternet yok. Bağlanıp yeniden dene, yazdıkların duruyor."));return;}
        com.google.android.gms.tasks.Task<?> task=start.get();AlertDialog form=editing;
        page.postDelayed(()->{if(task.isComplete()||isDestroyed()||isFinishing())return;toast(Dil.t("Bağlantı yavaş. İşlem, sunucuya ulaşınca tamamlanacak."));if(form!=null&&form.isShowing())form.dismiss();},15000);
        if(form!=null){form.getButton(-1).setEnabled(false);form.getButton(-1).setText(Dil.t("Gönderiliyor…"));}
        task.addOnCompleteListener(result->{
            if(isDestroyed()||isFinishing())return;
            if(result.isSuccessful()){if(form!=null&&form.isShowing())form.dismiss();return;}
            if(form!=null&&form.isShowing()){form.getButton(-1).setEnabled(true);form.getButton(-1).setText(Dil.t("Kaydet"));}
            Exception e=result.getException();
            toast(e instanceof FirebaseFirestoreException&&((FirebaseFirestoreException)e).getCode()==FirebaseFirestoreException.Code.ABORTED
                ?Dil.t("Not değişti. Yazdığın metni kopyalayıp güncel notu aç."):Dil.t("Kaydedilemedi.")+" "+reason(e));
        });
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
}
