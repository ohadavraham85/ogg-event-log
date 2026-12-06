package io.github.ohadavraham85.ogglog;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The rows of the events widget: one card per event — the stripe red for a fault, orange open, green closed. */
public class EventsService extends RemoteViewsService {
    static boolean keep(JSONObject e, String f) {
        switch (f) {
            case "open": return e.optBoolean("o");
            case "today": return e.optBoolean("td");
            case "fault": return e.optBoolean("f") && e.optBoolean("o");
            default: return true;
        }
    }

    /** one event card (the task card's layout, without ○ and 🔔) — also used by the calendar widget */
    static RemoteViews card(Context ctx, JSONObject e) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_task_item);
        v.setTextColor(R.id.t_title, 0xFF14212B);
        boolean open = e.optBoolean("o"), fault = e.optBoolean("f");
        v.setViewVisibility(R.id.t_done, View.GONE);
        v.setViewVisibility(R.id.t_bell, View.GONE);
        v.setTextViewText(R.id.t_title, e.optString("t"));
        StringBuilder sub = new StringBuilder();
        if (e.optInt("no") > 0) sub.append("#").append(e.optInt("no"));
        if (!e.optString("w").isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append(e.optString("w"));
        if (!e.optString("l").isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append("📍 ").append(e.optString("l"));
        v.setTextViewText(R.id.t_sub, sub.toString());
        v.setInt(R.id.t_stripe, "setBackgroundResource", fault && open ? R.drawable.stripe_red : open ? R.drawable.stripe_orange : R.drawable.stripe_green);
        String tag = fault && open ? "תקלה" : e.optString("st");
        int bg = fault && open ? R.drawable.tag_red : open ? R.drawable.tag_blue : R.drawable.tag_green;
        v.setTextViewText(R.id.t_tag, tag);
        v.setInt(R.id.t_tag, "setBackgroundResource", bg);
        v.setTextColor(R.id.t_tag, 0xFFFFFFFF);
        v.setViewVisibility(R.id.t_tag, tag.isEmpty() ? View.GONE : View.VISIBLE);
        v.setOnClickFillInIntent(R.id.t_card, new Intent().setData(Uri.parse("ogglog://open?event=" + Uri.encode(e.optString("id")))));
        return v;
    }

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) { return new Factory(getApplicationContext()); }

    static class Factory implements RemoteViewsFactory {
        private final Context ctx;
        private final List<JSONObject> rows = new ArrayList<>();
        Factory(Context ctx) { this.ctx = ctx; }

        @Override public void onCreate() {}
        @Override public void onDestroy() { rows.clear(); }

        @Override
        public void onDataSetChanged() {
            rows.clear();
            JSONObject ev = WidgetData.load(ctx).optJSONObject("events");
            JSONArray all = ev != null ? ev.optJSONArray("list") : null;
            String f = EventsWidget.filter(ctx);
            if (all != null) for (int i = 0; i < all.length(); i++) { JSONObject e = all.optJSONObject(i); if (e != null && keep(e, f)) rows.add(e); }
        }

        @Override public int getCount() { return rows.size(); }

        @Override
        public RemoteViews getViewAt(int pos) {
            if (pos >= rows.size()) return new RemoteViews(ctx.getPackageName(), R.layout.widget_task_item);
            return card(ctx, rows.get(pos));
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
