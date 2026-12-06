package io.github.ohadavraham85.ogglog;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** "+": the app opens and asks — a new task or a new event. */
public class QuickWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_quick);
            v.setOnClickPendingIntent(R.id.root, WidgetData.open(ctx, "new=choose", 30));
            m.updateAppWidget(id, v);
        }
    }
}
