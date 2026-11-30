package com.microsoft.xal.browser;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import com.microsoft.xal.logging.XalLogger;

/**
 * Receives ms-xal-*://auth redirects from the system browser / Custom Tabs
 * and forwards them to BrowserLaunchActivity.
 */
public class IntentHandler extends Activity {
    private final XalLogger m_logger = new XalLogger("IntentHandler");

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Uri data = getIntent() != null ? getIntent().getData() : null;
        m_logger.Important("onCreate() New intent received: " + data);
        m_logger.Flush();

        Intent intent = new Intent(this, BrowserLaunchActivity.class);
        if (data != null) {
            intent.setData(data);
        }
        // Reuse existing BrowserLaunchActivity instance if still alive.
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}
