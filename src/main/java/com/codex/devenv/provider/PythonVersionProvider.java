package com.codex.devenv.provider;

import com.codex.devenv.core.HttpTextClient;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.util.VersionComparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PythonVersionProvider implements VersionProvider {
    private static final String OFFICIAL = "https://www.python.org/ftp/python/";
    private static final String NPM_MIRROR = "https://registry.npmmirror.com/-/binary/python/";
    private static final String HUAWEI_MIRROR = "https://repo.huaweicloud.com/python/";
    private static final String ALIYUN_MIRROR = "https://mirrors.aliyun.com/python-release/";
    private static final String[][] SOURCES = new String[][] {
            {NPM_MIRROR, "npmmirror", "false"},
            {HUAWEI_MIRROR, "huaweicloud", "false"},
            {ALIYUN_MIRROR, "aliyun-mirror", "false"},
            {OFFICIAL, "python.org", "true"}
    };
    private static final Pattern VERSION_DIR_PATTERN = Pattern.compile("href=\"(3\\.[0-9]+\\.[0-9]+)/\"");
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionPick> picks = new LinkedHashMap<String, VersionPick>();
        for (int i = 0; i < SOURCES.length; i++) {
            String base = SOURCES[i][0];
            String sourceName = SOURCES[i][1];
            boolean official = Boolean.parseBoolean(SOURCES[i][2]);
            fetchFromIndex(picks, base, sourceName, official, i);
        }

        List<VersionItem> accepted = new ArrayList<VersionItem>();
        List<VersionItem> fallback = new ArrayList<VersionItem>();
        for (VersionPick pick : picks.values()) {
            if (pick == null || pick.item == null) {
                continue;
            }
            fallback.add(pick.item);
            if (pick.seenOfficial || pick.seenSources >= 2) {
                accepted.add(pick.item);
            }
        }

        List<VersionItem> result = accepted.isEmpty() ? fallback : accepted;
        result.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return result;
    }

    private void fetchFromIndex(
            Map<String, VersionPick> picks,
            String base,
            String source,
            boolean official,
            int priority) {
        try {
            String html = http.getFast(base);
            Matcher matcher = VERSION_DIR_PATTERN.matcher(html);
            Set<String> seenThisSource = new LinkedHashSet<String>();
            while (matcher.find()) {
                String version = matcher.group(1);
                if (!includeVersion(version)) {
                    continue;
                }
                if (!seenThisSource.add(version)) {
                    continue;
                }
                String normalizedBase = base.endsWith("/") ? base : (base + "/");
                String url = normalizedBase + version + "/python-" + version + "-amd64.exe";
                VersionItem item = new VersionItem(version, "Python " + version, url, source);
                VersionPick pick = picks.get(version);
                if (pick == null) {
                    pick = new VersionPick();
                    picks.put(version, pick);
                }
                pick.seenSources++;
                if (official) {
                    pick.seenOfficial = true;
                }
                if (pick.item == null || priority < pick.bestPriority) {
                    pick.item = item;
                    pick.bestPriority = priority;
                }
            }
        } catch (Exception ignored) {
            // Some Python indexes may be unavailable due to network policy.
        }
    }

    private boolean includeVersion(String version) {
        String[] parts = version.split("\\.");
        if (parts.length < 3) {
            return false;
        }
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = Integer.parseInt(parts[1]);
            return major == 3 && minor >= 8 && minor <= 14;
        } catch (Exception ex) {
            return false;
        }
    }

    private static final class VersionPick {
        private VersionItem item;
        private int seenSources;
        private boolean seenOfficial;
        private int bestPriority = Integer.MAX_VALUE;
    }
}
