package io.github.ohadavraham85.ogglog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** "לוח שנה": my tasks by due date and the log's events by their date — a month grid (framed days with the titles in small coloured
 *  strips; a tap opens that day), a week (a band per day, then its cards) or a day. ☑ משימות / 📋 אירועים choose what is shown;
 *  ‹ › move by a month / week / day, "היום" comes back, ⟳ refreshes, ＋ a new task; a card opens its task or event. */
public class CalendarWidget extends AppWidgetProvider {
    static final String ACTION = "io.github.ohadavraham85.ogglog.CAL";
    static final String[] MONTHS = {"ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני", "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר"};
    static final String[] DAYS = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};
    private static final int[] CELLS = {R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6, R.id.c7, R.id.c8, R.id.c9, R.id.c10, R.id.c11, R.id.c12, R.id.c13, R.id.c14, R.id.c15, R.id.c16, R.id.c17, R.id.c18, R.id.c19, R.id.c20, R.id.c21, R.id.c22, R.id.c23, R.id.c24, R.id.c25, R.id.c26, R.id.c27, R.id.c28, R.id.c29, R.id.c30, R.id.c31, R.id.c32, R.id.c33, R.id.c34, R.id.c35, R.id.c36, R.id.c37, R.id.c38, R.id.c39, R.id.c40, R.id.c41};
    private static final int[] ROWS = {R.id.r0, R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5};
    private static final String[] MODES = {"month", "week", "day"};
    private static final int[] MODE_CHIPS = {R.id.m_month, R.id.m_week, R.id.m_day};

    static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences("ogg_widgets", Context.MODE_PRIVATE); }
    static String mode(Context ctx) { return prefs(ctx).getString("cal_mode", "month"); }
    static boolean showTasks(Context ctx) { return prefs(ctx).getBoolean("cal_tasks", true); }
    static boolean showEvents(Context ctx) { return prefs(ctx).getBoolean("cal_events", true); }
    static Calendar sel(Context ctx) { String k = prefs(ctx).getString("cal_date", ""); return k.isEmpty() ? today() : parse(k); }

    static Calendar today() {
        Calendar n = Calendar.getInstance(), d = Calendar.getInstance();
        d.clear(); d.set(n.get(Calendar.YEAR), n.get(Calendar.MONTH), n.get(Calendar.DAY_OF_MONTH));
        return d;
    }
    static Calendar parse(String k) {
        try { Calendar c = Calendar.getInstance(); c.clear(); c.set(Integer.parseInt(k.substring(0, 4)), Integer.parseInt(k.substring(5, 7)) - 1, Integer.parseInt(k.substring(8, 10))); return c; }
        catch (Exception e) { return today(); }
    }
    static String key(Calendar c) { return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)); }
    static String dm(Calendar c) { return String.format(Locale.US, "%02d/%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1); }
    /** the Sunday that starts c's week */
    static Calendar weekStart(Calendar c) { Calendar s = (Calendar) c.clone(); s.add(Calendar.DAY_OF_MONTH, -(s.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY)); return s; }

    /** what is shown by date ("yyyy-mm-dd" → items): my tasks by due date ("cal") and events by their date ("calEv", marked "ev"),
     *  each as chosen by the ☑ / 📋 chips; in a day, events first (by time), then open tasks, then completed ones */
    static Map<String, List<JSONObject>> byDay(Context ctx) {
        Map<String, List<JSONObject>> m = new HashMap<>();
        JSONObject d = WidgetData.load(ctx);
        if (showEvents(ctx)) add(m, d.optJSONArray("calEv"), true);
        if (showTasks(ctx)) add(m, d.optJSONArray("cal"), false);
        for (List<JSONObject> l : m.values()) {
            List<JSONObject> o = new ArrayList<>();
            for (JSONObject t : l) if (t.optBoolean("ev")) o.add(t);
            for (JSONObject t : l) if (!t.optBoolean("ev") && !t.optBoolean("x")) o.add(t);
            for (JSONObject t : l) if (!t.optBoolean("ev") && t.optBoolean("x")) o.add(t);
            l.clear(); l.addAll(o);
        }
        return m;
    }
    private static void add(Map<String, List<JSONObject>> m, JSONArray a, boolean ev) {
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i); if (t == null) continue;
            String k = t.optString("dd"); if (k.length() < 10) continue;
            if (ev) try { t.put("ev", true); } catch (Exception ignored) {}
            String end = k.substring(0, 10), ds = t.optString("ds");
            // an open task sits on every day from its start (the day it was opened, unless set) to its due date — as in the app's calendar;
            // a completed task and an event: their own day
            if (!ev && !t.optBoolean("x") && ds.length() >= 10 && ds.substring(0, 10).compareTo(end) < 0) {
                Calendar c = parse(ds.substring(0, 10)), lim = today(); lim.add(Calendar.DAY_OF_MONTH, -70);
                if (c.before(lim)) c = lim;
                for (int n = 0; n < 400; n++, c.add(Calendar.DAY_OF_MONTH, 1)) {
                    String d = key(c); put(m, d, t); if (d.compareTo(end) >= 0) break;
                }
            } else put(m, end, t);
        }
    }

    private static void put(Map<String, List<JSONObject>> m, String d, JSONObject t) {
        List<JSONObject> l = m.get(d); if (l == null) { l = new ArrayList<>(); m.put(d, l); }
        l.add(t);
    }

    /** an item's strip in a month cell: its colours (background, text) */
    private static int[] colors(JSONObject t) {
        if (t.optBoolean("ev")) return t.optBoolean("f") && t.optBoolean("o") ? new int[]{0xFFFBD9D6, 0xFFA11919} : t.optBoolean("o") ? new int[]{0xFFFFE7C7, 0xFF8A4B00} : new int[]{0xFFE6EAEE, 0xFF4A5A66};
        if (t.optBoolean("x")) return new int[]{0xFFDCF2E1, 0xFF1E6B32};
        return "late".equals(t.optString("k")) ? new int[]{0xFFFBD9D6, 0xFFA11919} : new int[]{0xFFD7EEF1, 0xFF0B5560};
    }

    private static PendingIntent op(Context ctx, String op, String d, int code) {
        Intent i = new Intent(ctx, CalendarWidget.class).setAction(ACTION).putExtra("op", op);
        if (d != null) i.putExtra("d", d);
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION.equals(intent.getAction())) {
            String o = intent.getStringExtra("op"), md = mode(ctx);
            Calendar c = sel(ctx);
            SharedPreferences.Editor e = prefs(ctx).edit();
            if ("month".equals(o) || "week".equals(o) || "day".equals(o)) e.putString("cal_mode", o);
            else if ("tasks".equals(o)) { boolean on = !showTasks(ctx); e.putBoolean("cal_tasks", on); if (!on && !showEvents(ctx)) e.putBoolean("cal_events", true); }
            else if ("events".equals(o)) { boolean on = !showEvents(ctx); e.putBoolean("cal_events", on); if (!on && !showTasks(ctx)) e.putBoolean("cal_tasks", true); }
            else if ("today".equals(o)) e.putString("cal_date", key(today()));
            else if ("pick".equals(o) && intent.getStringExtra("d") != null) { e.putString("cal_date", intent.getStringExtra("d")); e.putString("cal_mode", "day"); }
            else if ("prev".equals(o) || "next".equals(o)) {
                int s = "next".equals(o) ? 1 : -1;
                if ("month".equals(md)) { c.set(Calendar.DAY_OF_MONTH, 1); c.add(Calendar.MONTH, s); }
                else c.add(Calendar.DAY_OF_MONTH, "week".equals(md) ? 7 * s : s);
                e.putString("cal_date", key(c));
            }
            e.apply();
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            onUpdate(ctx, m, m.getAppWidgetIds(new ComponentName(ctx, CalendarWidget.class)));
            return;
        }
        super.onReceive(ctx, intent);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager m, int id, android.os.Bundle o) { onUpdate(ctx, m, new int[]{id}); }   // resized: fit the titles again

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        WidgetRefresh.schedule(ctx);
        String md = mode(ctx);
        boolean st = showTasks(ctx), se = showEvents(ctx);
        Calendar sel = sel(ctx), today = today();
        Map<String, List<JSONObject>> map = byDay(ctx);
        String at = WidgetData.load(ctx).optString("at");
        for (int id : ids) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_cal);
            for (int i = 0; i < MODES.length; i++) {
                boolean on = MODES[i].equals(md);
                v.setInt(MODE_CHIPS[i], "setBackgroundResource", on ? R.drawable.chip_on : R.drawable.chip_off);
                v.setTextColor(MODE_CHIPS[i], on ? 0xFFFFFFFF : 0xFF0D5C63);
                v.setOnClickPendingIntent(MODE_CHIPS[i], op(ctx, MODES[i], null, 710 + i));
            }
            int[][] shows = {{R.id.s_tasks, st ? 1 : 0}, {R.id.s_events, se ? 1 : 0}};
            for (int i = 0; i < shows.length; i++) {
                boolean on = shows[i][1] == 1;
                v.setInt(shows[i][0], "setBackgroundResource", on ? (i == 0 ? R.drawable.chip_on : R.drawable.chip_orange_on) : R.drawable.chip_off);
                v.setTextColor(shows[i][0], on ? 0xFFFFFFFF : 0xFF6A7F8C);
                v.setOnClickPendingIntent(shows[i][0], op(ctx, i == 0 ? "tasks" : "events", null, 720 + i));
            }
            v.setTextViewText(R.id.title, st && se ? "לוח שנה" : st ? "לוח משימות" : "לוח אירועים");
            v.setOnClickPendingIntent(R.id.prev, op(ctx, "prev", null, 701));
            v.setOnClickPendingIntent(R.id.next, op(ctx, "next", null, 702));
            v.setOnClickPendingIntent(R.id.today, op(ctx, "today", null, 703));
            v.setOnClickPendingIntent(R.id.add, WidgetData.open(ctx, "new=task", 72));
            v.setOnClickPendingIntent(R.id.title, WidgetData.open(ctx, "view=Tasks&mine=1", 71));
            v.setViewVisibility(R.id.empty, View.GONE);
            if ("month".equals(md)) {
                v.setViewVisibility(R.id.month, View.VISIBLE);
                v.setViewVisibility(R.id.list, View.GONE);
                v.setTextViewText(R.id.sub, MONTHS[sel.get(Calendar.MONTH)] + " " + sel.get(Calendar.YEAR) + (at.isEmpty() ? "" : " · " + at));
                Calendar first = (Calendar) sel.clone(); first.set(Calendar.DAY_OF_MONTH, 1);
                Calendar d = weekStart(first);
                int lead = first.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY, rows = (lead + first.getActualMaximum(Calendar.DAY_OF_MONTH) + 6) / 7;
                for (int r = 0; r < ROWS.length; r++) v.setViewVisibility(ROWS[r], r < rows ? View.VISIBLE : View.GONE);
                String selK = key(sel), todayK = key(today);
                // how much fits in a day: characters per title from the widget's width, lines from its height
                android.os.Bundle opt = m.getAppWidgetOptions(id);
                int wdp = opt != null ? opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) : 300, hdp = opt != null ? opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 330) : 330;
                int chars = Math.max(4, Math.min(14, (wdp / 7 - 5) / 5)), lines = Math.max(1, Math.min(4, ((hdp - 125) / rows - 20) / 12));
                for (int i = 0; i < CELLS.length; i++, d.add(Calendar.DAY_OF_MONTH, 1)) {
                    String k = key(d);
                    boolean inMonth = d.get(Calendar.MONTH) == first.get(Calendar.MONTH), isSel = k.equals(selK), isToday = k.equals(todayK), sat = d.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY;
                    List<JSONObject> l = map.get(k);
                    SpannableStringBuilder s = new SpannableStringBuilder(String.valueOf(d.get(Calendar.DAY_OF_MONTH)));
                    s.setSpan(new StyleSpan(Typeface.BOLD), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    if (isToday) s.setSpan(new ForegroundColorSpan(0xFF0E7C86), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    int n = l != null ? l.size() : 0, shown = n > lines ? lines - 1 : n;
                    for (int j = 0; j < shown; j++) {
                        JSONObject t = l.get(j);
                        String title = (t.optBoolean("x") ? "✓" : "") + t.optString("t").trim();
                        if (title.length() > chars) title = title.substring(0, chars - 1) + "…";
                        int[] c = colors(t);
                        s.append("\n");
                        int a0 = s.length();
                        s.append(" ").append(title).append(" ");
                        s.setSpan(new android.text.style.BackgroundColorSpan(inMonth ? c[0] : 0xFFEDF1F4), a0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        s.setSpan(new ForegroundColorSpan(inMonth ? c[1] : 0xFF9AA8B2), a0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        s.setSpan(new RelativeSizeSpan(0.66f), a0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    if (n > shown) {
                        s.append("\n");
                        int a0 = s.length();
                        s.append("+").append(String.valueOf(n - shown));
                        s.setSpan(new ForegroundColorSpan(0xFF5B7080), a0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        s.setSpan(new RelativeSizeSpan(0.7f), a0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        s.setSpan(new StyleSpan(Typeface.BOLD), a0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    v.setTextViewText(CELLS[i], s);
                    v.setTextColor(CELLS[i], inMonth ? (sat ? 0xFF5B7080 : 0xFF14212B) : 0xFFB0BEC5);
                    v.setInt(CELLS[i], "setBackgroundResource", isToday ? R.drawable.cal_today : isSel ? R.drawable.cal_sel : !inMonth ? R.drawable.cal_cell_out : sat ? R.drawable.cal_cell_we : R.drawable.cal_cell);
                    v.setOnClickPendingIntent(CELLS[i], op(ctx, "pick", k, 800 + i));
                }
            } else {
                v.setViewVisibility(R.id.month, View.GONE);
                v.setViewVisibility(R.id.list, View.VISIBLE);
                String sub;
                if ("week".equals(md)) {
                    Calendar a = weekStart(sel), b = (Calendar) a.clone(); b.add(Calendar.DAY_OF_MONTH, 6);
                    sub = a.get(Calendar.MONTH) == b.get(Calendar.MONTH)
                        ? a.get(Calendar.DAY_OF_MONTH) + "–" + b.get(Calendar.DAY_OF_MONTH) + " ב" + MONTHS[a.get(Calendar.MONTH)]
                        : dm(a) + " – " + dm(b);
                } else {
                    sub = "יום " + DAYS[sel.get(Calendar.DAY_OF_WEEK) - 1] + ", " + sel.get(Calendar.DAY_OF_MONTH) + " ב" + MONTHS[sel.get(Calendar.MONTH)]
                        + (key(sel).equals(key(today)) ? " · היום" : "");
                }
                v.setTextViewText(R.id.sub, sub);
                Intent svc = new Intent(ctx, CalendarService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
                v.setRemoteAdapter(R.id.list, svc);
                // the template has no data: each card fills in its own ogglog:// link
                Intent tpl = new Intent(Intent.ACTION_VIEW).setClass(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                v.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(ctx, 730, tpl, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
            m.updateAppWidget(id, v);
        }
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }
}
