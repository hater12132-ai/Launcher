package com.microsoft.playfab.utilities.multiplayer;

import android.content.Context;

/** Stub for libPlayFabMultiplayer.so JNI_OnLoad (FindClass + RegisterNatives). */
public class AndroidJniHelperMultiplayer {
    public static native void nativeInit();

    public static Context getApplicationContext() { return null; }
    public static String getDefaultLanguage() { return "en"; }
    public static String createUUIDString() { return "00000000-0000-0000-0000-000000000000"; }
    public static String getExternalFilesDir() { return ""; }

    public static byte[] httpRequest(String url, String method, String headers, byte[] body) {
        return new byte[0];
    }
}
