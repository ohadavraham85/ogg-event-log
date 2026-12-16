package io.github.ohadavraham85.ogglog;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.Scanner;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Keeps the widgets fresh without opening the app: every 15 minutes (the shortest Android allows),
 *  the site is loaded in a hidden WebView (same sign-in and storage as the app). It waits for the cloud, sends the widgets their
 *  data through "OggWidgets" (the page's stand-in for the app's Widgets plugin) and is closed — at most a minute. */
public class WidgetRefresh extends Worker {
    public WidgetRefresh(@NonNull Context ctx, @NonNull WorkerParameters p) { super(ctx, p); }

    private static Constraints online() { return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(); }

    /** the regular refresh (kept if already scheduled) */
    static void schedule(Context ctx) {
        PeriodicWorkRequest r = new PeriodicWorkRequest.Builder(WidgetRefresh.class, 15, TimeUnit.MINUTES).setConstraints(online()).build();
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("ogg-widgets", ExistingPeriodicWorkPolicy.KEEP, r);
    }

    /** refresh now (after the app is updated) */
    static void now(Context ctx) {
        OneTimeWorkRequest r = new OneTimeWorkRequest.Builder(WidgetRefresh.class).setConstraints(online()).build();
        WorkManager.getInstance(ctx).enqueueUniqueWork("ogg-widgets-now", ExistingWorkPolicy.REPLACE, r);
    }

    private static boolean anyWidget(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        Class<?>[] all = {TasksWidget.class, UnitsWidget.class, EventsWidget.class, CalendarWidget.class};
        for (Class<?> c : all) if (m.getAppWidgetIds(new ComponentName(ctx, c)).length > 0) return true;
        return false;
    }

    /** the site the app shows (server.url in its Capacitor config) */
    private static String siteUrl(Context ctx) {
        try (InputStream in = ctx.getAssets().open("capacitor.config.json"); Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            String u = new JSONObject(s.hasNext() ? s.next() : "{}").optJSONObject("server").optString("url", "");
            return u.startsWith("https://") ? u : null;
        } catch (Exception e) { return null; }
    }

    @NonNull
    @Override
    public Result doWork() {
        final Context ctx = getApplicationContext();
        if (!anyWidget(ctx)) return Result.success();
        final String url = siteUrl(ctx);
        if (url == null) return Result.success();
        final CountDownLatch done = new CountDownLatch(1);
        final Handler main = new Handler(Looper.getMainLooper());
        final WebView[] view = new WebView[1];
        main.post(() -> {
            try {
                WebView v = new WebView(ctx);
                view[0] = v;
                WebSettings s = v.getSettings();
                s.setJavaScriptEnabled(true);
                s.setDomStorageEnabled(true);
                s.setDatabaseEnabled(true);
                v.addJavascriptInterface(new Object() {
                    @JavascriptInterface public void update(String json) { WidgetData.save(ctx, json); WidgetData.refreshAll(ctx); }
                    @JavascriptInterface public void done() { done.countDown(); }
                }, "OggWidgets");
                v.setWebViewClient(new WebViewClient());
                v.loadUrl(url + (url.contains("?") ? "&" : "?") + "widget=1");
            } catch (Exception e) { done.countDown(); }
        });
        try { done.await(70, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        main.post(() -> { if (view[0] != null) { view[0].stopLoading(); view[0].destroy(); } });
        return Result.success();
    }
}
