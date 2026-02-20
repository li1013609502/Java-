package com.codex.devenv.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

public final class ProxySettings {
    private static final String KEY_ENABLED = "proxy.enabled";
    private static final String KEY_USE_SYSTEM = "proxy.useSystem";
    private static final String KEY_HOST = "proxy.host";
    private static final String KEY_PORT = "proxy.port";
    private static final Path CONFIG_FILE = Paths.get(System.getProperty("user.home"), ".dev-env-tool.properties");

    private static volatile Config current = loadFromDisk();

    static {
        applySystemProperties(current);
    }

    private ProxySettings() {
    }

    public static Config current() {
        return current;
    }

    public static synchronized void saveAndApply(Config config) throws IOException {
        Config normalized = normalize(config);
        saveToDisk(normalized);
        current = normalized;
        applySystemProperties(normalized);
    }

    public static synchronized void reloadAndApply() {
        Config loaded = loadFromDisk();
        current = loaded;
        applySystemProperties(loaded);
    }

    private static Config normalize(Config raw) {
        if (raw == null) {
            return Config.disabled();
        }
        boolean enabled = raw.enabled();
        boolean useSystem = raw.useSystem();
        String host = raw.host() == null ? "" : raw.host().trim();
        int port = raw.port();

        if (port <= 0 || port > 65535) {
            port = 7890;
        }
        if (!enabled) {
            return new Config(false, false, "", port);
        }
        if (useSystem) {
            return new Config(true, true, "", port);
        }
        if (host.isEmpty()) {
            return new Config(false, false, "", port);
        }
        return new Config(true, false, host, port);
    }

    private static Config loadFromDisk() {
        if (!Files.exists(CONFIG_FILE)) {
            return defaultConfig();
        }

        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
            p.load(in);
        } catch (Exception ignored) {
            return Config.disabled();
        }

        boolean enabled = Boolean.parseBoolean(p.getProperty(KEY_ENABLED, "false"));
        boolean useSystem = Boolean.parseBoolean(p.getProperty(KEY_USE_SYSTEM, "false"));
        String host = p.getProperty(KEY_HOST, "");
        int port = parsePort(p.getProperty(KEY_PORT, "7890"), 7890);
        return normalize(new Config(enabled, useSystem, host, port));
    }

    private static void saveToDisk(Config config) throws IOException {
        Properties p = new Properties();
        p.setProperty(KEY_ENABLED, Boolean.toString(config.enabled()));
        p.setProperty(KEY_USE_SYSTEM, Boolean.toString(config.useSystem()));
        p.setProperty(KEY_HOST, config.host());
        p.setProperty(KEY_PORT, Integer.toString(config.port()));
        if (CONFIG_FILE.getParent() != null) {
            Files.createDirectories(CONFIG_FILE.getParent());
        }
        try (OutputStream out = Files.newOutputStream(CONFIG_FILE)) {
            p.store(out, "Dev Env Tool network proxy settings");
        }
    }

    private static int parsePort(String text, int def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ignored) {
            return def;
        }
    }

    private static void applySystemProperties(Config config) {
        if (!config.enabled()) {
            System.setProperty("java.net.useSystemProxies", "false");
            clearManualProxyProperties();
            clearSocksProxyProperties();
            return;
        }

        if (config.useSystem()) {
            System.setProperty("java.net.useSystemProxies", "true");
            clearManualProxyProperties();
            clearSocksProxyProperties();
            ProxyEndpoint envProxy = detectProxyFromEnvironment("https");
            if (envProxy != null) {
                applyProxyProperties(envProxy);
            }
            return;
        }

        System.setProperty("java.net.useSystemProxies", "false");
        clearSocksProxyProperties();
        System.setProperty("http.proxyHost", config.host());
        System.setProperty("http.proxyPort", Integer.toString(config.port()));
        System.setProperty("https.proxyHost", config.host());
        System.setProperty("https.proxyPort", Integer.toString(config.port()));
    }

    private static void clearManualProxyProperties() {
        System.clearProperty("http.proxyHost");
        System.clearProperty("http.proxyPort");
        System.clearProperty("https.proxyHost");
        System.clearProperty("https.proxyPort");
    }

    private static void clearSocksProxyProperties() {
        System.clearProperty("socksProxyHost");
        System.clearProperty("socksProxyPort");
    }

    private static void applyProxyProperties(ProxyEndpoint endpoint) {
        if (endpoint == null) {
            return;
        }
        if (endpoint.type == Proxy.Type.SOCKS) {
            clearManualProxyProperties();
            System.setProperty("socksProxyHost", endpoint.host);
            System.setProperty("socksProxyPort", Integer.toString(endpoint.port));
            return;
        }

        clearSocksProxyProperties();
        System.setProperty("http.proxyHost", endpoint.host);
        System.setProperty("http.proxyPort", Integer.toString(endpoint.port));
        System.setProperty("https.proxyHost", endpoint.host);
        System.setProperty("https.proxyPort", Integer.toString(endpoint.port));
    }

    private static Config defaultConfig() {
        return new Config(true, true, "", 7890);
    }

    private static ProxyEndpoint resolveProxy(URL url, Config config) {
        if (url == null || config == null || !config.enabled()) {
            return null;
        }

        if (!config.useSystem() && config.hasManualProxy()) {
            return new ProxyEndpoint(Proxy.Type.HTTP, config.host(), config.port());
        }

        if (config.useSystem()) {
            ProxyEndpoint env = detectProxyFromEnvironment(url.getProtocol());
            if (env != null) {
                return env;
            }
            ProxyEndpoint system = detectProxyFromSelector(url);
            if (system != null) {
                return system;
            }
        }
        return null;
    }

    private static ProxyEndpoint detectProxyFromSelector(URL url) {
        try {
            ProxySelector selector = ProxySelector.getDefault();
            if (selector == null) {
                return null;
            }
            URI uri = url.toURI();
            List<Proxy> proxies = selector.select(uri);
            if (proxies == null) {
                return null;
            }
            for (Proxy proxy : proxies) {
                ProxyEndpoint endpoint = fromProxy(proxy);
                if (endpoint != null) {
                    return endpoint;
                }
            }
        } catch (Exception ignored) {
            // Keep silent and fallback to direct connection.
        }
        return null;
    }

    private static ProxyEndpoint fromProxy(Proxy proxy) {
        if (proxy == null || proxy.type() == Proxy.Type.DIRECT) {
            return null;
        }
        SocketAddress address = proxy.address();
        if (!(address instanceof InetSocketAddress)) {
            return null;
        }
        InetSocketAddress inet = (InetSocketAddress) address;
        if (inet.getPort() <= 0 || inet.getPort() > 65535) {
            return null;
        }
        String host = inet.getHostString();
        if (host == null || host.trim().isEmpty()) {
            return null;
        }
        return new ProxyEndpoint(proxy.type(), host.trim(), inet.getPort());
    }

    private static ProxyEndpoint detectProxyFromEnvironment(String protocol) {
        List<String> keys = envKeyOrder(protocol);
        for (String key : keys) {
            String value = System.getenv(key);
            ProxyEndpoint endpoint = parseProxySpec(value);
            if (endpoint != null) {
                return endpoint;
            }
        }
        return null;
    }

    private static List<String> envKeyOrder(String protocol) {
        String p = protocol == null ? "" : protocol.trim().toLowerCase();
        if ("https".equals(p)) {
            return Arrays.asList(
                    "HTTPS_PROXY", "https_proxy",
                    "ALL_PROXY", "all_proxy",
                    "HTTP_PROXY", "http_proxy");
        }
        if ("http".equals(p)) {
            return Arrays.asList(
                    "HTTP_PROXY", "http_proxy",
                    "ALL_PROXY", "all_proxy",
                    "HTTPS_PROXY", "https_proxy");
        }
        return Arrays.asList(
                "ALL_PROXY", "all_proxy",
                "HTTPS_PROXY", "https_proxy",
                "HTTP_PROXY", "http_proxy");
    }

    private static ProxyEndpoint parseProxySpec(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }

        String scheme = "";
        String hostPort = value;
        int schemeIdx = value.indexOf("://");
        if (schemeIdx > 0) {
            scheme = value.substring(0, schemeIdx).trim().toLowerCase();
            hostPort = value.substring(schemeIdx + 3).trim();
        }

        int slash = hostPort.indexOf('/');
        if (slash >= 0) {
            hostPort = hostPort.substring(0, slash).trim();
        }
        int at = hostPort.lastIndexOf('@');
        if (at >= 0) {
            hostPort = hostPort.substring(at + 1).trim();
        }
        if (hostPort.isEmpty()) {
            return null;
        }

        String host;
        int port;
        if (hostPort.startsWith("[")) {
            int end = hostPort.indexOf(']');
            if (end <= 1) {
                return null;
            }
            host = hostPort.substring(1, end).trim();
            if (end + 1 >= hostPort.length() || hostPort.charAt(end + 1) != ':') {
                return null;
            }
            port = parsePort(hostPort.substring(end + 2), -1);
        } else {
            int colon = hostPort.lastIndexOf(':');
            if (colon <= 0 || colon >= hostPort.length() - 1) {
                return null;
            }
            host = hostPort.substring(0, colon).trim();
            port = parsePort(hostPort.substring(colon + 1), -1);
        }

        if (host.isEmpty() || port <= 0 || port > 65535) {
            return null;
        }

        Proxy.Type type = scheme.startsWith("socks") ? Proxy.Type.SOCKS : Proxy.Type.HTTP;
        return new ProxyEndpoint(type, host, port);
    }

    public static final class Config {
        private final boolean enabled;
        private final boolean useSystem;
        private final String host;
        private final int port;

        public Config(boolean enabled, boolean useSystem, String host, int port) {
            this.enabled = enabled;
            this.useSystem = useSystem;
            this.host = host == null ? "" : host.trim();
            this.port = port;
        }

        public boolean enabled() {
            return enabled;
        }

        public boolean useSystem() {
            return useSystem;
        }

        public String host() {
            return host;
        }

        public int port() {
            return port;
        }

        private boolean hasManualProxy() {
            return host != null && !host.trim().isEmpty() && port > 0 && port <= 65535;
        }

        public static Config disabled() {
            return new Config(false, false, "", 7890);
        }
    }

    private static final class ProxyEndpoint {
        private final Proxy.Type type;
        private final String host;
        private final int port;

        private ProxyEndpoint(Proxy.Type type, String host, int port) {
            this.type = type;
            this.host = host;
            this.port = port;
        }
    }

    public static HttpURLConnection openHttpConnection(URL url) throws IOException {
        return openHttpConnection(url, current);
    }

    public static HttpURLConnection openHttpConnection(URL url, Config config) throws IOException {
        ProxyEndpoint endpoint = resolveProxy(url, config);
        if (endpoint != null) {
            Proxy proxy = new Proxy(endpoint.type, new InetSocketAddress(endpoint.host, endpoint.port));
            return (HttpURLConnection) url.openConnection(proxy);
        }
        return (HttpURLConnection) url.openConnection();
    }

    public static String testConnectivityReport(Config rawConfig) {
        Config config = normalize(rawConfig);
        StringBuilder sb = new StringBuilder();
        if (!config.enabled()) {
            sb.append("Proxy disabled");
            return sb.toString();
        }
        if (config.useSystem()) {
            sb.append("Mode: system proxy");
        } else {
            sb.append("Mode: manual proxy ").append(config.host()).append(":").append(config.port());
        }
        sb.append('\n');

        List<String> targets = Arrays.asList(
                "https://api.github.com/",
                "https://api.adoptium.net/v3/info/available_releases",
                "https://nodejs.org/dist/index.json");
        int success = 0;
        for (String target : targets) {
            long startedAt = System.nanoTime();
            HttpURLConnection conn = null;
            try {
                conn = openHttpConnection(new URL(target), config);
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "DevEnvTool/1.0");
                int code = conn.getResponseCode();
                long costMs = (System.nanoTime() - startedAt) / 1_000_000L;
                if (code >= 200 && code < 400) {
                    success++;
                    sb.append("OK   ");
                } else {
                    sb.append("FAIL ");
                }
                sb.append(code).append("  ").append(costMs).append(" ms  ").append(target).append('\n');
            } catch (Exception ex) {
                long costMs = (System.nanoTime() - startedAt) / 1_000_000L;
                sb.append("FAIL ")
                        .append("-")
                        .append("  ")
                        .append(costMs)
                        .append(" ms  ")
                        .append(target)
                        .append(" -> ")
                        .append(simpleMessage(ex))
                        .append('\n');
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }

        sb.append("Summary: ").append(success).append("/").append(targets.size()).append(" targets reachable");
        return sb.toString();
    }

    private static String simpleMessage(Throwable ex) {
        if (ex == null) {
            return "unknown";
        }
        String msg = ex.getMessage();
        if (msg == null || msg.trim().isEmpty()) {
            return ex.getClass().getSimpleName();
        }
        return msg.trim();
    }
}
