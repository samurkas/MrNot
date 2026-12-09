package app.katman.notes;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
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

/** Private, invitation-only notebooks. Personal and vault records never enter these queries. */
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
    private List<String> members=Collections.emptyList();
    private int generation;
    private FirebaseAuth.AuthStateListener authListener;
    private DocumentSnapshot current;
    private List<DocumentSnapshot> comments=Collections.emptyList(), votes=Collections.emptyList();
    private boolean confirmedMembership;
    private AlertDialog editing;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){back();}
        });
        user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null){finish();return;}
        if(saved!=null && user.getUid().equals(saved.getString("user")) && saved.getString("team")!=null) {
            team=db.collection("teams").document(saved.getString("team"));
            if(saved.getString("post")!=null)post=team.collection("posts").document(saved.getString("post"));
        }
        authListener=a->{if(a.getCurrentUser()==null||!user.getUid().equals(a.getCurrentUser().getUid()))finish();};
        FirebaseAuth.getInstance().addAuthStateListener(authListener);
    }
    @Override protected void onStart(){super.onStart();if(user!=null)open();}
    @Override protected void onStop(){clearListeners();super.onStop();}
    @Override protected void onDestroy(){if(authListener!=null)FirebaseAuth.getInstance().removeAuthStateListener(authListener);super.onDestroy();}
    @Override public void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(user!=null)b.putString("user",user.getUid());if(team!=null)b.putString("team",team.getId());if(post!=null)b.putString("post",post.getId());}
    private void back(){if(post!=null)post=null;else if(team!=null)team=null;else{finish();return;}open();}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void pad(View v,int n){int p=dp(n);v.setPadding(p,p,p,p);}
    private GradientDrawable bg(int color,int radius){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;}
    private TextView line(LinearLayout into,String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));into.addView(t);return t;
    }
    private void gap(LinearLayout into,int n){into.addView(new View(this),1,dp(n));}
    private void action(LinearLayout into,String text,Runnable fn){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextColor(INK);b.setBackground(bg(MINT,12));b.setMinHeight(dp(46));into.addView(b,-1,-2);b.setOnClickListener(v->fn.run());gap(into,7);
    }
    private LinearLayout card(int color){
        LinearLayout c=column();pad(c,16);c.setBackground(bg(color,16));feed.addView(c,-1,-2);gap(feed,10);return c;
    }
    private void frame(){
        LinearLayout root=column();root.setBackgroundColor(BG);setContentView(root);
        if(android.os.Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);return in;});
        ScrollView scroll=new ScrollView(this);root.addView(scroll,-1,-1);page=column();pad(page,20);scroll.addView(page);
        TextView back=line(page,"‹   "+(post!=null?"Ekip defteri":team!=null?"Ekiplerim":"Çalışma masam"),16,MINT,true);
        back.setMinHeight(dp(48));back.setGravity(Gravity.CENTER_VERTICAL);back.setOnClickListener(v->back());
        title=line(page,team==null?"Ekip defterleri":"Ekip defteri",30,FG,true);gap(page,16);
        toolbar=column();page.addView(toolbar);feed=column();page.addView(feed);line(feed,"Yükleniyor…",14,MUTE,false);
    }
    private void clearListeners(){generation++;for(ListenerRegistration l:listeners)l.remove();listeners.clear();}
    private void open(){
        clearListeners();if(editing!=null)editing.dismiss();confirmedMembership=false;current=null;members=Collections.emptyList();comments=Collections.emptyList();votes=Collections.emptyList();
        int g=generation;frame();
        if(!prefs().getBoolean("accepted",false)) {
            title.setText("Ekip defterleri");feed.removeAllViews();
            line(feed,"Ekip üyeleri burada yazdığın notları, yorumları ve kullandığın profil adını görebilir. Oylar üye hesabına bağlıdır.",16,FG,false);gap(feed,12);
            line(feed,"Taciz, tehdit, nefret söylemi, yasa dışı içerik ve izinsiz kişisel bilgi paylaşımı yasaktır. Paylaşım menüsünden içeriği bildirebilir veya yazarını engelleyebilirsin.",15,MUTE,false);gap(feed,16);
            action(feed,"Ekip kurallarını kabul et",()->{prefs().edit().putBoolean("accepted",true).apply();open();});return;
        }
        if(team==null){
            if(!prefs().getStringSet("blocked",Collections.emptySet()).isEmpty())action(toolbar,"Engellenen üyeleri yönet",this::unblock);
            action(toolbar,"Ekip oluştur",this::createTeam);action(toolbar,"Üyelik kimliğimi kopyala",()->copy(user.getUid()));
            listen(db.collection("teams").whereArrayContains("members",user.getUid()),rows->{feed.removeAllViews();
                if(rows.isEmpty())line(feed,"İlk ekibini oluştur veya üyelik kimliğini ekip yöneticisine gönder.",15,MUTE,false);
                for(DocumentSnapshot r:rows){LinearLayout c=card(PAPER);line(c,r.getString("name"),20,INK,true);line(c,strings(r,"members").size()+" üye",14,INK,false);c.setOnClickListener(v->{team=r.getReference();open();});}
            });return;
        }
        listeners.add(team.addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{
            if(g!=generation)return;
            if(e!=null||s==null){failed();return;}
            if(!confirmedMembership && (s.getMetadata().isFromCache() || s.getMetadata().hasPendingWrites())){
                feed.removeAllViews();line(feed,"Üyelik doğrulanıyor. Ekip defterini açmak için internete bağlan.",15,MUTE,false);return;
            }
            if(!s.exists()||!strings(s,"members").contains(user.getUid())){failed();return;}
            members=strings(s,"members");owner=s.getString("owner");teamName=s.getString("name");title.setText(teamName);toolbar.removeAllViews();
            if(post==null){action(toolbar,"Ortak not yaz",()->compose(false,null));action(toolbar,"Anket aç",()->compose(true,null));action(toolbar,"Üyeler · "+members.size(),this::manageMembers);}
            if(!confirmedMembership){confirmedMembership=true;if(post==null)watchFeed();else watchPost();}
        }));
    }
    private interface Rows{void show(List<DocumentSnapshot> rows);}
    private void listen(Query q,Rows draw){
        int g=generation;listeners.add(q.addSnapshotListener((s,e)->{if(g!=generation)return;if(e!=null||s==null){failed();return;}draw.show(s.getDocuments());}));
    }
    private void failed(){if(editing!=null)editing.dismiss();clearListeners();toolbar.removeAllViews();feed.removeAllViews();line(feed,"Bu ekip alanı açılamadı. Üyeliğini ve bağlantını kontrol et.",16,FG,false);gap(feed,12);action(feed,"Tekrar dene",this::open);}
    private void watchFeed(){
        listen(team.collection("posts").orderBy("time",Query.Direction.DESCENDING),rows->{feed.removeAllViews();
            if(rows.isEmpty())line(feed,"Ekibinin ilk notunu veya anketini ekle.",16,MUTE,false);
            for(DocumentSnapshot r:rows){if(blocked(r))continue;LinearLayout c=card(isPoll(r)?0xffe8dbbd:PAPER);
                line(c,(isPoll(r)?"ANKET":"ORTAK NOT")+(Boolean.TRUE.equals(r.getBoolean("marked"))?"  ·  ÖNEMLİ":""),12,INK,true);
                gap(c,5);line(c,r.getString("title"),20,INK,true);
                if(!isPoll(r)){TextView body=line(c,r.getString("body"),15,INK,false);body.setMaxLines(3);}
                gap(c,6);line(c,r.getString("by"),13,INK,false);c.setOnClickListener(v->{post=r.getReference();open();});
            }
        });
    }
    private void watchPost(){
        int g=generation;listeners.add(post.addSnapshotListener((s,e)->{if(g!=generation)return;if(e!=null||s==null||!s.exists()){failed();return;}boolean first=current==null;current=s;detail();if(first&&isPoll(s))listen(post.collection("votes"),rows->{votes=rows;detail();});}));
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
            for(int i=0;i<options.size();i++){final int choice=i;action(c,(i==mine?"✓  ":"")+options.get(i)+"   ·   "+counts[i]+" oy",()->write(post.collection("votes").document(user.getUid()).set(Collections.singletonMap("choice",choice))));}
        }else{line(c,current.getString("body"),17,INK,false);
            if(user.getUid().equals(current.getString("author"))){gap(c,10);action(c,"Notu düzenle",()->compose(false,current));}}
        boolean marked=Boolean.TRUE.equals(current.getBoolean("marked"));action(feed,marked?"Önemli işaretini kaldır":"Önemli olarak işaretle",()->write(post.update("marked",!marked)));
        action(feed,"Yorum yaz",()->input("Yorum yaz","Mesajın",1200,text->{Map<String,Object> m=author();m.put("text",text);write(post.collection("comments").document().set(m));}));
        contentActions(c,current,true);
        for(DocumentSnapshot r:comments){if(blocked(r))continue;LinearLayout comment=card(PANEL);line(comment,r.getString("by"),14,MINT,true);line(comment,r.getString("text"),16,FG,false);
            contentActions(comment,r,false);
            if(owner.equals(user.getUid())||user.getUid().equals(r.getString("author")))line(comment,"Yorumu sil",13,MUTE,false).setOnClickListener(v->confirm("Yorum silinsin mi?",()->write(r.getReference().delete())));}
    }
    private android.content.SharedPreferences prefs(){return getSharedPreferences("team-options-"+user.getUid(),MODE_PRIVATE);}
    private boolean blocked(DocumentSnapshot r){return prefs().getStringSet("blocked",Collections.emptySet()).contains(r.getString("author"));}
    private void unblock(){
        String[] ids=prefs().getStringSet("blocked",Collections.emptySet()).toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Engelini kaldıracağın üye").setItems(ids,(d,i)->setBlock(ids[i],false)).setNegativeButton("Kapat",null).show();
    }
    private void setBlock(String uid,boolean value){
        Set<String> set=new HashSet<>(prefs().getStringSet("blocked",Collections.emptySet()));if(value)set.add(uid);else set.remove(uid);
        prefs().edit().putStringSet("blocked",set).apply();post=null;open();
    }
    private void contentActions(LinearLayout c,DocumentSnapshot record,boolean isPost){
        boolean self=user.getUid().equals(record.getString("author"));
        List<String> menu=new ArrayList<>();
        if(!self){menu.add("İçeriği bildir");menu.add("Yazarı engelle");}
        if(isPost && (self||user.getUid().equals(owner)))menu.add("Paylaşımı kaldır");
        if(menu.isEmpty())return;
        Button more=new Button(this);more.setText("Seçenekler");more.setAllCaps(false);c.addView(more);
        more.setOnClickListener(v->new AlertDialog.Builder(this).setItems(menu.toArray(new String[0]),(d,i)->{
            switch(menu.get(i)){
                case "İçeriği bildir": input("İçerik bildirimi","Bildirim nedeni",500,reason->{
                    Map<String,Object> m=new HashMap<>();m.put("reporter",user.getUid());m.put("reason",reason);m.put("target",record.getReference().getPath());m.put("time",FieldValue.serverTimestamp());
                    write(team.collection("reports").document().set(m).addOnSuccessListener(this,unused->toast("Bildirim incelemeye gönderildi.")));});break;
                case "Yazarı engelle": confirm("Bu üyenin paylaşımları gizlensin mi?",()->setBlock(record.getString("author"),true));break;
                default: confirm("Paylaşım ve altındaki konuşma ekipten kaldırılsın mı?",()->{write(record.getReference().delete());post=null;open();});break;
            }
        }).show());
    }
    private Map<String,Object> author(){Map<String,Object> m=new HashMap<>();m.put("author",user.getUid());String by=user.getDisplayName();m.put("by",by==null||by.isEmpty()?"Üye":by.substring(0,Math.min(100,by.length())));m.put("time",FieldValue.serverTimestamp());return m;}
    private void copy(String s){((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("MrNot üyelik kimliği",s));toast("Üyelik kimliğin kopyalandı.");}
    private void createTeam(){input("Yeni ekip","Ekip adı",64,name->{Map<String,Object> m=new HashMap<>();m.put("name",name);m.put("owner",user.getUid());m.put("members",Collections.singletonList(user.getUid()));write(db.collection("teams").document().set(m));});}
    private void manageMembers(){
        List<String> shownMembers=new ArrayList<>(members);List<String> options=new ArrayList<>();boolean admin=user.getUid().equals(owner);if(admin)options.add("Üye ekle");
        for(String uid:shownMembers)options.add(uid.equals(user.getUid())?"Sen":uid.equals(owner)?"Yönetici":uid);
        if(!admin)options.add("Ekipten ayrıl");
        new AlertDialog.Builder(this).setTitle("Ekip üyeleri").setItems(options.toArray(new String[0]),(d,i)->{
            if(admin&&i==0){input("Üye ekle","Üyenin kopyaladığı kimlik",128,id->{if(!id.matches("[A-Za-z0-9_-]{10,128}")){toast("Geçerli bir üyelik kimliği gir.");return;}write(team.update("members",FieldValue.arrayUnion(id)));});return;}
            if(!admin&&i==options.size()-1){DocumentReference ref=team;confirm("Ekipten ayrılmak istiyor musun?",()->write(ref.update("members",FieldValue.arrayRemove(user.getUid())).addOnSuccessListener(v->{team=null;post=null;open();})));return;}
            String target=shownMembers.get(i-(admin?1:0));if(admin&&!target.equals(owner))confirm("Bu üyenin erişimi kaldırılsın mı?",()->write(team.update("members",FieldValue.arrayRemove(target))));
        }).setNegativeButton("Kapat",null).show();
    }
    private interface Value{void accept(String s);}
    private EditText field(LinearLayout f,String label,int max,boolean multiline,String value){EditText e=new EditText(this);e.setHint(label);e.setSingleLine(!multiline);e.setMaxLines(multiline?8:1);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setText(value);f.addView(e,-1,-2);return e;}
    private String value(EditText e){return e.getText().toString().trim();}
    private interface Submit{boolean send();}
    private void form(String heading,LinearLayout f,Submit submit){
        pad(f,16);ScrollView scroll=new ScrollView(this);scroll.addView(f);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(heading).setView(scroll).setNegativeButton("Vazgeç",null).setPositiveButton("Kaydet",null).create();editing=d;d.setOnDismissListener(dialog->{if(editing==d)editing=null;});d.show();
        d.getButton(-1).setOnClickListener(v->{if(submit.send())d.dismiss();});
    }
    private void input(String heading,String hint,int max,Value callback){LinearLayout f=column();EditText e=field(f,hint,max,max>128,"");form(heading,f,()->{if(value(e).isEmpty()){e.setError(hint);return false;}callback.accept(value(e));return false;});}
    private void compose(boolean poll,DocumentSnapshot existing){
        LinearLayout f=column();EditText name=field(f,poll?"Anket sorusu":"Başlık",140,false,existing==null?"":existing.getString("title"));
        EditText body=poll?null:field(f,"Not metni",16000,true,existing==null?"":existing.getString("body"));
        List<EditText> fields=new ArrayList<>();if(poll)for(int i=1;i<=4;i++)fields.add(field(f,"Seçenek "+i+(i>2?" (isteğe bağlı)":""),100,false,""));
        form(poll?"Yeni anket":"Ortak not",f,()->{
            if(value(name).isEmpty()){name.setError("Başlık gir");return false;}
            List<String> choices=new ArrayList<>();for(EditText e:fields)if(!value(e).isEmpty()){if(choices.contains(value(e))){e.setError("Farklı seçenekler gir");return false;}choices.add(value(e));}
            if(poll&&choices.size()<2){fields.get(1).setError("En az iki seçenek gir");return false;}
            String text=body==null?"":value(body),subject=value(name);
            if(existing!=null){DocumentReference ref=existing.getReference();write(db.runTransaction(tx->{DocumentSnapshot latest=tx.get(ref);
                if(!Objects.equals(latest.get("title"),existing.get("title"))||!Objects.equals(latest.get("body"),existing.get("body")))throw new FirebaseFirestoreException("Not değişti. Yeniden aç.",FirebaseFirestoreException.Code.ABORTED);
                tx.update(ref,"title",subject,"body",text);return null;}));}
            else {Map<String,Object> m=author();m.put("title",subject);m.put("body",text);m.put("type",poll?"poll":"note");m.put("options",choices);m.put("marked",false);write(team.collection("posts").document().set(m));}return false;
        });
    }
    private void confirm(String title,Runnable yes){new AlertDialog.Builder(this).setMessage(title).setNegativeButton("Vazgeç",null).setPositiveButton("Onayla",(d,w)->yes.run()).show();}
    private void write(com.google.android.gms.tasks.Task<?> task){
        AlertDialog form=editing;
        if(form!=null){form.getButton(-1).setEnabled(false);form.getButton(-1).setText("Gönderiliyor…");}
        task.addOnCompleteListener(result->{
            if(isDestroyed()||isFinishing())return;
            if(result.isSuccessful()){if(form!=null&&form.isShowing())form.dismiss();return;}
            if(form!=null&&form.isShowing()){form.getButton(-1).setEnabled(true);form.getButton(-1).setText("Kaydet");}
            Exception e=result.getException();
            toast(e instanceof FirebaseFirestoreException&&((FirebaseFirestoreException)e).getCode()==FirebaseFirestoreException.Code.ABORTED
                ?"Not değişti. Yazdığın metni kopyalayıp güncel notu aç.":"Kaydedilemedi. Bağlantını ve ekip yetkini kontrol et.");
        });
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
}
