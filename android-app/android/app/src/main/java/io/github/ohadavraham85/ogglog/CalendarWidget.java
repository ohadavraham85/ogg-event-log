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

/** "לוח משימות": my tasks by due date — a month grid (a tap on a day opens that day), a week (each day and its tasks) or a day.
 *  ‹ › move by a month / week / day, "היום" comes back, ＋ a new task; a task card opens it, ○ completes it, 🔔 sets a reminder. */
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

    /** my tasks by due date ("yyyy-mm-dd" → tasks), from the data the app sends */
    static Map<String, List<JSONObject>> byDay(Context ctx) {
        Map<String, List<JSONObject>> m = new HashMap<>();
        JSONArray a = WidgetData.load(ctx).optJSONArray("cal");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i); if (t == null) continue;
            String k = t.optString("dd"); if (k.length() < 10) continue;
            List<JSONObject> l = m.get(k.substring(0, 10)); if (l == null) { l = new ArrayList<>(); m.put(k.substring(0, 10), l); }
            l.add(t);
        }
        return m;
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
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        String md = mode(ctx);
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
                for (int i = 0; i < CELLS.length; i++, d.add(Calendar.DAY_OF_MONTH, 1)) {
                    String k = key(d);
                    boolean inMonth = d.get(Calendar.MONTH) == first.get(Calendar.MONTH), isSel = k.equals(selK), isToday = k.equals(todayK);
                    int open = 0, done = 0; boolean late = false;
                    List<JSONObject> l = map.get(k);
                    if (l != null) for (JSONObject t : l) { if (t.optBoolean("x")) done++; else { open++; if ("late".equals(t.optString("k"))) late = true; } }
                    SpannableStringBuilder s = new SpannableStringBuilder(String.valueOf(d.get(Calendar.DAY_OF_MONTH)));
                    s.setSpan(new StyleSpan(isToday || isSel ? Typeface.BOLD : Typeface.NORMAL), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    String mark = open > 0 ? "● " + open : done > 0 ? "✓" : "";
                    if (!mark.isEmpty()) {
                        int st = s.length() + 1;
                        s.append("\n").append(mark);
                        int col = isSel ? 0xFFFFFFFF : open > 0 ? (late ? 0xFFC62828 : 0xFF0E7C86) : 0xFF2FA84A;
                        s.setSpan(new ForegroundColorSpan(col), st, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        s.setSpan(new RelativeSizeSpan(0.8f), st, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        s.setSpan(new StyleSpan(Typeface.BOLD), st, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    v.setTextViewText(CELLS[i], s);
                    v.setTextColor(CELLS[i], isSel ? 0xFFFFFFFF : inMonth ? 0xFF14212B : 0xFFB0BEC5);
                    v.setInt(CELLS[i], "setBackgroundResource", isSel ? R.drawable.cal_sel : isToday ? R.drawable.cal_today : R.drawable.cal_cell);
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
