package io.github.ohadavraham85.ogglog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import org.json.JSONObject;

/** Where the widgets' data is kept, and the links a tap on a widget opens ("ogglog://open?…" → the app shows that screen). */
final class WidgetData {
    private static final String PREFS = "ogg_widgets", KEY = "json";

    static void save(Context ctx, String json) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json).apply();
    }

    static JSONObject load(Context ctx) {
        try { return new JSONObject(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    /** A tap that opens the app at query (e.g. "view=Tasks&mine=1"); code keeps each link its own. */
    static PendingIntent open(Context ctx, String query, int code) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("ogglog://open?" + query), ctx, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** ⟳: a background refresh (WidgetRefresh) — the app is not opened */
    static PendingIntent refresh(Context ctx, int code) {
        Intent i = new Intent(ctx, RefreshReceiver.class);
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void refreshAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        Class<?>[] all = {TasksWidget.class, UnitsWidget.class, QuickWidget.class, EventsWidget.class, CalendarWidget.class};
        for (Class<?> c : all) {
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, c));
            if (ids.length == 0) continue;
            Intent u = new Intent(ctx, c).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            ctx.sendBroadcast(u);
        }
    }
}
