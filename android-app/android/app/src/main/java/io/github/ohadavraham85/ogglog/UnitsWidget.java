package io.github.ohadavraham85.ogglog;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** The units board in short: per group how many work out of how many, and the faults; a tap opens the control screen. */
public class UnitsWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        JSONObject u = WidgetData.load(ctx).optJSONObject("units");
        JSONArray gs = u != null ? u.optJSONArray("groups") : null;
        String title = u != null && !u.optString("title").isEmpty() ? u.optString("title") : "סטטוס יחידות";
        StringBuilder lines = new StringBuilder();
        int down = 0;
        if (gs != null) for (int i = 0; i < gs.length(); i++) {
            JSONObject g = gs.optJSONObject(i); if (g == null) continue;
            if (lines.length() > 0) lines.append("   ");
            lines.append(g.optString("g")).append("  ").append(g.optInt("ok")).append("/").append(g.optInt("total"));
            down += g.optInt("down");
        }
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_units);
            v.setTextViewText(R.id.title, title);
            v.setTextViewText(R.id.lines, lines.length() > 0 ? lines.toString() : "עוד לא הוגדרו יחידות");
            v.setTextViewText(R.id.alarm, down > 0 ? "⚠ " + down + " לא בעבודה" : "✓ הכל בעבודה");
            v.setInt(R.id.alarm, "setBackgroundResource", down > 0 ? R.drawable.widget_chip_red : R.drawable.widget_chip_green);
            v.setOnClickPendingIntent(R.id.root, WidgetData.open(ctx, "units=1", 20));
            m.updateAppWidget(id, v);
        }
    }
}
