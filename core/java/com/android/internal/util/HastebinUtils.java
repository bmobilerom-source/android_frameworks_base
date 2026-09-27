/*
 * Copyright (C) 2018 Potato Open Sauce Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.internal.util;

import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

/**
 * Uploads crash text to paste.rs (hastebin.com now requires a paid API token).
 */
public final class HastebinUtils {
    private static final String TAG = "HastebinUtils";
    private static final String API_URL = "https://paste.rs";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static Handler handler;

    private HastebinUtils() {
    }

    public static void upload(String content, UploadResultCallback callback) {
        if (content == null || content.isEmpty()) {
            callback.onFail("Empty crash log", new HastebinException("Empty crash log"));
            return;
        }
        getHandler().post(() -> {
            try {
                HttpsURLConnection connection =
                        (HttpsURLConnection) new URL(API_URL).openConnection();
                try {
                    connection.setRequestMethod("POST");
                    connection.setDoOutput(true);
                    connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    connection.setReadTimeout(READ_TIMEOUT_MS);
                    connection.setRequestProperty("Content-Type", "text/plain; charset=UTF-8");
                    connection.setRequestProperty("User-Agent", "BMobile-ErrorReport/1.0");
                    byte[] body = content.getBytes(StandardCharsets.UTF_8);
                    connection.setFixedLengthStreamingMode(body.length);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(body);
                    }
                    final int code = connection.getResponseCode();
                    InputStream stream = code >= 400
                            ? connection.getErrorStream()
                            : connection.getInputStream();
                    String response = readFully(stream).trim();
                    if (code >= 200 && code < 300 && response.startsWith("https://")) {
                        callback.onSuccess(response.split("\\s")[0]);
                    } else {
                        String msg = "paste.rs HTTP " + code + ": " + response;
                        callback.onFail(msg, new HastebinException(msg));
                    }
                } finally {
                    connection.disconnect();
                }
            } catch (Exception e) {
                Log.w(TAG, "Upload failed", e);
                callback.onFail("Failed to upload crash log", e);
            }
        });
    }

    private static String readFully(InputStream stream) throws java.io.IOException {
        if (stream == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = stream.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private static Handler getHandler() {
        if (handler == null) {
            HandlerThread handlerThread = new HandlerThread("HastebinThread");
            handlerThread.start();
            handler = new Handler(handlerThread.getLooper());
        }
        return handler;
    }

    public interface UploadResultCallback {
        void onSuccess(String url);

        void onFail(String message, Exception e);
    }
}
