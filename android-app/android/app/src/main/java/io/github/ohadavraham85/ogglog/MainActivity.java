package io.github.ohadavraham85.ogglog;

import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(WidgetsPlugin.class);   // the widgets' data, written by the web app
        super.onCreate(savedInstanceState);
        WidgetRefresh.schedule(this);          // the widgets refresh by themselves every 15 minutes
    }
}
