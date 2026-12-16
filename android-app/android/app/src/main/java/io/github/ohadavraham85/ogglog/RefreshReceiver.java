package io.github.ohadavraham85.ogglog;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** ⟳ on a widget: refresh in the background, without opening the app */
public class RefreshReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        WidgetRefresh.now(ctx);
        Toast.makeText(ctx, "⟳ מרענן את הווידג'טים…", Toast.LENGTH_SHORT).show();
    }
}
