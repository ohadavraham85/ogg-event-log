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

/** The rows of the tasks widget's list: one card per task, coloured by when it is due. */
public class TasksService extends RemoteViewsService {
    /** which tasks a filter keeps: today = due today or late; late; urgent = דחופה/גבוהה; all = every open task of mine */
    static boolean keep(JSONObject t, String f) {
        String k = t.optString("k"), p = t.optString("p");
        switch (f) {
            case "today": return "today".equals(k) || "late".equals(k);
            case "late": return "late".equals(k);
            case "urgent": return "דחופה".equals(p) || "גבוהה".equals(p);
            default: return true;
        }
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
            JSONArray all = WidgetData.load(ctx).optJSONArray("tasks");
            String f = TasksWidget.filter(ctx);
            if (all != null) for (int i = 0; i < all.length(); i++) { JSONObject t = all.optJSONObject(i); if (t != null && keep(t, f)) rows.add(t); }
        }

        @Override public int getCount() { return rows.size(); }

        @Override
        public RemoteViews getViewAt(int pos) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_task_item);
            if (pos >= rows.size()) return v;
            JSONObject t = rows.get(pos);
            String k = t.optString("k"), p = t.optString("p"), id = t.optString("id");
            v.setTextViewText(R.id.t_title, t.optString("t"));
            StringBuilder sub = new StringBuilder();
            if (t.optInt("no") > 0) sub.append("#").append(t.optInt("no"));
            if (!t.optString("d").isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append("יעד ").append(t.optString("d"));
            if (!t.optString("w").isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append(t.optString("w"));
            v.setTextViewText(R.id.t_sub, sub.toString());
            // the stripe and the tag: late red, today green, later orange, no date blue; urgent shows on the tag
            int stripe = "late".equals(k) ? R.drawable.stripe_red : "today".equals(k) ? R.drawable.stripe_green : "soon".equals(k) ? R.drawable.stripe_orange : R.drawable.stripe_blue;
            v.setInt(R.id.t_stripe, "setBackgroundResource", stripe);
            String tag = "דחופה".equals(p) ? "דחופה" : "late".equals(k) ? "באיחור" : "today".equals(k) ? "היום" : t.optString("s");
            int tagBg = "דחופה".equals(p) || "late".equals(k) ? R.drawable.tag_red : "today".equals(k) ? R.drawable.tag_green : "בטיפול".equals(tag) ? R.drawable.tag_blue : R.drawable.tag_gray;
            v.setTextViewText(R.id.t_tag, tag);
            v.setInt(R.id.t_tag, "setBackgroundResource", tagBg);
            v.setTextColor(R.id.t_tag, tagBg == R.drawable.tag_gray ? 0xFF3A4A55 : 0xFFFFFFFF);
            v.setTextViewText(R.id.t_bell, t.optBoolean("r") ? "🔔" : "🔕");
            v.setViewVisibility(R.id.t_tag, tag.isEmpty() ? View.GONE : View.VISIBLE);
            // each part of the card fills in its own link
            v.setOnClickFillInIntent(R.id.t_card, new Intent().setData(Uri.parse("ogglog://open?task=" + Uri.encode(id))));
            v.setOnClickFillInIntent(R.id.t_done, new Intent().setData(Uri.parse("ogglog://open?done=" + Uri.encode(id))));
            v.setOnClickFillInIntent(R.id.t_bell, new Intent().setData(Uri.parse("ogglog://open?bell=" + Uri.encode(id))));
            return v;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
