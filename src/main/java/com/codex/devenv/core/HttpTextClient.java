package com.codex.devenv.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class HttpTextClient {

    public String get(String rawUrl) throws Exception {
        return get(rawUrl, 15000, 30000);
    }

    public String getFast(String rawUrl) throws Exception {
        return get(rawUrl, 6000, 12000);
    }

    public String get(String rawUrl, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        HttpURLConnection connection = openGetConnection(rawUrl, connectTimeoutMs, readTimeoutMs);
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IllegalStateException("HTTP " + status + ": " + rawUrl);
        }

        InputStream in = connection.getInputStream();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) >= 0) {
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            try {
                in.close();
            } finally {
                connection.disconnect();
            }
        }
    }

    private HttpURLConnection openGetConnection(String rawUrl, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        String current = rawUrl;
        for (int i = 0; i < 5; i++) {
            URL url = new URL(current);
            HttpURLConnection conn = ProxySettings.openHttpConnection(url);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
            conn.setRequestProperty(
                    "Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.9,*/*;q=0.8");
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
            conn.setRequestProperty("Connection", "close");

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IllegalStateException("Redirect response without Location header: " + current);
                }
                URL next = new URL(url, location);
                current = next.toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Too many redirects: " + rawUrl);
    }
}
