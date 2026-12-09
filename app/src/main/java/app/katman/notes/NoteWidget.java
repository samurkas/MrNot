package app.katman.notes;
import android.appwidget.*; import android.content.Context;
public final class NoteWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) { Widgets.render(c,m,ids,false); }
}
