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

/** The log, like the tasks widget: a coloured header (count, 🔍 straight to the search, ＋ a new event or task), filter chips
 *  (open / today / faults / all) and a scrolling list of event cards (EventsService); a card opens its event. */
public class EventsWidget extends AppWidgetProvider {
    static final String ACTION_FILTER = "io.github.ohadavraham85.ogglog.EVENTS_FILTER";
    static final String[] FILTERS = {"open", "today", "fault", "all"};
    private static final int[] CHIPS = {R.id.chip_today, R.id.chip_late, R.id.chip_urgent, R.id.chip_all};
    private static final String[] NAMES = {"פתוחים", "היום", "תקלות", "אחרונים"};

    static String filter(Context ctx) { return ctx.getSharedPreferences("ogg_widgets", Context.MODE_PRIVATE).getString("events_filter", "open"); }

    static int count(JSONArray all, String f) {
        int n = 0;
        if (all != null) for (int i = 0; i < all.length(); i++) { JSONObject e = all.optJSONObject(i); if (e != null && EventsService.keep(e, f)) n++; }
        return n;
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION_FILTER.equals(intent.getAction())) {
            ctx.getSharedPreferences("ogg_widgets", Context.MODE_PRIVATE).edit().putString("events_filter", intent.getStringExtra("f")).apply();
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            onUpdate(ctx, m, m.getAppWidgetIds(new ComponentName(ctx, EventsWidget.class)));
            return;
        }
        super.onReceive(ctx, intent);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        WidgetRefresh.schedule(ctx);
        JSONObject e = WidgetData.load(ctx).optJSONObject("events");
        JSONArray all = e != null ? e.optJSONArray("list") : null;
        String f = filter(ctx);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_tasks);   // the same frame as the tasks widget
            v.setTextViewText(R.id.title, "אירועים ביומן");
            v.setViewVisibility(R.id.chip_done, android.view.View.GONE);   // the shared layout's fifth chip is the tasks widget's
            v.setTextViewText(R.id.sub, (e != null ? e.optInt("open", 0) : 0) + " פתוחים" + (WidgetData.load(ctx).has("at") ? " · " + WidgetData.load(ctx).optString("at") : ""));
            for (int i = 0; i < CHIPS.length; i++) {
                boolean on = FILTERS[i].equals(f);
                v.setTextViewText(CHIPS[i], NAMES[i] + "  " + count(all, FILTERS[i]));
                v.setInt(CHIPS[i], "setBackgroundResource", on ? R.drawable.chip_on : (i == 2 ? R.drawable.chip_red : R.drawable.chip_off));
                v.setTextColor(CHIPS[i], on ? 0xFFFFFFFF : (i == 2 ? 0xFFB71C1C : 0xFF0D5C63));
                Intent fi = new Intent(ctx, EventsWidget.class).setAction(ACTION_FILTER).putExtra("f", FILTERS[i]);
                v.setOnClickPendingIntent(CHIPS[i], PendingIntent.getBroadcast(ctx, 500 + i, fi, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
            Intent svc = new Intent(ctx, EventsService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            v.setRemoteAdapter(R.id.list, svc);
            v.setEmptyView(R.id.list, R.id.empty);
            v.setTextViewText(R.id.empty, "open".equals(f) ? "אין אירועים פתוחים ✓" : "fault".equals(f) ? "אין תקלות ✓" : "אין אירועים כאן");
            // the template has no data: each row fills in its own ogglog:// link (a fill-in cannot replace data the template already has)
            Intent tpl = new Intent(Intent.ACTION_VIEW).setClass(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(ctx, 600, tpl, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            v.setOnClickPendingIntent(R.id.search, WidgetData.open(ctx, "search=events", 41));
            v.setOnClickPendingIntent(R.id.add, WidgetData.open(ctx, "new=choose", 42));
            v.setOnClickPendingIntent(R.id.refresh, WidgetData.refresh(ctx, 43));
            v.setOnClickPendingIntent(R.id.head, WidgetData.open(ctx, "view=List", 40));
            v.setContentDescription(R.id.add, "הוספת אירוע או משימה");
            v.setContentDescription(R.id.search, "חיפוש באירועים");
            m.updateAppWidget(id, v);
        }
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }
}
