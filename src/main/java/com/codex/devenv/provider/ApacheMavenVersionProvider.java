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

public final class ApacheMavenVersionProvider implements VersionProvider {
    private static final String[][] SOURCES = new String[][] {
            {"https://mirrors.tuna.tsinghua.edu.cn/apache/maven/maven-3/", "TUNA Mirror"},
            {"https://repo.huaweicloud.com/apache/maven/maven-3/", "Huawei Mirror"},
            {"https://mirrors.aliyun.com/apache/maven/maven-3/", "Aliyun Mirror"},
            {"https://archive.apache.org/dist/maven/maven-3/", "Apache Archive"}
    };
    private static final Pattern VERSION_DIR = Pattern.compile("href=\"(3\\.[0-9]+\\.[0-9]+)/\"");
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> versions = new LinkedHashMap<String, VersionItem>();
        for (String[] source : SOURCES) {
            String base = source[0];
            String sourceName = source[1];
            try {
                String html = http.get(base);
                Matcher matcher = VERSION_DIR.matcher(html);
                while (matcher.find()) {
                    String version = matcher.group(1);
                    String url = base + version + "/binaries/apache-maven-" + version + "-bin.zip";
                    versions.putIfAbsent(version, new VersionItem(
                            version,
                            "Apache Maven " + version,
                            url,
                            sourceName));
                }
            } catch (Exception ignored) {
                // Some sources may be unavailable due to network policy.
            }
        }

        List<VersionItem> result = new ArrayList<VersionItem>(versions.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return result;
    }
}
