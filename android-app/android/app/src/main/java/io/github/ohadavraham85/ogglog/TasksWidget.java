package io.github.ohadavraham85.ogglog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** "המשימות שלי": a coloured header (count, 🔍, ＋), filter chips (today / late / urgent / all mine / done — a tap filters right here)
 *  and a scrolling list of task cards (TasksService); a card opens its task, ○ completes it, 🔔 sets a reminder. */
public class TasksWidget extends AppWidgetProvider {
    static final String ACTION_FILTER = "io.github.ohadavraham85.ogglog.TASKS_FILTER";
    static final String[] FILTERS = {"today", "late", "urgent", "all", "done"};
    private static final int[] CHIPS = {R.id.chip_today, R.id.chip_late, R.id.chip_urgent, R.id.chip_all, R.id.chip_done};
    private static final String[] NAMES = {"היום", "באיחור", "דחופות", "הכל", "הושלמו"};

    static String filter(Context ctx) { return ctx.getSharedPreferences("ogg_widgets", Context.MODE_PRIVATE).getString("tasks_filter", "today"); }

    /** how many tasks each filter shows (the same rules as TasksService) */
    static int count(JSONArray all, String f) {
        int n = 0;
        if (all != null) for (int i = 0; i < all.length(); i++) { JSONObject t = all.optJSONObject(i); if (t != null && TasksService.keep(t, f)) n++; }
        return n;
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION_FILTER.equals(intent.getAction())) {
            ctx.getSharedPreferences("ogg_widgets", Context.MODE_PRIVATE).edit().putString("tasks_filter", intent.getStringExtra("f")).apply();
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, TasksWidget.class));
            onUpdate(ctx, m, ids);
            return;
        }
        super.onReceive(ctx, intent);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        WidgetRefresh.schedule(ctx);
        JSONObject d = WidgetData.load(ctx);
        JSONArray all = d.optJSONArray("tasks");
        String f = filter(ctx);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_tasks);
            int shown = count(all, f);
            v.setTextViewText(R.id.title, "המשימות שלי");
            v.setTextViewText(R.id.sub, ("done".equals(f) ? shown + " הושלמו לאחרונה" : shown + " מתוך " + d.optInt("mineOpen", 0)) + (d.has("at") ? " · " + d.optString("at") : ""));
            for (int i = 0; i < CHIPS.length; i++) {
                boolean on = FILTERS[i].equals(f);
                v.setTextViewText(CHIPS[i], NAMES[i] + "  " + count(all, FILTERS[i]));
                v.setViewVisibility(CHIPS[i], android.view.View.VISIBLE);
                v.setInt(CHIPS[i], "setBackgroundResource", on ? R.drawable.chip_on : (i == 1 ? R.drawable.chip_red : i == 2 ? R.drawable.chip_orange : R.drawable.chip_off));
                v.setTextColor(CHIPS[i], on ? 0xFFFFFFFF : (i == 1 ? 0xFFB71C1C : i == 2 ? 0xFFA65A00 : i == 4 ? 0xFF17752F : 0xFF0D5C63));
                Intent fi = new Intent(ctx, TasksWidget.class).setAction(ACTION_FILTER).putExtra("f", FILTERS[i]);
                v.setOnClickPendingIntent(CHIPS[i], PendingIntent.getBroadcast(ctx, 200 + i, fi, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
            // the list: rows come from TasksService; a tap fills in its own link (task / done / bell)
            Intent svc = new Intent(ctx, TasksService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            v.setRemoteAdapter(R.id.list, svc);
            v.setEmptyView(R.id.list, R.id.empty);
            v.setTextViewText(R.id.empty, "today".equals(f) ? "אין משימות להיום ✓" : "late".equals(f) ? "אין משימות באיחור ✓" : "done".equals(f) ? "עוד אין משימות שהושלמו" : "אין משימות כאן ✓");
            // the template has no data: each row fills in its own ogglog:// link (a fill-in cannot replace data the template already has)
            Intent tpl = new Intent(Intent.ACTION_VIEW).setClass(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(ctx, 300, tpl, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            v.setOnClickPendingIntent(R.id.search, WidgetData.open(ctx, "search=tasks", 11));
            v.setOnClickPendingIntent(R.id.add, WidgetData.open(ctx, "new=task", 12));
            v.setOnClickPendingIntent(R.id.refresh, WidgetData.refresh(ctx, 13));
            v.setOnClickPendingIntent(R.id.head, WidgetData.open(ctx, "view=Tasks&mine=1", 10));
            m.updateAppWidget(id, v);
        }
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }
}
