package com.codex.devenv.provider;

import com.codex.devenv.core.HttpTextClient;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.util.VersionComparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NginxVersionProvider implements VersionProvider {
    private static final String[][] SOURCES = new String[][] {
            {"https://repo.huaweicloud.com/nginx/", "huaweicloud"},
            {"https://mirrors.aliyun.com/nginx/", "aliyun-mirror"},
            {"https://mirrors.cloud.tencent.com/nginx/", "tencent-mirror"},
            {"https://nginx.org/download/", "nginx.org"}
    };
    private static final Pattern ZIP_LINK_PATTERN =
            Pattern.compile("href=\"([^\"]*?nginx-([0-9]+\\.[0-9]+\\.[0-9]+)\\.zip)\"", Pattern.CASE_INSENSITIVE);
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> items = new LinkedHashMap<String, VersionItem>();
        for (String[] source : SOURCES) {
            String base = source[0];
            String sourceName = source[1];
            try {
                String html = http.get(base);
                Matcher matcher = ZIP_LINK_PATTERN.matcher(html);
                while (matcher.find()) {
                    String file = matcher.group(1);
                    String version = matcher.group(2);
                    String url = toAbsoluteUrl(base, file);
                    items.putIfAbsent(version, new VersionItem(version, "nginx " + version, url, sourceName));
                }
            } catch (Exception ignored) {
                // Some sources may be unavailable due to network policy.
            }
        }

        List<VersionItem> result = new ArrayList<VersionItem>(items.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return result;
    }

    private String toAbsoluteUrl(String base, String link) throws Exception {
        if (link == null || link.trim().isEmpty()) {
            return base;
        }
        if (link.startsWith("http://") || link.startsWith("https://")) {
            return link;
        }
        URL baseUrl = new URL(base);
        return new URL(baseUrl, link).toString();
    }
}
