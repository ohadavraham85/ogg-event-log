package io.github.ohadavraham85.ogglog;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** The units board: a header with the total working and the faults, then a card per group (up to four) — its name, how many work
 *  out of how many with a bar, and the units that are down. A tap opens the control screen. */
public class UnitsWidget extends AppWidgetProvider {
    private static final int[][] ROWS = {
        {R.id.g1, R.id.g1_name, R.id.g1_num, R.id.g1_bar, R.id.g1_note},
        {R.id.g2, R.id.g2_name, R.id.g2_num, R.id.g2_bar, R.id.g2_note},
        {R.id.g3, R.id.g3_name, R.id.g3_num, R.id.g3_bar, R.id.g3_note},
        {R.id.g4, R.id.g4_name, R.id.g4_num, R.id.g4_bar, R.id.g4_note}};

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        WidgetRefresh.schedule(ctx);
        JSONObject d = WidgetData.load(ctx), u = d.optJSONObject("units");
        JSONArray gs = u != null ? u.optJSONArray("groups") : null;
        String title = u != null && !u.optString("title").isEmpty() ? u.optString("title") : "סטטוס יחידות";
        int ok = 0, total = 0, down = 0;
        if (gs != null) for (int i = 0; i < gs.length(); i++) { JSONObject g = gs.optJSONObject(i); if (g == null) continue; ok += g.optInt("ok"); total += g.optInt("total"); down += g.optInt("down"); }
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_units);
            v.setTextViewText(R.id.title, title);
            v.setTextViewText(R.id.sub, total > 0 ? ok + "/" + total + " בעבודה" + (d.has("at") ? " · " + d.optString("at") : "") : "עוד לא הוגדרו יחידות");
            v.setTextViewText(R.id.alarm, down > 0 ? "⚠ " + down : "✓");
            v.setInt(R.id.alarm, "setBackgroundResource", down > 0 ? R.drawable.widget_chip_red : R.drawable.widget_chip_green);
            for (int i = 0; i < ROWS.length; i++) {
                JSONObject g = gs != null ? gs.optJSONObject(i) : null;
                if (g == null) { v.setViewVisibility(ROWS[i][0], View.GONE); continue; }
                v.setViewVisibility(ROWS[i][0], View.VISIBLE);
                v.setTextViewText(ROWS[i][1], g.optString("g"));
                v.setTextViewText(ROWS[i][2], g.optInt("ok") + "/" + g.optInt("total"));
                v.setTextColor(ROWS[i][2], g.optInt("down") > 0 ? 0xFFC62828 : 0xFF17752F);
                v.setProgressBar(ROWS[i][3], Math.max(1, g.optInt("total")), g.optInt("ok"), false);
                StringBuilder note = new StringBuilder();
                JSONArray dl = g.optJSONArray("downList");
                if (dl != null && dl.length() > 0) { note.append("⚠ "); for (int j = 0; j < dl.length(); j++) note.append(j > 0 ? ", " : "").append(dl.optString(j)); }
                else note.append("✓ הכל בעבודה");
                if (g.optInt("issue") > 0) note.append(" · בעיה אחרת ").append(g.optInt("issue"));
                if (g.optInt("man") > 0) note.append(" · ידני ").append(g.optInt("man"));
                if (g.optInt("stop") > 0) note.append(" · מושבת ").append(g.optInt("stop"));
                v.setTextViewText(ROWS[i][4], note.toString());
                v.setTextColor(ROWS[i][4], dl != null && dl.length() > 0 ? 0xFFB71C1C : 0xFF3A5A66);
            }
            v.setOnClickPendingIntent(R.id.root, WidgetData.open(ctx, "units=1", 20));
            v.setOnClickPendingIntent(R.id.refresh, WidgetData.refresh(ctx, 21));
            m.updateAppWidget(id, v);
        }
    }
}
