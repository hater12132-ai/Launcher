package com.microsoft.xal.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;

import com.microsoft.xal.logging.XalLogger;

/**
 * XAL browser host. Always uses in-process WebView so MIUI cannot kill the
 * game process mid-login (Custom Tabs was the main cause of stuck "Connecting…").
 */
public class BrowserLaunchActivity extends Activity {

    private static final String PREFS = "xal_browser_state";
    private static final String PREF_OP_ID = "operation_id";
    private static final String PREF_SHARED = "shared_browser_used";
    private static final String PREF_BROWSER_INFO = "browser_info";

    public static final String END_URL = "END_URL";
    public static final String IN_PROC_BROWSER = "IN_PROC_BROWSER";
    public static final String OPERATION_ID = "OPERATION_ID";
    public static final String REQUEST_HEADER_KEYS = "REQUEST_HEADER_KEYS";
    public static final String REQUEST_HEADER_VALUES = "REQUEST_HEADER_VALUES";
    public static final int RESULT_FAILED = 8052;
    public static final String SHOW_TYPE = "SHOW_TYPE";
    public static final String START_URL = "START_URL";
    public static final int WEB_KIT_WEB_VIEW_REQUEST = 8053;

    private static final String OPERATION_ID_STATE_KEY = "OPERATION_ID_STATE";
    private static final String SHARED_BROWSER_USED_STATE_KEY = "SHARED_BROWSER_USED_STATE";
    private static final String BROWSER_INFO_STATE_KEY = "BROWSER_INFO_STATE";

    private static long sPendingOperationId = 0L;
    private static boolean sSharedBrowserUsed = false;
    private static String sBrowserInfo = null;

    private final XalLogger mLogger = new XalLogger("BrowserLaunchActivity");
    private BrowserLaunchParameters mLaunchParameters = null;
    private long mOperationId = 0;
    private boolean mSharedBrowserUsed = false;
    private String mBrowserInfo = "WK-inProc";
    private PowerManager.WakeLock mWakeLock;

    private enum WebResult { SUCCESS, FAIL, CANCEL }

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
            switch (i) {
                case 0: return Normal;
                case 1: return CookieRemoval_DEPRECATED;
                case 2: return CookieRemovalSkipIfSharedCredentials;
                case 3: return NonAuthFlow;
                default: return null;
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
            String start = extras.getString(START_URL);
            String end = extras.getString(END_URL);
            ShowUrlType type = (ShowUrlType) extras.getSerializable(SHOW_TYPE);
            String[] keys = extras.getStringArray(REQUEST_HEADER_KEYS);
            String[] values = extras.getStringArray(REQUEST_HEADER_VALUES);
            if (start == null || end == null || type == null) return null;
            if (keys == null) keys = new String[0];
            if (values == null) values = new String[0];
            if (keys.length != values.length) return null;
            // Always in-proc for this launcher — Custom Tabs loses the process on MIUI.
            return new BrowserLaunchParameters(start, end, type, keys, values, true);
        }
    }

    public static void showUrl(long opId, Context context, String start, String end,
                               int showTypeInt, String[] headerKeys, String[] headerValues, boolean inProc) {
        XalLogger log = new XalLogger("BrowserLaunchActivity.showUrl()");
        try {
            log.Important("JNI showUrl op=" + opId);
            if (start == null || end == null || start.isEmpty() || end.isEmpty()) {
                urlOperationFailed(opId, false, null);
                return;
            }
            ShowUrlType type = ShowUrlType.fromInt(showTypeInt);
            if (type == null) {
                urlOperationFailed(opId, false, null);
                return;
            }
            if (headerKeys == null) headerKeys = new String[0];
            if (headerValues == null) headerValues = new String[0];
            if (headerKeys.length != headerValues.length) {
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
            b.putBoolean(IN_PROC_BROWSER, true);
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
        acquireWakeLock();

        Uri data = getIntent() != null ? getIntent().getData() : null;
        if (data != null && isXalRedirect(data)) {
            mLogger.Important("onCreate redirect " + data);
            restorePendingState();
            if (mOperationId != 0) {
                finishOperation(WebResult.SUCCESS, data.toString());
                return;
            }
            mLogger.Error("Redirect with no pending op");
            finish();
            return;
        }

        if (!checkNativeCodeLoaded()) {
            mLogger.Warning("Native not loaded — cannot complete XAL in this process");
            // Still try to open launch activity so user is not stuck
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) startActivity(launch);
            finish();
            return;
        }

        if (savedInstanceState != null) {
            mOperationId = savedInstanceState.getLong(OPERATION_ID_STATE_KEY);
            mSharedBrowserUsed = savedInstanceState.getBoolean(SHARED_BROWSER_USED_STATE_KEY);
            mBrowserInfo = savedInstanceState.getString(BROWSER_INFO_STATE_KEY);
            return;
        }

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            mOperationId = extras.getLong(OPERATION_ID, 0L);
            mLaunchParameters = BrowserLaunchParameters.FromArgs(extras);
            if (mLaunchParameters == null || mOperationId == 0) {
                finishOperation(WebResult.FAIL, null);
                return;
            }
            persistPendingState();
        } else {
            mLogger.Error("No extras");
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mLaunchParameters != null) {
            BrowserLaunchParameters params = mLaunchParameters;
            mLaunchParameters = null;
            startWebView(params.StartUrl, params.EndUrl, params.ShowType,
                    params.RequestHeaderKeys, params.RequestHeaderValues);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(OPERATION_ID_STATE_KEY, mOperationId);
        out.putBoolean(SHARED_BROWSER_USED_STATE_KEY, mSharedBrowserUsed);
        out.putString(BROWSER_INFO_STATE_KEY, mBrowserInfo);
    }

    @Override
    public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri data = intent != null ? intent.getData() : null;
        if (data != null && isXalRedirect(data)) {
            restorePendingState();
            finishOperation(WebResult.SUCCESS, data.toString());
        }
    }

    @Override
    protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        mLogger.Important("onActivityResult code=" + resCode);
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

    @Override
    protected void onDestroy() {
        releaseWakeLock();
        super.onDestroy();
    }

    private void startWebView(String start, String end, ShowUrlType type,
                              String[] keys, String[] values) {
        mSharedBrowserUsed = false;
        mBrowserInfo = "WK-inProc";
        if (type == ShowUrlType.CookieRemovalSkipIfSharedCredentials) {
            finishOperation(WebResult.SUCCESS, end);
            return;
        }
        Intent intent = new Intent(this, WebKitWebViewController.class);
        Bundle b = new Bundle();
        b.putString(START_URL, start);
        b.putString(END_URL, end);
        b.putSerializable(SHOW_TYPE, type);
        b.putStringArray(REQUEST_HEADER_KEYS, keys != null ? keys : new String[0]);
        b.putStringArray(REQUEST_HEADER_VALUES, values != null ? values : new String[0]);
        intent.putExtras(b);
        startActivityForResult(intent, WEB_KIT_WEB_VIEW_REQUEST);
    }

    private void finishOperation(WebResult result, String finalUrl) {
        long opId = mOperationId != 0 ? mOperationId : sPendingOperationId;
        mOperationId = 0;
        clearPendingState();
        releaseWakeLock();
        finish();

        if (opId == 0) {
            mLogger.Error("No operation ID");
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
        sSharedBrowserUsed = mSharedBrowserUsed;
        sBrowserInfo = mBrowserInfo;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putLong(PREF_OP_ID, mOperationId)
                .putBoolean(PREF_SHARED, mSharedBrowserUsed)
                .putString(PREF_BROWSER_INFO, mBrowserInfo)
                .apply();
    }

    private void restorePendingState() {
        if (sPendingOperationId != 0) {
            mOperationId = sPendingOperationId;
            mSharedBrowserUsed = sSharedBrowserUsed;
            mBrowserInfo = sBrowserInfo;
            return;
        }
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        mOperationId = sp.getLong(PREF_OP_ID, 0L);
        mSharedBrowserUsed = sp.getBoolean(PREF_SHARED, false);
        mBrowserInfo = sp.getString(PREF_BROWSER_INFO, null);
    }

    private void clearPendingState() {
        sPendingOperationId = 0L;
        sSharedBrowserUsed = false;
        sBrowserInfo = null;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().clear().apply();
    }

    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                mWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pelauncher:xal");
                mWakeLock.acquire(10 * 60 * 1000L);
            }
        } catch (Exception ignored) {}
    }

    private void releaseWakeLock() {
        try {
            if (mWakeLock != null && mWakeLock.isHeld()) mWakeLock.release();
        } catch (Exception ignored) {}
        mWakeLock = null;
    }
}
