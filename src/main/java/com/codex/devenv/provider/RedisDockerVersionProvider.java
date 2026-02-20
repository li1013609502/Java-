package com.codex.devenv.provider;

import com.codex.devenv.core.HttpTextClient;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.util.VersionComparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RedisDockerVersionProvider implements VersionProvider {
    private static final String[][] MIRROR_INDEXES = new String[][] {
            {"https://repo.huaweicloud.com/redis/", "huaweicloud"},
            {"https://mirrors.aliyun.com/redis/", "aliyun-mirror"},
            {"https://mirrors.cloud.tencent.com/redis/", "tencent-mirror"},
            {"https://mirrors.tuna.tsinghua.edu.cn/redis/", "tuna-mirror"}
    };
    private static final String[][] APIS = new String[][] {
            {"https://registry.hub.docker.com/v2/repositories/library/redis/tags?page_size=100&page=", "Docker Hub Registry API"},
            {"https://hub.docker.com/v2/repositories/library/redis/tags?page_size=100&page=", "Docker Hub API"}
    };
    private static final Pattern TAG_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PURE_VERSION_PATTERN = Pattern.compile("^\\d+(?:\\.\\d+){0,2}$");
    private static final Pattern MIRROR_TARBALL_PATTERN =
            Pattern.compile("redis-([0-9]+\\.[0-9]+\\.[0-9]+)\\.tar\\.gz", Pattern.CASE_INSENSITIVE);
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> items = new LinkedHashMap<String, VersionItem>();
        fetchFromMirrors(items);
        if (items.isEmpty()) {
            for (String[] source : APIS) {
                fetchFromApi(items, source[0], source[1]);
            }
        }

        List<VersionItem> result = new ArrayList<VersionItem>(items.values());
        result.sort((a, b) -> compareTag(a.version(), b.version()));
        return result;
    }

    private boolean includeTag(String tag) {
        if (tag == null || tag.trim().isEmpty()) {
            return false;
        }
        String t = tag.trim().toLowerCase();
        if ("latest".equals(t)) {
            return true;
        }
        return PURE_VERSION_PATTERN.matcher(t).matches();
    }

    private int compareTag(String a, String b) {
        if ("latest".equalsIgnoreCase(a)) {
            return -1;
        }
        if ("latest".equalsIgnoreCase(b)) {
            return 1;
        }
        int cmp = VersionComparator.DESC.compare(a, b);
        if (cmp != 0) {
            return cmp;
        }
        return b.compareTo(a);
    }

    private void fetchFromMirrors(Map<String, VersionItem> target) {
        for (String[] mirror : MIRROR_INDEXES) {
            String url = mirror[0];
            String sourceName = mirror[1];
            try {
                String html = http.get(url);
                Matcher matcher = MIRROR_TARBALL_PATTERN.matcher(html);
                while (matcher.find()) {
                    String version = matcher.group(1);
                    putDockerTag(target, version, sourceName);
                }
            } catch (Exception ignored) {
                // Mirror index may be blocked.
            }
        }
    }

    private void putDockerTag(Map<String, VersionItem> target, String tag, String sourceName) {
        if (!includeTag(tag)) {
            return;
        }
        String key = "redis:" + tag;
        target.putIfAbsent(key, new VersionItem(
                tag,
                "redis:" + tag,
                "docker-image://redis:" + tag,
                sourceName));
    }

    private void fetchFromApi(Map<String, VersionItem> target, String baseApi, String sourceName) {
        try {
            for (int page = 1; page <= 20; page++) {
                String json = http.get(baseApi + page);
                Matcher matcher = TAG_PATTERN.matcher(json);
                int foundThisPage = 0;
                while (matcher.find()) {
                    String tag = matcher.group(1);
                    if (!includeTag(tag)) {
                        continue;
                    }
                    putDockerTag(target, tag, sourceName);
                    foundThisPage++;
                }
                if (foundThisPage == 0 || json.indexOf("\"next\": null") >= 0) {
                    break;
                }
            }
        } catch (Exception ignored) {
            // One of Docker Hub endpoints may be blocked.
        }
    }
}
