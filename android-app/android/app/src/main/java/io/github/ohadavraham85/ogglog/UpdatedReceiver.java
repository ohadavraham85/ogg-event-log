package io.github.ohadavraham85.ogglog;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After the app is updated, redraws the widgets at once with the new layouts (not only when the app is next opened). */
public class UpdatedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) { WidgetData.refreshAll(ctx); WidgetRefresh.schedule(ctx); WidgetRefresh.now(ctx); }
    }
}
