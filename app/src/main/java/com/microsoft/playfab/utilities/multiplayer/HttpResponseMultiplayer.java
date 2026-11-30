package com.microsoft.playfab.utilities.multiplayer;

/** Stub for libPlayFabMultiplayer.so JNI_OnLoad. */
public class HttpResponseMultiplayer {
    public int statusCode;
    public byte[] body;
    public String headers;

    public HttpResponseMultiplayer() {
        this.statusCode = 0;
        this.body = new byte[0];
        this.headers = "";
    }

    public int getStatusCode() { return statusCode; }
    public byte[] getBody() { return body; }
    public String getHeaders() { return headers; }
}
