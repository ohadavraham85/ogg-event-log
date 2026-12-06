package io.github.ohadavraham85.ogglog;

import android.content.Intent;
import android.net.Uri;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** The web app's door to the phone: the widgets' summary, links that open outside the app (a new APK), and what the app can do. */
@CapacitorPlugin(name = "Widgets")
public class WidgetsPlugin extends Plugin {
    @PluginMethod
    public void update(PluginCall call) {
        String json = call.getString("json", "{}");
        WidgetData.save(getContext(), json);
        WidgetData.refreshAll(getContext());
        call.resolve(new JSObject());
    }

    /** Opens a link in the phone's browser — the new APK downloads and installs from there. */
    @PluginMethod
    public void openExternal(PluginCall call) {
        String url = call.getString("url", "");
        if (!url.startsWith("https://")) { call.reject("https only"); return; }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve(new JSObject());
    }

    /** push: whether the phone's notifications are set up in this build (google-services.json was there when it was built). */
    @PluginMethod
    public void info(PluginCall call) {
        boolean push;
        // by name: the Firebase library comes with the notifications plugin, not with this app
        try { Class.forName("com.google.firebase.FirebaseApp").getMethod("getInstance").invoke(null); push = true; } catch (Throwable e) { push = false; }
        JSObject r = new JSObject();
        r.put("push", push);
        call.resolve(r);
    }
}
