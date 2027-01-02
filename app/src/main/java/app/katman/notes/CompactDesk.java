package app.katman.notes;


import android.app.*;
import android.content.DialogInterface;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

final class CompactDesk {
    private static final String NOTES="Notlar",TASKS="Görevler"; /*kimlik*/
    private static final int INK=0xff131819,PANEL=0xff223029,FG=0xfff2f3e9,MUTE=0xffb7c6ba,MINT=0xffb9f5ce,DARK=0xff183528;
    private final DeskActivity a;
    private final DeskStore db;
    private final FrameLayout frame;
    private final Locale tr=Dil.TR;   // arama ve küçük harf: iki dilde de aynı sonuç
    private final int[] paper={0xffbddbc4,0xffe6c9a5,0xffcecae5,0xffb8d4e2,0xffe9bfb5};
    private final String[] colors=all("Adaçayı","Kum","Leylak","Buz","Mercan"),tags={"Genel","Kişisel","Okul","İş","Fikir"},priorities=all("Düşük","Normal","Yüksek"); /*kimlik*/
    private static String[] all(String... s){String[] o=new String[s.length];for(int i=0;i<o.length;i++)o[i]=Dil.t(s[i]);return o;}
    private String tab="Masa",query=""; /*kimlik*/
    private JSONObject state;
    private LinearLayout content;
    private AlertDialog editor;
    private Runnable afterUnlock;
    private boolean sensitive;
    CompactDesk(DeskActivity a,FrameLayout frame) {this.a=a;this.frame=frame;db=DeskStore.get(a);render();}
    int dp(float f){return (int)(a.getResources().getDisplayMetrics().density*f+.5f);}
    void alert(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    GradientDrawable bg(int c,int radius){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(radius));return g;}
    LinearLayout col(){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(a);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
    TextView text(String s,int size,int c,boolean bold){TextView t=new TextView(a);t.setText(s);t.setTextSize(size<20?Math.max(15,size+3):size);t.setTextColor(c);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    void flex(LinearLayout row,View child){row.addView(child,new LinearLayout.LayoutParams(0,-2,1));}
    TextView button(String s,int color,int fg,Runnable fn){TextView b=text(s,14,fg,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(10),dp(9),dp(10),dp(9));b.setMinHeight(dp(52));b.setBackground(bg(color,12));b.setOnClickListener(v->fn.run());b.setFocusable(true);return b;}
    void gap(LinearLayout l,int n){l.addView(new View(a),l.getOrientation()==LinearLayout.HORIZONTAL?dp(n):1,l.getOrientation()==LinearLayout.HORIZONTAL?1:dp(n));}
    void go(String dest){tab=dest;query="";if(!dest.equals("Kasa")&&db.opened())a.command("lock");render();}
    boolean back(){if(!tab.equals("Masa")){go("Masa");return true;}return false;}
    private java.util.function.Consumer<String> onVoice;
    private Runnable onSuggest;private String suggested="{}";private int suggestId;private final android.os.Handler wait=new android.os.Handler(android.os.Looper.getMainLooper());
    /** Yazma durunca öneri ister; sonuç yalnızca dokununca uygulanır. */
    void watch(EditText title,String[] day,Runnable show){
        Smart.prepare(a);onSuggest=show;
        title.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int x,int y,int z){}
            @Override public void onTextChanged(CharSequence s,int x,int y,int z){}
            @Override public void afterTextChanged(android.text.Editable s){wait.removeCallbacksAndMessages(null);int id=++suggestId;suggested="{}";show.run();String text=s.toString().trim();
                if(text.length()>=4)wait.postDelayed(()->Smart.suggest(a,text,day[0],id,json->a.runOnUiThread(()->{if(id==suggestId&&onSuggest!=null){suggested=json;onSuggest.run();}})),450);}
        });
    }
    void event(String e,String m){
        if(e.equals("error")||e.equals("message")){afterUnlock=null;alert(m);return;}
        if(e.equals("audio")||e.equals("record")||e.equals("media")||e.equals("noteTasks"))return;
        if(e.equals("voice")){try{if(onVoice!=null)onVoice.accept(new JSONObject(m).optString("text"));}catch(Exception ignored){}return;}
        if(e.equals("backedUp")||e.equals("restored")){try{alert(new JSONObject(m).optString("message"));}catch(Exception ignored){}render();return;}
        if(e.equals("unlocked")){Runnable next=afterUnlock;afterUnlock=null;if(next!=null)next.run();else{tab="Kasa";query="";}render();return;}
        if(e.equals("locked")){if(sensitive&&editor!=null)editor.dismiss();sensitive=false;afterUnlock=null;if(tab.equals("Kasa"))query="";render();a.command("publicScreen");return;}
        if(e.equals("session")){if(editor!=null)editor.dismiss();tab="Masa";query="";alert(m);a.command("publicScreen");}
        if(e.equals("route")){try{JSONObject r=new JSONObject(m);String act=r.getString("action");if(act.equals("plan")){if(editor==null){go("Masa");plan("",true);}return;}go(act.toLowerCase(Locale.ROOT).contains("task")?TASKS:NOTES);if(act.equals("newTask"))task(null);if(act.equals("newNote"))note(null,false);if(act.equals("note")){JSONArray ns=db.publicView().getJSONArray("notes");int i=DeskStore.find(ns,r.getString("id"));if(i>=0)note(ns.getJSONObject(i),false);}}catch(Exception ex){alert(Dil.t("Kayıt açılamadı."));}return;}
        render();
    }
    void render(){
        try{state=db.view();}catch(Exception ex){alert(Dil.t("Defter okunamadı."));return;}
        frame.removeAllViews();LinearLayout root=col();root.setBackgroundColor(INK);frame.addView(root,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=row();bar.setPadding(dp(18),dp(5),dp(12),dp(5));root.addView(bar,-1,-2);TextView brand=text("◈  MrNot",17,MINT,true);flex(bar,brand);bar.addView(button(Dil.t("Ara"),INK,FG,this::search));gap(bar,4);bar.addView(button(Dil.t("Profil"),PANEL,MINT,this::profile));
        ScrollView scroll=new ScrollView(a);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=col();pad(content,18);scroll.addView(content);
        content.addView(text(Dil.dayName(LocalDate.now()),13,MUTE,false));gap(content,5);
        content.addView(text(tab.equals("Masa")?Dil.t("Çalışma masam"):tab.equals("Kasa")?Dil.t("Gizli kasa"):tab.equals("Görevler")?Dil.t("Görevlerim"):Dil.t("Notlarım"),32,FG,true));gap(content,13);
        if(!query.isEmpty())content.addView(button(Dil.t("Arama: {0}",query)+"  ×",PANEL,MINT,()->{query="";render();}));
        if(tab.equals("Masa")){LinearLayout quick=row();content.addView(quick);flex(quick,button("＋  "+Dil.t("Not yaz"),MINT,DARK,()->note(null,false)));gap(quick,8);flex(quick,button("＋  "+Dil.t("Görev ekle"),PANEL,FG,()->task(null)));gap(content,8);content.addView(button(Dil.t("Sesle planla"),PANEL,MINT,()->plan("",true)));section(Dil.t("Görevlerim"));showTasks(true);section(Dil.t("Notlarım"));showNotes(false,true);gap(content,12);content.addView(button(Dil.t("Ekip defterleri"),PANEL,MINT,()->a.command("teams")));}
        else if(tab.equals("Görevler")){content.addView(button("＋  "+Dil.t("Görev ekle"),MINT,DARK,()->task(null)));gap(content,10);showTasks(false);}
        else if(tab.equals("Notlar")){content.addView(button("＋  "+Dil.t("Not yaz"),MINT,DARK,()->note(null,false)));gap(content,10);showNotes(false,false);}
        else if(!db.opened()){section(Dil.t("Sana özel notlar"));content.addView(text(Dil.t("Kasayı parmak izinle veya telefonunun ekran kilidiyle aç. Gizli notlar bu alanda saklanır."),14,MUTE,false));gap(content,16);content.addView(button(Dil.t("Kasayı aç"),MINT,DARK,()->a.command("vault")));}
        else{LinearLayout buttons=row();content.addView(buttons);flex(buttons,button(Dil.t("Gizli not yaz"),MINT,DARK,()->note(null,true)));gap(buttons,7);flex(buttons,button(Dil.t("Kilitle"),PANEL,FG,()->a.command("lock")));gap(content,10);showNotes(true,false);}
        LinearLayout nav=row();nav.setPadding(dp(6),dp(4),dp(6),dp(4));nav.setBackgroundColor(0xff1a211d);root.addView(nav,-1,-2);
        for(String t:new String[]{"Masa",NOTES,TASKS,"Kasa"}){TextView b=button(Dil.t(t),tab.equals(t)?0xff304839:0xff1a211d,tab.equals(t)?MINT:MUTE,()->go(t));b.setTextSize(15);b.setPadding(dp(2),dp(9),dp(2),dp(9));b.setMaxLines(1);flex(nav,b);}
    }
    void section(String s){gap(content,18);content.addView(text(s,20,FG,true));gap(content,8);}
    List<JSONObject> list(String key){List<JSONObject> out=new ArrayList<>();JSONArray arr=state.optJSONArray(key);for(int i=0;i<arr.length();i++)out.add(arr.optJSONObject(i));return out;}
    boolean matches(String s){return s.toLowerCase(tr).contains(query.toLowerCase(tr));}
    void showTasks(boolean home){
        List<JSONObject> ts=list("tasks");ts.sort(Comparator.comparing((JSONObject t)->t.optBoolean("done")).thenComparing(t->t.optString("day").isEmpty()?"9999":t.optString("day")).thenComparing(t->t.optString("time").isEmpty()?"99":t.optString("time")).thenComparing(t->-t.optInt("priority")));
        int n=0;for(JSONObject t:ts){if((home&&t.optBoolean("done"))||!matches(t.optString("title")))continue;
            LinearLayout line=row();line.setBackground(bg(PANEL,13));content.addView(line,-1,-2);
            CheckBox cb=new CheckBox(a);cb.setContentDescription(Dil.t("{0} tamamlandı",t.optString("title")));cb.setChecked(t.optBoolean("done"));line.addView(cb,dp(56),dp(56));
            cb.setOnClickListener(v->{try{apply("toggle",new JSONObject().put("id",t.getString("id")).put("done",cb.isChecked()));}catch(Exception ignored){}});
            String when=t.optString("day");int pri=t.optInt("priority",1);
            if(!when.isEmpty())try{when=LocalDate.parse(when).equals(LocalDate.now())?Dil.t("Bugün"):Dil.day(LocalDate.parse(when));if(!t.optString("time").isEmpty())when+=", "+Dil.time(t.optString("time"));}catch(Exception ignored){}
            if(!t.optBoolean("done")&&!repeatName(t.optString("repeat")).isEmpty())when+=", "+repeatName(t.optString("repeat")).toLowerCase(Dil.locale);
            String meta=when+(pri==1?"":(when.isEmpty()?"":", ")+Dil.t("{0} öncelik",priorities[pri].toLowerCase(Dil.locale)));
            LinearLayout body=col();body.addView(text(t.optString("title"),15,FG,true));if(!meta.isEmpty())body.addView(text(meta,12,MUTE,false));body.setPadding(0,dp(10),dp(9),dp(10));body.setOnClickListener(v->task(t));flex(line,body);gap(content,6);if(++n==3&&home)break;
        }if(n==0)content.addView(text(query.isEmpty()?Dil.t("Burada gösterilecek görev yok."):Dil.t("Eşleşen görev bulunamadı."),14,MUTE,false));
    }
    private static final String[] repeats={"","daily","weekdays","weekly","monthly"},repeatKeys={"Tekrar yok","Her gün","Hafta içi","Her hafta","Her ay"}; /*kimlik*/
    private static int repeatIndex(String r){return Math.max(0,Arrays.asList(repeats).indexOf(r.split("-")[0]));}
    private static String repeatName(String r){int i=repeatIndex(r);return i==0?"":Dil.t(repeatKeys[i]);}
    /** Nottaki resim, ses ve çizimler bu arayüzde yalnızca açılır; eklemek için tam arayüz gerekir. */
    private static String mediaText(JSONObject n){
        int pictures=0,sounds=0,pdfs=0,drawings=Drawing.count(n.optString("draw"));JSONArray f=DeskStore.filesOf(n);
        for(int i=0;i<f.length();i++)if("image".equals(f.optJSONObject(i).optString("type")))pictures++;else if("pdf".equals(f.optJSONObject(i).optString("type")))pdfs++;else sounds++;
        List<String> out=new ArrayList<>();if(pictures>0)out.add(Dil.n(pictures,"{0} resim"));if(drawings>0)out.add(Dil.n(drawings,"{0} çizim"));if(sounds>0)out.add(Dil.n(sounds,"{0} ses kaydı"));if(pdfs>0)out.add(Dil.n(pdfs,"{0} PDF"));return String.join(", ",out);
    }
    private void media(JSONObject n){
        ScrollView scroll=new ScrollView(a);LinearLayout l=col();pad(l,14);scroll.addView(l);JSONArray f=DeskStore.filesOf(n);
        for(int i=0;i<f.length();i++){JSONObject x=f.optJSONObject(i);String id=x.optString("id");
            if("audio".equals(x.optString("type"))){int s=x.optInt("ms")/1000;l.addView(button(Dil.t("Ses kaydını çal ({0})",s/60+":"+String.format(Locale.ROOT,"%02d",s%60)),PANEL,MINT,()->a.command("play:"+id)));gap(l,8);continue;}
            if("pdf".equals(x.optString("type"))){l.addView(text(x.optString("name"),16,MINT,false));try{byte[] b=db.openMedia(id,true);if(b!=null)picture(l,BitmapFactory.decodeByteArray(b,0,b.length));}catch(Exception ignored){}continue;}
            try{byte[] b=db.openMedia(id,false);BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;if(b!=null)picture(l,BitmapFactory.decodeByteArray(b,0,b.length,o));}catch(Exception|OutOfMemoryError ex){l.addView(text(Dil.t("Resim açılamadı."),14,MUTE,false));}}
        try{JSONArray d=n.optString("draw").isEmpty()?new JSONArray():new JSONArray(n.optString("draw"));for(int i=0;i<d.length();i++)picture(l,Pictures.drawing(Drawing.strokes(d.getJSONObject(i)),Drawing.paper(d.getJSONObject(i)),Math.min(900,a.getResources().getDisplayMetrics().widthPixels)));}catch(Exception|OutOfMemoryError ex){l.addView(text(Dil.t("Çizim açılamadı."),14,MUTE,false));}
        new AlertDialog.Builder(a).setTitle(mediaText(n)).setView(scroll).setPositiveButton(Dil.t("Kapat"),null).setOnDismissListener(x->a.command("stopSound")).show();
    }
    private void picture(LinearLayout l,Bitmap b){if(b==null)return;ImageView v=new ImageView(a);v.setImageBitmap(b);v.setAdjustViewBounds(true);l.addView(v,-1,-2);gap(l,10);}
    private void trash(){
        JSONArray rows=state.optJSONArray(tab.equals("Kasa")&&db.opened()?"hiddenTrash":"trash");boolean secret=tab.equals("Kasa")&&db.opened();
        if(rows==null||rows.length()==0){new AlertDialog.Builder(a).setTitle(Dil.t("Çöp kutusu")).setMessage(Dil.t("Çöp kutusu boş. Sildiğin not ve görevler 30 gün burada bekler.")).setPositiveButton(Dil.t("Kapat"),null).show();return;}
        String[] names=new String[rows.length()];for(int i=0;i<names.length;i++){JSONObject r=rows.optJSONObject(i);String t=r.optString("title");names[i]=(t.isEmpty()?Dil.t("Başlıksız not"):t)+"\n"+Dil.n(r.optInt("days"),Dil.t("{0} gün kaldı"));}
        new AlertDialog.Builder(a).setTitle(Dil.t("Geri almak için dokun")).setItems(names,(d,i)->{try{if(apply("restore",new JSONObject().put("id",rows.getJSONObject(i).getString("id")).put("fromVault",secret)))alert(Dil.t("Geri alındı."));}catch(Exception ignored){}})
            .setNegativeButton(Dil.t("Kapat"),null).setNeutralButton(Dil.t("Boşalt"),(d,w)->new AlertDialog.Builder(a).setTitle(Dil.t("Çöp kutusu boşaltılsın mı?")).setMessage(Dil.t("İçindeki kayıtlar kalıcı olarak silinir, geri alınamaz.")).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Boşalt"),(x,y)->{try{apply("emptyTrash",new JSONObject().put("fromVault",secret));}catch(Exception ignored){}}).show()).show();
    }
    void showNotes(boolean hidden,boolean home){
        List<JSONObject> ns=list(hidden?"hidden":"notes");ns.sort(Comparator.comparing((JSONObject n)->!n.optBoolean("pin")).thenComparing(n->-n.optLong("updated")));
        int count=0;for(JSONObject n:ns){if(!matches(n.optString("title")+" "+n.optString("body")+" "+n.optString("tag")))continue;LinearLayout card=col();pad(card,13);card.setBackground(bg(paper[n.optInt("color",0)],13));content.addView(card,-1,-2);
            card.addView(text(Dil.t(n.optString("tag",tags[0]))+(n.optBoolean("pin")?", "+Dil.t("Sabit").toLowerCase(Dil.locale):""),11,DARK,true));gap(card,4);String title=n.optString("title"),body=n.optString("body");TextView line=text(title.isEmpty()?body:title,17,DARK,true);line.setMaxLines(2);card.addView(line);if(!title.isEmpty()&&!body.isEmpty()){TextView small=text(body,13,DARK,false);small.setMaxLines(2);card.addView(small);}if(!mediaText(n).isEmpty())card.addView(text(mediaText(n),12,DARK,true));card.setOnClickListener(v->note(n,hidden));gap(content,7);if(++count==4&&home)break;
        }if(count==0)content.addView(text(query.isEmpty()?Dil.t("İlk notun için yeni bir sayfa aç."):Dil.t("Eşleşen not bulunamadı."),14,MUTE,false));
    }
    void search(){EditText q=new EditText(a);q.setSingleLine(true);q.setHint(Dil.t("Ara"));q.setText(query);new AlertDialog.Builder(a).setTitle(tab.equals("Kasa")?Dil.t("Kasada ara"):Dil.t("Defterde ara")).setView(q).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Ara"),(d,w)->{query=q.getText().toString().trim();render();}).show();}
    EditText field(LinearLayout l,String hint,String val,boolean many){EditText e=new EditText(a);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);e.setTextSize(18);e.setHint(hint);e.setText(val);e.setSingleLine(!many);if(many){e.setMinLines(3);e.setGravity(Gravity.TOP);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);}l.addView(e);return e;}
    Spinner options(LinearLayout l,String label,String[] values,int sel){l.addView(text(label,12,MUTE,true));Spinner sp=new Spinner(a);ArrayAdapter<String> ad=new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,values);sp.setAdapter(ad);sp.setSelection(Math.max(0,sel));l.addView(sp);return sp;}
    boolean apply(String op,JSONObject args){try{db.change(op,args.put("scope",db.scope()));Widgets.refresh(a);render();return true;}catch(Exception ex){alert(ex.getMessage()==null?Dil.t("Kayıt tamamlanamadı."):Dil.t(ex.getMessage()));return false;}}
    void del(String op,JSONObject n,boolean secret){new AlertDialog.Builder(a).setTitle(Dil.t("Çöp kutusuna taşınsın mı?")).setMessage(Dil.t("30 gün içinde Profil, Çöp kutusu bölümünden geri alabilirsin.")).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Sil"),(d,w)->{try{if(apply(op,new JSONObject().put("id",n.getString("id")).put("fromVault",secret))&&editor!=null)editor.dismiss();}catch(Exception ignored){}}).show();}
    void note(JSONObject n,boolean hidden){
        boolean existing=n!=null;JSONObject item=existing?n:new JSONObject();sensitive=hidden;ScrollView scroll=new ScrollView(a);LinearLayout form=col();pad(form,14);scroll.addView(form);
        EditText title=field(form,Dil.t("Başlık"),item.optString("title"),false),body=field(form,Dil.t("Aklındakini yaz…"),item.optString("body"),true);
        Spinner tag=options(form,Dil.t("Etiket"),all(tags),Arrays.asList(tags).indexOf(item.optString("tag",tags[0]))),color=options(form,Dil.t("Kâğıt rengi"),colors,item.optInt("color"));
        if(existing&&!mediaText(item).isEmpty()){gap(form,8);form.addView(button(Dil.t("Göster: {0}",mediaText(item)),PANEL,MINT,()->media(item)));gap(form,8);}
        CheckBox pin=new CheckBox(a);pin.setText(Dil.t("Üste sabitle"));pin.setTextSize(17);pin.setMinHeight(dp(48));pin.setChecked(item.optBoolean("pin"));form.addView(pin);
        CheckBox secret=new CheckBox(a);secret.setText(Dil.t("Kasada sakla"));secret.setTextSize(17);secret.setMinHeight(dp(48));secret.setChecked(hidden);form.addView(secret);
        secret.setOnClickListener(v->{if(secret.isChecked()&&!db.opened()){secret.setChecked(false);afterUnlock=()->{secret.setChecked(true);sensitive=true;if(editor!=null)editor.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);};a.command("vault");}else sensitive=hidden||secret.isChecked();});
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(hidden?Dil.t("Gizli not"):existing?Dil.t("Notu düzenle"):Dil.t("Yeni not")).setView(scroll).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Kaydet"),null);
        if(existing)b.setNeutralButton(Dil.t("Sil"),null);AlertDialog dialog=b.create();editor=dialog;dialog.setOnDismissListener(d->{if(editor==dialog){editor=null;sensitive=false;afterUnlock=null;}});dialog.show();if(hidden)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{try{JSONObject arg=new JSONObject().put("id",item.optString("id")).put("title",title.getText().toString()).put("body",body.getText().toString()).put("tag",tags[tag.getSelectedItemPosition()]).put("color",color.getSelectedItemPosition()).put("pin",pin.isChecked()).put("fromVault",existing&&hidden).put("toVault",secret.isChecked());if(apply("note",arg)){dialog.dismiss();if(secret.isChecked())go("Kasa");else if(hidden)go(NOTES);}}catch(Exception ex){alert(Dil.t("Not kaydedilemedi."));}});
        if(existing)dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->del("deleteNote",item,hidden));
    }
    void task(JSONObject n){
        boolean exists=n!=null;JSONObject t=exists?n:new JSONObject();LinearLayout form=col();pad(form,14);ScrollView scroll=new ScrollView(a);scroll.addView(form);EditText title=field(form,Dil.t("Görevin adı"),t.optString("title"),false);TextView hint=button("",INK,MINT,()->{});hint.setVisibility(View.GONE);form.addView(hint);
        if(a.canVoice()){form.addView(button(Dil.t("Konuşarak yaz"),PANEL,MINT,()->a.command("voice")));onVoice=said->{String old=title.getText().toString().trim();title.setText(old.isEmpty()?said:old+" "+said);title.setSelection(title.length());};}
        String[] day={exists?t.optString("day"):LocalDate.now().toString()},time={t.optString("time")};
        Spinner priority=options(form,Dil.t("Öncelik"),priorities,t.optInt("priority",1));TextView calendar=button(day[0].isEmpty()?Dil.t("Tarih seç"):day[0],PANEL,MINT,()->{});form.addView(calendar);calendar.setOnClickListener(v->{LocalDate d=day[0].isEmpty()?LocalDate.now():LocalDate.parse(day[0]);new DatePickerDialog(a,(picker,y,m,dd)->{day[0]=LocalDate.of(y,m+1,dd).toString();calendar.setText(day[0]);},d.getYear(),d.getMonthValue()-1,d.getDayOfMonth()).show();});
        Spinner repeat=options(form,Dil.t("Tekrar"),all(repeatKeys),repeatIndex(t.optString("repeat")));
        gap(form,8);TextView clock=button("",PANEL,MINT,()->{}),noClock=button(Dil.t("Saati kaldır"),INK,MUTE,()->{}),info=text(Dil.t("Saat seçersen 30 dakika önce bildirim gelir."),13,MUTE,false);
        Runnable showClock=()->{clock.setText(time[0].isEmpty()?Dil.t("Saat seç"):Dil.time(time[0]));noClock.setVisibility(time[0].isEmpty()?View.GONE:View.VISIBLE);};showClock.run();
        clock.setOnClickListener(v->{int[] at={LocalTime.now().getHour(),0};if(!time[0].isEmpty()){LocalTime l=LocalTime.parse(time[0]);at[0]=l.getHour();at[1]=l.getMinute();}
            new TimePickerDialog(a,(picker,h,m)->{time[0]=String.format(Locale.ROOT,"%02d:%02d",h,m);if(day[0].isEmpty()){day[0]=LocalDate.now().toString();calendar.setText(day[0]);}showClock.run();},at[0],at[1],!Dil.h12).show();});
        noClock.setOnClickListener(v->{time[0]="";showClock.run();});
        form.addView(button(Dil.t("Tarihsiz"),INK,MUTE,()->{day[0]="";time[0]="";calendar.setText(Dil.t("Tarih seç"));showClock.run();}));form.addView(clock);form.addView(noClock);gap(form,6);form.addView(info);
        watch(title,day,()->{try{JSONObject s=new JSONObject(suggested);String d=s.optString("day"),h=s.optString("time");
            boolean on=!d.isEmpty()&&!(d.equals(day[0])&&(h.isEmpty()||h.equals(time[0])));hint.setVisibility(on||s.has("error")?View.VISIBLE:View.GONE);
            if(s.has("error")){hint.setText(Dil.t("Öneri çalışmadı ({0})",s.optString("error")));return;}if(!on)return;
            hint.setText(Dil.t("Öneri: {0}",(d.equals(LocalDate.now().toString())?Dil.t("Bugün"):d.equals(LocalDate.now().plusDays(1).toString())?Dil.t("Yarın"):Dil.day(LocalDate.parse(d)))+(h.isEmpty()?"":", "+Dil.time(h))));
            hint.setOnClickListener(v->{day[0]=d;if(!h.isEmpty())time[0]=h;if(!s.optString("repeat").isEmpty())repeat.setSelection(repeatIndex(s.optString("repeat")));calendar.setText(d);showClock.run();String rest=s.optString("rest");if(!rest.isEmpty()){title.setText(rest);title.setSelection(title.length());}hint.setVisibility(View.GONE);});}catch(Exception ex){hint.setVisibility(View.GONE);}});
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(exists?Dil.t("Görevi düzenle"):Dil.t("Yeni görev")).setView(scroll).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Kaydet"),null);if(exists)b.setNeutralButton(Dil.t("Sil"),null);AlertDialog d=b.show();editor=d;d.setOnDismissListener(x->{onVoice=null;onSuggest=null;suggestId++;if(editor==d)editor=null;});
        d.getButton(-1).setOnClickListener(v->{try{JSONObject arg=new JSONObject().put("id",t.optString("id")).put("title",title.getText().toString()).put("day",day[0]).put("time",time[0]).put("repeat",repeats[repeat.getSelectedItemPosition()]).put("priority",priority.getSelectedItemPosition());if(apply("task",arg)){d.dismiss();a.taskSaved(arg);}}catch(Exception ex){alert(Dil.t("Görev kaydedilemedi."));}});if(exists)d.getButton(-3).setOnClickListener(v->del("deleteTask",t,false));
    }
    /** Sesle plan, hafif arayüz: telefonun konuşma penceresi açılır, çıkan liste seçilerek ya da onaysız kaydedilir. */
    void plan(String before,boolean speak){
        if(speak&&a.canVoice()){onVoice=said->{onVoice=null;plan((before+" "+said).trim(),false);};a.command("voice");return;}
        if(before.isEmpty()){LinearLayout form=col();pad(form,14);EditText box=field(form,Dil.t("Yarın 19'da toplantım var…"),"",true);new AlertDialog.Builder(a).setTitle(Dil.t("Planını yaz")).setView(form).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Listeye çevir"),(d,w)->{String s=box.getText().toString().trim();if(!s.isEmpty())plan(s,false);}).show();return;}
        JSONArray found;try{found=PlanTalk.hear(before,java.time.LocalDateTime.now());}catch(Exception ex){found=new JSONArray();}
        if(found.length()==0){alert(Dil.t("Bundan bir görev ya da not çıkaramadım."));return;}
        JSONArray list=found;String[] names=new String[list.length()];boolean[] on=new boolean[names.length];Arrays.fill(on,true);
        for(int i=0;i<names.length;i++){JSONObject o=list.optJSONObject(i);String day=o.optString("day"),rep=repeatName(o.optString("repeat"));names[i]=o.optString("kind").equals("note")?Dil.t("Not: {0}",o.optString("body")):o.optString("title")+"\n"+(day.isEmpty()?Dil.t("Tarih yok"):Dil.dayName(LocalDate.parse(day)))+(o.optString("time").isEmpty()?"":", "+Dil.time(o.optString("time")))+(rep.isEmpty()?"":", "+rep.toLowerCase(Dil.locale));}
        if(DeskActivity.planAuto(a)){savePlan(list,on);return;}
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(Dil.t("Bunları kaydedeyim mi?")).setMultiChoiceItems(names,on,(d,i,c)->on[i]=c).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Kaydet"),(d,w)->savePlan(list,on));
        if(a.canVoice())b.setNeutralButton(Dil.t("Devam et"),(d,w)->plan(before,true));b.show();
    }
    private void savePlan(JSONArray list,boolean[] on){
        int n=0;JSONObject timed=null;
        for(int i=0;i<on.length;i++)if(on[i])try{JSONObject o=list.getJSONObject(i);boolean note=o.getString("kind").equals("note");JSONObject arg=note?new JSONObject().put("body",o.getString("body")).put("tag",tags[0]):new JSONObject().put("title",o.getString("title")).put("day",o.getString("day")).put("time",o.getString("time")).put("repeat",o.getString("repeat")).put("priority",1);
            if(!apply(note?"note":"task",arg))break;n++;if(!note&&!o.getString("time").isEmpty())timed=arg;}catch(Exception ex){break;}
        if(n>0)alert(Dil.n(n,"{0} kayıt eklendi."));if(timed!=null)a.taskSaved(timed);
    }
    void profile(){
        String[][] entries={{Dil.t("Google ile oturum aç"),"google"},{Dil.t("Cihaz kilidiyle oturum aç"),"device"},{Dil.t("Çöp kutusu"),""},{Dil.t("Yedek al"),"backup"},{Dil.t("Yedekten geri yükle"),"restoreBackup"},{Dil.t("Görev panosu widget’ını ekle"),"widgetTasks"},{Dil.t("Hızlı not widget’ını ekle"),"widgetNotes"},
            {Dil.t("Ekip defterleri"),"teams"},{Dil.t("Günlük plan hatırlatması"),"dailyReminder"},{Dil.t("Dil · Language"),"language"},{DeskActivity.planAuto(a)?Dil.t("Sesle planı onaylı kaydet"):Dil.t("Sesle planı onaysız kaydet"),"planAuto"},{Dil.t("Sesle planla kutucuğunu ekle"),"planTile"},{Dil.t("Oturumu kapat"),"signout"},{Dil.t("Gizlilik politikası"),"privacy"},{Dil.t("Hesap silme"),"deletion"},{Dil.t("Bu defteri telefondan sil"),"eraseLocal"}};
        String[] names=new String[entries.length];for(int i=0;i<names.length;i++)names[i]=entries[i][0];
        new AlertDialog.Builder(a).setTitle(Dil.t(state.optString("profile"))+" · "+Dil.t(state.optString("sync"))).setItems(names,(d,w)->{if(entries[w][1].isEmpty())trash();else if(entries[w][1].equals("planAuto")){boolean auto=!DeskActivity.planAuto(a);DeskActivity.setPlanAuto(a,auto);alert(auto?Dil.t("Bundan sonra söylediklerin doğrudan kaydedilecek."):Dil.t("Bundan sonra önce listeyi göreceksin."));}else if(entries[w][1].equals("backup"))new AlertDialog.Builder(a).setTitle(Dil.t("Yedek al")).setMessage(Dil.t("Gizli kasa yedeğe girmez. Dosya şifreli değildir, açan herkes notlarını okuyabilir. Sana ait bir yere kaydet.")).setNegativeButton(Dil.t("Vazgeç"),null).setPositiveButton(Dil.t("Devam"),(x,y)->a.command("backup")).show();else a.command(entries[w][1]);}).show();
    }
}
