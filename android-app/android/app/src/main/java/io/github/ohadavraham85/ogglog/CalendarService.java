package io.github.ohadavraham85.ogglog;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/** The calendar widget's week and day: a line per day (its name, date and how many tasks), then that day's task cards. */
public class CalendarService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) { return new Factory(getApplicationContext()); }

    static class Factory implements RemoteViewsFactory {
        private final Context ctx;
        /** a row is a task, or a day line: {"h":true, "label", "note", "today"} */
        private final List<JSONObject> rows = new ArrayList<>();
        Factory(Context ctx) { this.ctx = ctx; }

        @Override public void onCreate() {}
        @Override public void onDestroy() { rows.clear(); }

        private void day(Calendar c, Map<String, List<JSONObject>> map, boolean line, String todayK) {
            String k = CalendarWidget.key(c);
            List<JSONObject> l = map.get(k);
            int open = 0, done = 0;
            if (l != null) for (JSONObject t : l) { if (t.optBoolean("x")) done++; else open++; }
            if (line || l == null || l.isEmpty()) {
                try {
                    JSONObject h = new JSONObject().put("h", true).put("today", k.equals(todayK));
                    if (line) h.put("label", (k.equals(todayK) ? "היום · " : "") + "יום " + CalendarWidget.DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + CalendarWidget.dm(c))
                              .put("note", open + done == 0 ? "אין משימות" : (open > 0 ? open + " פתוחות" : "") + (open > 0 && done > 0 ? " · " : "") + (done > 0 ? done + " הושלמו" : ""));
                    else h.put("label", "אין משימות ביום הזה ✓").put("note", "");
                    rows.add(h);
                } catch (Exception ignored) {}
            }
            if (l != null) { for (JSONObject t : l) if (!t.optBoolean("x")) rows.add(t); for (JSONObject t : l) if (t.optBoolean("x")) rows.add(t); }
        }

        @Override
        public void onDataSetChanged() {
            rows.clear();
            String md = CalendarWidget.mode(ctx);
            Calendar sel = CalendarWidget.sel(ctx);
            Map<String, List<JSONObject>> map = CalendarWidget.byDay(ctx);
            String todayK = CalendarWidget.key(CalendarWidget.today());
            if ("week".equals(md)) {
                Calendar c = CalendarWidget.weekStart(sel);
                for (int i = 0; i < 7; i++, c.add(Calendar.DAY_OF_MONTH, 1)) day(c, map, true, todayK);
            } else day(sel, map, false, todayK);
        }

        @Override public int getCount() { return rows.size(); }

        @Override
        public RemoteViews getViewAt(int pos) {
            if (pos >= rows.size()) return new RemoteViews(ctx.getPackageName(), R.layout.widget_cal_head);
            JSONObject r = rows.get(pos);
            if (!r.optBoolean("h")) return TasksService.card(ctx, r);
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_cal_head);
            v.setTextViewText(R.id.h_day, r.optString("label"));
            v.setTextColor(R.id.h_day, r.optBoolean("today") ? 0xFF0E7C86 : 0xFF0D3B66);
            v.setTextViewText(R.id.h_note, r.optString("note"));
            return v;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
