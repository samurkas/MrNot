package app.katman.notes;
import android.appwidget.*; import android.content.*; import android.net.Uri; import org.json.JSONObject;
public final class TaskWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) { Widgets.render(c,m,ids,true); }
    @Override public void onReceive(Context c,Intent i) {
        if("app.katman.COMPLETE".equals(i.getAction())) {
            Uri u=i.getData(); if(u!=null&&u.getPathSegments().size()==2) {
                try { DeskStore.get(c).change("toggle",new JSONObject().put("scope",u.getPathSegments().get(0)).put("id",u.getLastPathSegment()).put("done",true)); }
                catch(Exception ignored) {}
                Widgets.refresh(c);
            }
        } else super.onReceive(c,i);
    }
}
