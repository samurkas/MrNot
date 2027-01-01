package app.katman.notes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

final class Widgets {
    private static final int FLAGS=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
    static void refresh(Context c) {
        TaskReminder.refresh(c);
        AppWidgetManager man=AppWidgetManager.getInstance(c);
        for(Class<?> type:new Class<?>[]{TaskWidget.class,NoteWidget.class}) {
            int[] ids=man.getAppWidgetIds(new ComponentName(c,type));
            if(ids.length>0) render(c,man,ids,type==TaskWidget.class);
        }
    }
    static PendingIntent launch(Context c,String action,String id,String scope) {
        Intent i=new Intent(c,DeskActivity.class).setAction("app.katman.OPEN").setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .setData(new Uri.Builder().scheme("katman").authority("desk").appendPath(action).appendPath(id).appendQueryParameter("s",scope).build());
        return PendingIntent.getActivity(c,0,i,FLAGS);
    }
    static void render(Context c,AppWidgetManager mgr,int[] ids,boolean tasks) {
        try {
            JSONObject data=DeskStore.get(c).publicView(); String scope=data.getString("scope");
            RemoteViews v=new RemoteViews(c.getPackageName(),tasks?R.layout.task_widget:R.layout.note_widget);
            v.setTextViewText(R.id.widget_heading,tasks?Dil.t("MrNot · Görev panosu"):Dil.t("MrNot · Hızlı not"));v.setContentDescription(R.id.widget_add,tasks?Dil.t("Görev ekle"):Dil.t("Not yaz"));
            v.setOnClickPendingIntent(R.id.widget_root,launch(c,tasks?"tasks":"notes","",scope));
            v.setOnClickPendingIntent(R.id.widget_add,launch(c,tasks?"newTask":"newNote","",scope));
            JSONArray src=data.getJSONArray(tasks?"tasks":"notes"); List<JSONObject> list=new ArrayList<>();
            for(int i=0;i<src.length();i++) {
                JSONObject o=src.getJSONObject(i); if(!tasks||!o.optBoolean("done")) list.add(o);
            }
            if(tasks) {
                list.sort(Comparator.comparing((JSONObject o)->o.optString("day").isEmpty()?"9999":o.optString("day"))
                  .thenComparing((JSONObject o)->o.optString("time").isEmpty()?"99":o.optString("time")).thenComparing((JSONObject o)->-o.optInt("priority",1)).thenComparingLong(o->o.optLong("created")));
                int[] rows={R.id.task_0,R.id.task_1,R.id.task_2};
                for(int i=0;i<rows.length;i++) {
                    int row=rows[i]; v.setViewVisibility(row,i<list.size()||i==0?View.VISIBLE:View.GONE);
                    if(i>=list.size()) {v.setTextViewText(row,Dil.t("Planın açık. Görev ekle."));v.setOnClickPendingIntent(row,launch(c,"newTask","",scope));continue;}
                    JSONObject task=list.get(i);String label=task.getString("title"),id=task.getString("id"),time=task.optString("time");
                    if(!time.isEmpty()&&java.time.LocalDate.now().toString().equals(task.optString("day")))label=Dil.time(time)+"  "+label;
                    v.setTextViewText(row,"▢  "+label);v.setContentDescription(row,Dil.t("{0} görevini tamamla",label));
                    Uri u=new Uri.Builder().scheme("katman").authority("complete").appendPath(scope).appendPath(id).build();
                    Intent tick=new Intent(c,TaskWidget.class).setAction("app.katman.COMPLETE").setData(u);
                    v.setOnClickPendingIntent(row,PendingIntent.getBroadcast(c,0,tick,FLAGS));
                }
            } else {
                list.sort(Comparator.comparing((JSONObject o)->!o.optBoolean("pin")).thenComparing((JSONObject o)->-o.optLong("updated")));
                JSONObject o=list.isEmpty()?null:list.get(0);
                String title=o==null?Dil.t("İlk notunu yaz"):o.optString("title");
                v.setTextViewText(R.id.note_title,title.isEmpty()?Dil.t("Başlıksız not"):title);
                String body=o==null?Dil.t("Yeni bir sayfa açmak için + düğmesine dokun."):o.optString("body");
                v.setTextViewText(R.id.note_excerpt,body.substring(0,Math.min(220,body.length())));
                v.setOnClickPendingIntent(R.id.widget_root,launch(c,o==null?"newNote":"note",o==null?"":o.optString("id"),scope));
            }
            mgr.updateAppWidget(ids,v);
        } catch(Exception e) {
            RemoteViews empty=new RemoteViews(c.getPackageName(),tasks?R.layout.task_widget:R.layout.note_widget);
            mgr.updateAppWidget(ids,empty);
        }
    }
}
