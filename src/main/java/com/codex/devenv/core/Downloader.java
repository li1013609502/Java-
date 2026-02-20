package com.codex.devenv.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Downloader {
    private static final int MAX_RETRY_PER_URL = 3;
    private static final long PROGRESS_LOG_INTERVAL_NS = 1_000_000_000L;
    private static final Pattern TEMURIN_WINDOWS_JDK_ZIP = Pattern.compile(
            "OpenJDK([0-9]+)U-jdk_x64_windows_hotspot_[^/]+\\.zip",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TEMURIN_REPO_FEATURE = Pattern.compile("/temurin([0-9]+)-binaries/", Pattern.CASE_INSENSITIVE);

    public void download(String url, Path target, LongConsumer progressConsumer) throws Exception {
        download(Collections.singletonList(url), target, progressConsumer, null);
    }

    public List<String> resolveCandidates(String url) {
        if (url == null) {
            return Collections.emptyList();
        }
        return resolveCandidates(Collections.singletonList(url));
    }

    public List<String> resolveCandidates(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return Collections.emptyList();
        }
        return buildCandidateUrls(urls);
    }

    public void download(
            String url,
            Path target,
            LongConsumer progressConsumer,
            Consumer<String> statusConsumer) throws Exception {
        download(Collections.singletonList(url), target, progressConsumer, statusConsumer);
    }

    public void download(List<String> urls, Path target, LongConsumer progressConsumer) throws Exception {
        download(urls, target, progressConsumer, null);
    }

    public void download(
            List<String> urls,
            Path target,
            LongConsumer progressConsumer,
            Consumer<String> statusConsumer) throws Exception {
        if (urls == null || urls.isEmpty()) {
            throw new IllegalArgumentException("Download url list is empty");
        }

        List<String> candidates = buildCandidateUrls(urls);
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("Download url list is empty after mirror expansion");
        }
        validateHttpsCandidates(candidates);
        if (statusConsumer != null) {
            statusConsumer.accept("Resolved download candidates: " + summarizeHosts(candidates));
        }

        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }

        List<String> errors = new ArrayList<String>();
        for (String url : candidates) {
            Exception last = null;
            for (int attempt = 1; attempt <= MAX_RETRY_PER_URL; attempt++) {
                if (statusConsumer != null) {
                    statusConsumer.accept(
                            "Download attempt "
                                    + attempt
                                    + "/"
                                    + MAX_RETRY_PER_URL
                                    + " ["
                                    + shortEndpoint(url)
                                    + "]");
                }
                try {
                    downloadOnce(url, target, progressConsumer, statusConsumer);
                    return;
                } catch (Exception ex) {
                    last = ex;
                    if (statusConsumer != null) {
                        statusConsumer.accept("Download attempt failed: " + ex.getMessage());
                    }
                    if (!isRetryable(ex) || attempt >= MAX_RETRY_PER_URL) {
                        break;
                    }
                    try {
                        Thread.sleep(800L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Download interrupted", ie);
                    }
                }
            }
            if (last != null) {
                errors.add(url + " -> " + last.getMessage());
            }
        }

        StringBuilder sb = new StringBuilder("Download failed after trying ");
        sb.append(errors.size()).append(" url(s).");
        if (!errors.isEmpty()) {
            sb.append("\n");
            for (String err : errors) {
                sb.append("- ").append(err).append("\n");
            }
        }
        throw new IllegalStateException(sb.toString().trim());
    }

    private List<String> buildCandidateUrls(List<String> urls) {
        Set<String> all = new LinkedHashSet<String>();
        for (String raw : urls) {
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            String url = raw.trim();
            for (String expanded : expandMirrorCandidates(url)) {
                if (expanded != null && !expanded.trim().isEmpty()) {
                    all.add(expanded.trim());
                }
            }
        }
        return new ArrayList<String>(all);
    }

    private List<String> expandMirrorCandidates(String url) {
        List<String> result = new ArrayList<String>();

        String adoptiumGitHub = "https://github.com/adoptium/";
        if (url.startsWith(adoptiumGitHub) && url.contains("/releases/download/")) {
            String fileName = fileName(url);
            String tunaMirror = toTunaAdoptiumMirrorUrl(fileName, url);
            if (tunaMirror != null) {
                result.add(tunaMirror);
            }
            result.add("https://ghproxy.com/" + url);
            result.add(url);
            return result;
        }

        String gitForWindows = "https://github.com/git-for-windows/git/releases/download/";
        if (url.startsWith(gitForWindows)) {
            String suffix = url.substring(gitForWindows.length());
            result.add("https://npmmirror.com/mirrors/git-for-windows/" + suffix);
            result.add("https://ghproxy.com/" + url);
            result.add(url);
            return result;
        }

        String githubReleasePrefix = "https://github.com/";
        if (url.startsWith(githubReleasePrefix) && url.contains("/releases/download/")) {
            result.add("https://ghproxy.com/" + url);
            result.add(url);
            return result;
        }

        String mavenArchivePrefix = "https://archive.apache.org/dist/maven/";
        if (url.startsWith(mavenArchivePrefix)) {
            String suffix = url.substring(mavenArchivePrefix.length());
            result.add("https://mirrors.tuna.tsinghua.edu.cn/apache/maven/" + suffix);
            result.add("https://mirrors.huaweicloud.com/apache/maven/" + suffix);
            result.add(url);
            return result;
        }

        String mavenDlcPrefix = "https://dlcdn.apache.org/maven/";
        if (url.startsWith(mavenDlcPrefix)) {
            String suffix = url.substring(mavenDlcPrefix.length());
            result.add("https://mirrors.tuna.tsinghua.edu.cn/apache/maven/" + suffix);
            result.add("https://mirrors.huaweicloud.com/apache/maven/" + suffix);
            result.add(url);
            return result;
        }

        String nodeDistPrefix = "https://nodejs.org/dist/";
        if (url.startsWith(nodeDistPrefix)) {
            String suffix = url.substring(nodeDistPrefix.length());
            result.add("https://npmmirror.com/mirrors/node/" + suffix);
            result.add(url);
            return result;
        }

        String pythonFtpPrefix = "https://www.python.org/ftp/python/";
        if (url.startsWith(pythonFtpPrefix)) {
            String suffix = url.substring(pythonFtpPrefix.length());
            result.add("https://npmmirror.com/mirrors/python/" + suffix);
            result.add("https://registry.npmmirror.com/-/binary/python/" + suffix);
            result.add("https://repo.huaweicloud.com/python/" + suffix);
            result.add("https://mirrors.aliyun.com/python-release/" + suffix);
            result.add(url);
            return result;
        }

        String pythonNpmMirrorPrefix = "https://registry.npmmirror.com/-/binary/python/";
        if (url.startsWith(pythonNpmMirrorPrefix)) {
            String suffix = url.substring(pythonNpmMirrorPrefix.length());
            result.add(url);
            result.add("https://npmmirror.com/mirrors/python/" + suffix);
            result.add("https://repo.huaweicloud.com/python/" + suffix);
            result.add("https://mirrors.aliyun.com/python-release/" + suffix);
            result.add("https://www.python.org/ftp/python/" + suffix);
            return result;
        }

        String pythonHuaWeiPrefix = "https://repo.huaweicloud.com/python/";
        if (url.startsWith(pythonHuaWeiPrefix)) {
            String suffix = url.substring(pythonHuaWeiPrefix.length());
            result.add(url);
            result.add("https://registry.npmmirror.com/-/binary/python/" + suffix);
            result.add("https://npmmirror.com/mirrors/python/" + suffix);
            result.add("https://mirrors.aliyun.com/python-release/" + suffix);
            result.add("https://www.python.org/ftp/python/" + suffix);
            return result;
        }

        String pythonAliyunPrefix = "https://mirrors.aliyun.com/python-release/";
        if (url.startsWith(pythonAliyunPrefix)) {
            String suffix = url.substring(pythonAliyunPrefix.length());
            result.add(url);
            result.add("https://registry.npmmirror.com/-/binary/python/" + suffix);
            result.add("https://npmmirror.com/mirrors/python/" + suffix);
            result.add("https://repo.huaweicloud.com/python/" + suffix);
            result.add("https://www.python.org/ftp/python/" + suffix);
            return result;
        }

        String nginxPrefix = "https://nginx.org/download/";
        if (url.startsWith(nginxPrefix)) {
            String suffix = url.substring(nginxPrefix.length());
            result.add("https://mirrors.huaweicloud.com/nginx/" + suffix);
            result.add(url);
            return result;
        }

        String mySqlDevPrefix = "https://dev.mysql.com/get/Downloads/";
        if (url.startsWith(mySqlDevPrefix)) {
            String suffix = url.substring(mySqlDevPrefix.length());
            result.add("https://cdn.mysql.com/Downloads/" + suffix);
            result.add("https://archive.mysql.com/Downloads/" + suffix);
            result.add(url);
            return result;
        }

        String mySqlCdnPrefix = "https://cdn.mysql.com/Downloads/";
        if (url.startsWith(mySqlCdnPrefix)) {
            String suffix = url.substring(mySqlCdnPrefix.length());
            result.add(url);
            result.add("https://archive.mysql.com/Downloads/" + suffix);
            result.add("https://dev.mysql.com/get/Downloads/" + suffix);
            return result;
        }

        String mySqlArchivePrefix = "https://archive.mysql.com/Downloads/";
        if (url.startsWith(mySqlArchivePrefix)) {
            String suffix = url.substring(mySqlArchivePrefix.length());
            result.add(url);
            result.add("https://cdn.mysql.com/Downloads/" + suffix);
            result.add("https://dev.mysql.com/get/Downloads/" + suffix);
            return result;
        }

        result.add(url);
        return result;
    }

    private void downloadOnce(
            String url,
            Path target,
            LongConsumer progressConsumer,
            Consumer<String> statusConsumer) throws Exception {
        HttpURLConnection connection = openGetConnection(url);
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IllegalStateException("Download failed, HTTP " + status + ": " + url);
        }

        long total = parseLong(connection.getHeaderField("Content-Length"), -1L);
        if (statusConsumer != null) {
            if (total > 0) {
                statusConsumer.accept("Connected. File size: " + formatBytes(total));
            } else {
                statusConsumer.accept("Connected. Unknown file size (server did not return Content-Length).");
            }
        }
        InputStream in = connection.getInputStream();
        try {
            copyWithProgress(in, target, total, progressConsumer, statusConsumer);
        } finally {
            try {
                in.close();
            } finally {
                connection.disconnect();
            }
        }
    }

    private HttpURLConnection openGetConnection(String rawUrl) throws Exception {
        String current = rawUrl;
        for (int i = 0; i < 5; i++) {
            URL url = new URL(current);
            HttpURLConnection conn = ProxySettings.openHttpConnection(url);
            conn.setConnectTimeout(30000);
            conn.setReadTimeout(1800000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
            conn.setRequestProperty(
                    "Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,application/octet-stream,*/*;q=0.8");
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
                String nextProtocol = next.getProtocol();
                if (!"https".equalsIgnoreCase(nextProtocol)) {
                    throw new IllegalStateException("Insecure redirect blocked: " + current + " -> " + next);
                }
                current = next.toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Too many redirects: " + rawUrl);
    }

    private void copyWithProgress(
            InputStream in,
            Path target,
            long total,
            LongConsumer progressConsumer,
            Consumer<String> statusConsumer)
            throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        byte[] buffer = new byte[8192];
        long read = 0L;
        long startedAtNs = System.nanoTime();
        long lastReportAtNs = startedAtNs;
        long lastReportBytes = 0L;
        long nextReportAtNs = startedAtNs + PROGRESS_LOG_INTERVAL_NS;

        try (OutputStream out = Files.newOutputStream(tmp)) {
            int n;
            while ((n = in.read(buffer)) >= 0) {
                out.write(buffer, 0, n);
                read += n;
                if (progressConsumer != null && total > 0) {
                    long pct = Math.min(100L, (read * 100L) / total);
                    progressConsumer.accept(pct);
                }
                if (statusConsumer != null) {
                    long now = System.nanoTime();
                    if (now >= nextReportAtNs) {
                        double speedMbPerSec = calcSpeedMbPerSec(read - lastReportBytes, now - lastReportAtNs);
                        if (total > 0) {
                            long pct = Math.min(100L, (read * 100L) / total);
                            statusConsumer.accept(
                                    "Downloaded "
                                            + formatBytes(read)
                                            + " / "
                                            + formatBytes(total)
                                            + " ("
                                            + pct
                                            + "%), speed "
                                            + formatSpeed(speedMbPerSec));
                        } else {
                            statusConsumer.accept(
                                    "Downloaded " + formatBytes(read) + ", speed " + formatSpeed(speedMbPerSec));
                        }
                        lastReportAtNs = now;
                        lastReportBytes = read;
                        nextReportAtNs = now + PROGRESS_LOG_INTERVAL_NS;
                    }
                }
            }
        } catch (IOException ex) {
            Files.deleteIfExists(tmp);
            throw ex;
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        if (statusConsumer != null) {
            double avgSpeedMbPerSec = calcSpeedMbPerSec(read, System.nanoTime() - startedAtNs);
            statusConsumer.accept(
                    "Download finished: " + target.getFileName() + " (avg " + formatSpeed(avgSpeedMbPerSec) + ")");
        }
    }

    private boolean isRetryable(Exception ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur instanceof java.net.SocketTimeoutException
                    || cur instanceof java.net.ConnectException
                    || cur instanceof java.net.UnknownHostException
                    || cur instanceof java.net.NoRouteToHostException
                    || cur instanceof java.net.SocketException) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private long parseLong(String text, long defaultValue) {
        if (text == null || text.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format("%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format("%.1f MB", mb);
        }
        double gb = mb / 1024.0;
        return String.format("%.2f GB", gb);
    }

    private double calcSpeedMbPerSec(long deltaBytes, long deltaNs) {
        if (deltaBytes <= 0 || deltaNs <= 0) {
            return 0.0;
        }
        double seconds = deltaNs / 1_000_000_000.0;
        double mb = deltaBytes / (1024.0 * 1024.0);
        return mb / seconds;
    }

    private String formatSpeed(double mbPerSec) {
        return String.format("%.2f MB/s", mbPerSec);
    }

    private String shortEndpoint(String url) {
        try {
            URL u = new URL(url);
            return u.getHost();
        } catch (Exception ignored) {
            return url;
        }
    }

    private String toTunaAdoptiumMirrorUrl(String fileName) {
        return toTunaAdoptiumMirrorUrl(fileName, null);
    }

    private String toTunaAdoptiumMirrorUrl(String fileName, String rawUrl) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return null;
        }
        Matcher m = TEMURIN_WINDOWS_JDK_ZIP.matcher(fileName);
        String feature = null;
        if (m.matches()) {
            feature = m.group(1);
        } else if (rawUrl != null) {
            Matcher repoMatcher = TEMURIN_REPO_FEATURE.matcher(rawUrl);
            if (repoMatcher.find()) {
                feature = repoMatcher.group(1);
            }
        }
        if (feature == null || feature.trim().isEmpty()) {
            return null;
        }
        return "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/"
                + feature
                + "/jdk/x64/windows/"
                + fileName;
    }

    private String fileName(String url) {
        int slash = url.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < url.length()) {
            return cleanFileName(url.substring(slash + 1));
        }
        return cleanFileName(url);
    }

    private String cleanFileName(String file) {
        if (file == null) {
            return "";
        }
        String value = file;
        int q = value.indexOf('?');
        if (q >= 0) {
            value = value.substring(0, q);
        }
        int f = value.indexOf('#');
        if (f >= 0) {
            value = value.substring(0, f);
        }
        return value.trim();
    }

    private String summarizeHosts(List<String> urls) {
        Set<String> hosts = new LinkedHashSet<String>();
        for (String u : urls) {
            hosts.add(shortEndpoint(u));
        }
        return String.join(" -> ", hosts);
    }

    private void validateHttpsCandidates(List<String> urls) {
        for (String raw : urls) {
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            try {
                URL url = new URL(raw);
                String protocol = url.getProtocol();
                if (!"https".equalsIgnoreCase(protocol)) {
                    throw new IllegalArgumentException("Only HTTPS downloads are allowed: " + raw);
                }
            } catch (java.net.MalformedURLException ex) {
                throw new IllegalArgumentException("Invalid download url: " + raw, ex);
            }
        }
    }
}
