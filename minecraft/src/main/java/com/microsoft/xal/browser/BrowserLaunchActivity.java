package com.microsoft.xal.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

import androidx.browser.customtabs.CustomTabsIntent;

import com.microsoft.xal.logging.XalLogger;

/**
 * XAL browser activity. Fixed for MIUI/process-death:
 * - Persist operation id while Custom Tabs is open
 * - Complete auth when redirect URI arrives via IntentHandler
 * - onNewIntent processes success immediately
 */
public class BrowserLaunchActivity extends Activity {

    private static final String PREFS = "xal_browser_state";
    private static final String PREF_OP_ID = "operation_id";
    private static final String PREF_IN_PROGRESS = "custom_tabs_in_progress";
    private static final String PREF_SHARED = "shared_browser_used";
    private static final String PREF_BROWSER_INFO = "browser_info";

    private static final String BROWSER_INFO_STATE_KEY = "BROWSER_INFO_STATE";
    private static final String CUSTOM_TABS_IN_PROGRESS_STATE_KEY = "CUSTOM_TABS_IN_PROGRESS_STATE";
    public static final String END_URL = "END_URL";
    public static final String IN_PROC_BROWSER = "IN_PROC_BROWSER";
    public static final String OPERATION_ID = "OPERATION_ID";
    private static final String OPERATION_ID_STATE_KEY = "OPERATION_ID_STATE";
    public static final String REQUEST_HEADER_KEYS = "REQUEST_HEADER_KEYS";
    public static final String REQUEST_HEADER_VALUES = "REQUEST_HEADER_VALUES";
    public static final int RESULT_FAILED = 8052;
    private static final String SHARED_BROWSER_USED_STATE_KEY = "SHARED_BROWSER_USED_STATE";
    public static final String SHOW_TYPE = "SHOW_TYPE";
    public static final String START_URL = "START_URL";
    public static final int WEB_KIT_WEB_VIEW_REQUEST = 8053;

    // Survive activity recreation while Custom Tabs is in foreground.
    private static long sPendingOperationId = 0L;
    private static boolean sCustomTabsInProgress = false;
    private static boolean sSharedBrowserUsed = false;
    private static String sBrowserInfo = null;

    private final XalLogger mLogger = new XalLogger("BrowserLaunchActivity");
    private BrowserLaunchParameters mLaunchParameters = null;
    private long mOperationId = 0;
    private boolean mCustomTabsInProgress = false;
    private boolean mSharedBrowserUsed = false;
    private String mBrowserInfo = null;

    private enum WebResult {
        SUCCESS, FAIL, CANCEL
    }

    private static native void checkIsLoaded();
    private static native void urlOperationCanceled(long id, boolean shared, String info);
    private static native void urlOperationFailed(long id, boolean shared, String info);
    private static native void urlOperationSucceeded(long id, String url, boolean shared, String info);

    public enum ShowUrlType {
        Normal,
        CookieRemoval_DEPRECATED,
        CookieRemovalSkipIfSharedCredentials,
        NonAuthFlow;

        public static ShowUrlType fromInt(int i) {
            XalLogger log = new XalLogger("BrowserLaunchActivity.ShowUrlType");
            try {
                switch (i) {
                    case 0:
                        return Normal;
                    case 1:
                        log.Warning("Enum value CookieRemoval is deprecated.");
                        return CookieRemoval_DEPRECATED;
                    case 2:
                        return CookieRemovalSkipIfSharedCredentials;
                    case 3:
                        return NonAuthFlow;
                    default:
                        return null;
                }
            } finally {
                log.close();
            }
        }
    }

    public static class BrowserLaunchParameters {
        public final String StartUrl;
        public final String EndUrl;
        public final ShowUrlType ShowType;
        public final String[] RequestHeaderKeys;
        public final String[] RequestHeaderValues;
        public final boolean UseInProcBrowser;

        private BrowserLaunchParameters(String start, String end, ShowUrlType type,
                                        String[] keys, String[] values, boolean inProc) {
            this.StartUrl = start;
            this.EndUrl = end;
            this.ShowType = type;
            this.RequestHeaderKeys = keys;
            this.RequestHeaderValues = values;
            this.UseInProcBrowser = inProc;
        }

        public static BrowserLaunchParameters FromArgs(Bundle extras) {
            XalLogger log = new XalLogger("BrowserLaunchParameters");
            try {
                String start = extras.getString(START_URL);
                String end = extras.getString(END_URL);
                ShowUrlType type = (ShowUrlType) extras.getSerializable(SHOW_TYPE);
                String[] keys = extras.getStringArray(REQUEST_HEADER_KEYS);
                String[] values = extras.getStringArray(REQUEST_HEADER_VALUES);
                boolean inProc = extras.getBoolean(IN_PROC_BROWSER, false);
                if (start == null || end == null || type == null) {
                    return null;
                }
                if (keys == null) keys = new String[0];
                if (values == null) values = new String[0];
                if (keys.length != values.length) {
                    return null;
                }
                boolean forceInProc = inProc;
                if (type == ShowUrlType.NonAuthFlow) {
                    forceInProc = true;
                } else if (keys.length > 0) {
                    log.Important("Forcing inProc browser due to request headers");
                    forceInProc = true;
                }
                return new BrowserLaunchParameters(start, end, type, keys, values, forceInProc);
            } finally {
                log.close();
            }
        }
    }

    public static void showUrl(long opId, Context context, String start, String end,
                               int showTypeInt, String[] headerKeys, String[] headerValues, boolean inProc) {
        XalLogger log = new XalLogger("BrowserLaunchActivity.showUrl()");
        try {
            log.Important("JNI call received.");

            if (start == null || end == null || start.isEmpty() || end.isEmpty()) {
                log.Error("Invalid start or end URL.");
                urlOperationFailed(opId, false, null);
                return;
            }

            ShowUrlType type = ShowUrlType.fromInt(showTypeInt);
            if (type == null) {
                log.Error("Unrecognized show type: " + showTypeInt);
                urlOperationFailed(opId, false, null);
                return;
            }

            if (headerKeys == null) headerKeys = new String[0];
            if (headerValues == null) headerValues = new String[0];
            if (headerKeys.length != headerValues.length) {
                log.Error("Header key/value length mismatch.");
                urlOperationFailed(opId, false, null);
                return;
            }

            Intent i = new Intent(context, BrowserLaunchActivity.class);
            Bundle b = new Bundle();
            b.putLong(OPERATION_ID, opId);
            b.putString(START_URL, start);
            b.putString(END_URL, end);
            b.putSerializable(SHOW_TYPE, type);
            b.putStringArray(REQUEST_HEADER_KEYS, headerKeys);
            b.putStringArray(REQUEST_HEADER_VALUES, headerValues);
            b.putBoolean(IN_PROC_BROWSER, inProc);

            i.putExtras(b);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
        } finally {
            log.close();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mLogger.Important("onCreate()");

        // Redirect from IntentHandler after browser login (ms-xal-…://auth?…)
        Uri data = getIntent() != null ? getIntent().getData() : null;
        if (data != null && isXalRedirect(data)) {
            mLogger.Important("onCreate() XAL redirect: " + data);
            restorePendingState();
            if (mOperationId != 0) {
                finishOperation(WebResult.SUCCESS, data.toString());
                return;
            }
            mLogger.Error("Redirect received but no pending operation id.");
            finish();
            return;
        }

        if (!checkNativeCodeLoaded()) {
            mLogger.Warning("Native code not loaded, restarting main app...");
            Intent launch = getApplicationContext()
                    .getPackageManager()
                    .getLaunchIntentForPackage(getPackageName());
            if (launch != null) {
                startActivity(launch);
            }
            finish();
            return;
        }

        if (savedInstanceState != null) {
            mLogger.Important("Restoring saved state");
            mOperationId = savedInstanceState.getLong(OPERATION_ID_STATE_KEY);
            mCustomTabsInProgress = savedInstanceState.getBoolean(CUSTOM_TABS_IN_PROGRESS_STATE_KEY);
            mSharedBrowserUsed = savedInstanceState.getBoolean(SHARED_BROWSER_USED_STATE_KEY);
            mBrowserInfo = savedInstanceState.getString(BROWSER_INFO_STATE_KEY);
            return;
        }

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            mOperationId = extras.getLong(OPERATION_ID, 0L);
            mLaunchParameters = BrowserLaunchParameters.FromArgs(extras);
            if (mLaunchParameters == null || mOperationId == 0) {
                mLogger.Error("Invalid args, failing operation");
                finishOperation(WebResult.FAIL, null);
                return;
            }
        } else {
            mLogger.Error("Unexpected intent, failing.");
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mLogger.Important("onResume()");

        if (!mCustomTabsInProgress && mLaunchParameters != null) {
            BrowserLaunchParameters params = mLaunchParameters;
            mLaunchParameters = null;
            startAuthSession(params);
        } else if (mCustomTabsInProgress) {
            // Returned from Custom Tabs without a redirect intent — user cancelled
            // or redirect already handled in onNewIntent/onCreate.
            Uri data = getIntent() != null ? getIntent().getData() : null;
            if (data != null && isXalRedirect(data)) {
                mCustomTabsInProgress = false;
                finishOperation(WebResult.SUCCESS, data.toString());
            } else {
                // Don't cancel immediately: MIUI may resume us before IntentHandler runs.
                mLogger.Important("onResume while custom tabs in progress, waiting for redirect");
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        mLogger.Important("Saving instance state");
        out.putLong(OPERATION_ID_STATE_KEY, mOperationId);
        out.putBoolean(CUSTOM_TABS_IN_PROGRESS_STATE_KEY, mCustomTabsInProgress);
        out.putBoolean(SHARED_BROWSER_USED_STATE_KEY, mSharedBrowserUsed);
        out.putString(BROWSER_INFO_STATE_KEY, mBrowserInfo);
    }

    @Override
    public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        mLogger.Important("onNewIntent()");
        setIntent(intent);
        Uri data = intent != null ? intent.getData() : null;
        if (data != null && isXalRedirect(data)) {
            mLogger.Important("onNewIntent() XAL redirect: " + data);
            restorePendingState();
            finishOperation(WebResult.SUCCESS, data.toString());
        }
    }

    @Override
    protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        mLogger.Important("onActivityResult()");
        if (reqCode == WEB_KIT_WEB_VIEW_REQUEST) {
            if (resCode == RESULT_OK && data != null) {
                String resultUrl = data.getStringExtra(WebKitWebViewController.RESPONSE_KEY);
                if (resultUrl != null && !resultUrl.isEmpty()) {
                    finishOperation(WebResult.SUCCESS, resultUrl);
                    return;
                }
            } else if (resCode == RESULT_CANCELED) {
                finishOperation(WebResult.CANCEL, null);
                return;
            }
            finishOperation(WebResult.FAIL, null);
        }
    }

    private void startAuthSession(BrowserLaunchParameters params) {
        mBrowserInfo = "browser";
        // Prefer in-process WebView on all devices — survives MIUI killing background tasks
        // less often than Custom Tabs, and returns result via onActivityResult.
        if (params.UseInProcBrowser) {
            startWebView(params.StartUrl, params.EndUrl, params.ShowType,
                    params.RequestHeaderKeys, params.RequestHeaderValues);
            return;
        }
        BrowserSelectionResult selection =
                BrowserSelector.selectBrowser(getApplicationContext(), params.UseInProcBrowser);
        mBrowserInfo = selection != null ? selection.toString() : "none";
        // packageName() is null when Custom Tabs not allowed — fall back to WebView
        if (selection == null || selection.packageName() == null) {
            startWebView(params.StartUrl, params.EndUrl, params.ShowType,
                    params.RequestHeaderKeys, params.RequestHeaderValues);
        } else {
            startCustomTabsInBrowser(selection.packageName(), params.StartUrl,
                    params.EndUrl, params.ShowType);
        }
    }

    private void startCustomTabsInBrowser(String pkg, String startUrl, String endUrl,
                                          ShowUrlType showType) {
        if (showType == ShowUrlType.CookieRemovalSkipIfSharedCredentials) {
            finishOperation(WebResult.SUCCESS, endUrl);
            return;
        }

        mCustomTabsInProgress = true;
        mSharedBrowserUsed = true;
        persistPendingState();

        CustomTabsIntent.Builder builder = new CustomTabsIntent.Builder();
        builder.setShowTitle(true);
        CustomTabsIntent tabs = builder.build();
        tabs.intent.setPackage(pkg);
        tabs.intent.setData(Uri.parse(startUrl));
        startActivity(tabs.intent);
    }

    private void startWebView(String start, String end, ShowUrlType type,
                              String[] keys, String[] values) {
        mSharedBrowserUsed = false;
        Intent intent = new Intent(getApplicationContext(), WebKitWebViewController.class);
        Bundle b = new Bundle();
        b.putString(START_URL, start);
        b.putString(END_URL, end);
        b.putSerializable(SHOW_TYPE, type);
        b.putStringArray(REQUEST_HEADER_KEYS, keys);
        b.putStringArray(REQUEST_HEADER_VALUES, values);
        intent.putExtras(b);
        startActivityForResult(intent, WEB_KIT_WEB_VIEW_REQUEST);
    }

    private void finishOperation(WebResult result, String finalUrl) {
        long opId = mOperationId != 0 ? mOperationId : sPendingOperationId;
        mOperationId = 0;
        mCustomTabsInProgress = false;
        clearPendingState();
        finish();

        if (opId == 0) {
            mLogger.Error("No operation ID to complete.");
            return;
        }

        mLogger.Important("finishOperation " + result + " op=" + opId + " url=" + finalUrl);
        try {
            switch (result) {
                case SUCCESS:
                    urlOperationSucceeded(opId, finalUrl, mSharedBrowserUsed || sSharedBrowserUsed,
                            mBrowserInfo != null ? mBrowserInfo : sBrowserInfo);
                    break;
                case CANCEL:
                    urlOperationCanceled(opId, mSharedBrowserUsed || sSharedBrowserUsed,
                            mBrowserInfo != null ? mBrowserInfo : sBrowserInfo);
                    break;
                case FAIL:
                    urlOperationFailed(opId, mSharedBrowserUsed || sSharedBrowserUsed,
                            mBrowserInfo != null ? mBrowserInfo : sBrowserInfo);
                    break;
            }
        } catch (UnsatisfiedLinkError e) {
            mLogger.Error("Native callback failed: " + e.getMessage());
        }
    }

    private boolean checkNativeCodeLoaded() {
        try {
            checkIsLoaded();
            return true;
        } catch (UnsatisfiedLinkError e) {
            mLogger.Error("Native code not loaded");
            return false;
        }
    }

    private static boolean isXalRedirect(Uri data) {
        if (data == null) return false;
        String scheme = data.getScheme();
        return scheme != null && scheme.startsWith("ms-xal");
    }

    private void persistPendingState() {
        sPendingOperationId = mOperationId;
        sCustomTabsInProgress = true;
        sSharedBrowserUsed = mSharedBrowserUsed;
        sBrowserInfo = mBrowserInfo;
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        sp.edit()
                .putLong(PREF_OP_ID, mOperationId)
                .putBoolean(PREF_IN_PROGRESS, true)
                .putBoolean(PREF_SHARED, mSharedBrowserUsed)
                .putString(PREF_BROWSER_INFO, mBrowserInfo)
                .apply();
        mLogger.Important("Persisted pending XAL op=" + mOperationId);
    }

    private void restorePendingState() {
        if (sPendingOperationId != 0) {
            mOperationId = sPendingOperationId;
            mCustomTabsInProgress = sCustomTabsInProgress;
            mSharedBrowserUsed = sSharedBrowserUsed;
            mBrowserInfo = sBrowserInfo;
            return;
        }
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        mOperationId = sp.getLong(PREF_OP_ID, 0L);
        mCustomTabsInProgress = sp.getBoolean(PREF_IN_PROGRESS, false);
        mSharedBrowserUsed = sp.getBoolean(PREF_SHARED, false);
        mBrowserInfo = sp.getString(PREF_BROWSER_INFO, null);
        sPendingOperationId = mOperationId;
        sCustomTabsInProgress = mCustomTabsInProgress;
        sSharedBrowserUsed = mSharedBrowserUsed;
        sBrowserInfo = mBrowserInfo;
    }

    private void clearPendingState() {
        sPendingOperationId = 0L;
        sCustomTabsInProgress = false;
        sSharedBrowserUsed = false;
        sBrowserInfo = null;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().clear().apply();
    }
}
