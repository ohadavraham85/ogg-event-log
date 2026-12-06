package io.github.ohadavraham85.ogglog;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** The log: open events (a tap on one opens it), 🔍 straight to the search, ＋ a new event or task. */
public class EventsWidget extends AppWidgetProvider {
    private static final int[] ROWS = {R.id.row1, R.id.row2, R.id.row3};

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        JSONObject e = WidgetData.load(ctx).optJSONObject("events");
        JSONArray items = e != null ? e.optJSONArray("items") : null;
        int open = e != null ? e.optInt("open", 0) : 0;
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_events);
            v.setTextViewText(R.id.title, "אירועים פתוחים (" + open + ")");
            for (int i = 0; i < ROWS.length; i++) {
                JSONObject it = items != null ? items.optJSONObject(i) : null;
                if (it == null) { v.setViewVisibility(ROWS[i], View.GONE); continue; }
                String no = it.optInt("no", 0) > 0 ? "#" + it.optInt("no") + " " : "";
                v.setTextViewText(ROWS[i], "• " + no + it.optString("t") + (it.optString("w").isEmpty() ? "" : " · " + it.optString("w")));
                v.setViewVisibility(ROWS[i], View.VISIBLE);
                v.setOnClickPendingIntent(ROWS[i], WidgetData.open(ctx, "event=" + android.net.Uri.encode(it.optString("id")), 400 + i));
            }
            v.setViewVisibility(R.id.empty, open == 0 ? View.VISIBLE : View.GONE);
            v.setOnClickPendingIntent(R.id.search, WidgetData.open(ctx, "search=events", 41));
            v.setOnClickPendingIntent(R.id.add, WidgetData.open(ctx, "new=choose", 42));
            v.setOnClickPendingIntent(R.id.root, WidgetData.open(ctx, "view=List", 40));
            m.updateAppWidget(id, v);
        }
    }
}
