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

public final class NodeJsVersionProvider implements VersionProvider {
    private static final String[][] SOURCES = new String[][] {
            {"https://registry.npmmirror.com/-/binary/node/index.json", "https://registry.npmmirror.com/-/binary/node/", "npmmirror"},
            {"https://mirrors.aliyun.com/nodejs-release/index.json", "https://mirrors.aliyun.com/nodejs-release/", "aliyun-mirror"},
            {"https://nodejs.org/dist/index.json", "https://nodejs.org/dist/", "nodejs.org"}
    };
    private static final Pattern VERSION_PATTERN = Pattern.compile("\"version\"\\s*:\\s*\"v([0-9]+\\.[0-9]+\\.[0-9]+)\"");
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> items = new LinkedHashMap<String, VersionItem>();
        for (String[] source : SOURCES) {
            String indexUrl = source[0];
            String distBase = source[1];
            String sourceName = source[2];
            try {
                String json = http.get(indexUrl);
                Matcher matcher = VERSION_PATTERN.matcher(json);
                while (matcher.find()) {
                    String version = matcher.group(1);
                    if (items.containsKey(version)) {
                        continue;
                    }
                    String url = distBase + "v" + version + "/node-v" + version + "-win-x64.zip";
                    items.put(version, new VersionItem(version, "Node.js " + version, url, sourceName));
                }
            } catch (Exception ignored) {
                // One of the indexes may be unavailable due to network policy.
            }
        }
        List<VersionItem> result = new ArrayList<VersionItem>(items.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return result;
    }
}
