package io.github.ohadavraham85.ogglog;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** "המשימות שלי להיום": my open tasks due today or late; a tap on a line opens that task, on the rest — my tasks. */
public class TasksWidget extends AppWidgetProvider {
    private static final int[] ROWS = {R.id.row1, R.id.row2, R.id.row3, R.id.row4};

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        JSONObject d = WidgetData.load(ctx), today = d.optJSONObject("today");
        JSONArray items = today != null ? today.optJSONArray("items") : null;
        int n = today != null ? today.optInt("n", 0) : 0, open = d.optInt("mineOpen", 0);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_tasks);
            v.setTextViewText(R.id.title, "המשימות שלי להיום" + (n > 0 ? " (" + n + ")" : ""));
            v.setTextViewText(R.id.sub, open + " פתוחות" + (d.has("at") ? " · עודכן " + d.optString("at") : ""));
            for (int i = 0; i < ROWS.length; i++) {
                JSONObject it = items != null ? items.optJSONObject(i) : null;
                if (it == null) { v.setViewVisibility(ROWS[i], View.GONE); continue; }
                String no = it.optInt("no", 0) > 0 ? "#" + it.optInt("no") + " " : "";
                String when = it.optString("d", "");
                v.setTextViewText(ROWS[i], "• " + no + it.optString("t") + (when.isEmpty() ? "" : " · " + when));
                v.setViewVisibility(ROWS[i], View.VISIBLE);
                v.setOnClickPendingIntent(ROWS[i], WidgetData.open(ctx, "task=" + android.net.Uri.encode(it.optString("id")), 100 + i));
            }
            v.setViewVisibility(R.id.empty, n == 0 ? View.VISIBLE : View.GONE);
            v.setOnClickPendingIntent(R.id.root, WidgetData.open(ctx, "view=Tasks&mine=1", 10));
            m.updateAppWidget(id, v);
        }
    }
}
