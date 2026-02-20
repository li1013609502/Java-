package com.codex.devenv.provider;

import com.codex.devenv.core.HttpTextClient;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.util.VersionComparator;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AdoptiumJdkVersionProvider implements VersionProvider {
    private static final List<Integer> FEATURES = Arrays.asList(8, 11, 17, 21);
    private static final String[] MIRROR_ROOTS = new String[] {
            "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/",
            "https://mirrors.aliyun.com/adoptium/"
    };
    private static final Pattern MIRROR_ZIP_LINK_PATTERN = Pattern.compile("href=\"([^\"]+?\\.zip)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern LINK_PATTERN = Pattern.compile("\"link\"\\s*:\\s*\"([^\"]+?\\.zip)\"");
    private static final Pattern MODERN_VERSION_PATTERN =
            Pattern.compile("_hotspot_([0-9]+(?:\\.[0-9]+)*)(?:_([0-9]+))?\\.zip", Pattern.CASE_INSENSITIVE);
    private static final Pattern JDK8_VERSION_PATTERN =
            Pattern.compile("_hotspot_(8u[0-9]+b[0-9]+)\\.zip", Pattern.CASE_INSENSITIVE);
    private static final Pattern GENERIC_VERSION_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+){1,3}(?:\\+[0-9]+)?)");
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() throws Exception {
        Map<String, VersionItem> items = new LinkedHashMap<>();
        for (int feature : FEATURES) {
            int before = items.size();
            fetchFromMirrorForFeature(items, feature);
            if (items.size() == before) {
                fetchFromOfficialApiForFeature(items, feature);
            }
        }
        List<VersionItem> result = new ArrayList<>(items.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return result;
    }

    private void fetchFromMirrorForFeature(Map<String, VersionItem> items, int feature) {
        for (String root : MIRROR_ROOTS) {
            String featureDir = root + feature + "/jdk/x64/windows/";
            try {
                String html = http.get(featureDir);
                Matcher matcher = MIRROR_ZIP_LINK_PATTERN.matcher(html);
                while (matcher.find()) {
                    String link = matcher.group(1);
                    String downloadUrl = toAbsoluteUrl(featureDir, link);
                    if (!isWindowsJdkZip(downloadUrl)) {
                        continue;
                    }
                    String version = extractVersion(downloadUrl);
                    items.putIfAbsent(version, new VersionItem(
                            version,
                            "Temurin " + version + " (JDK " + feature + ")",
                            downloadUrl,
                            "Adoptium CN Mirror"));
                }
            } catch (Exception ignored) {
                // Mirror may be unavailable, fallback to next source.
            }
        }
    }

    private void fetchFromOfficialApiForFeature(Map<String, VersionItem> items, int feature) {
        for (int page = 0; page < 20; page++) {
            try {
                String url = "https://api.adoptium.net/v3/assets/feature_releases/" + feature
                        + "/ga?architecture=x64&heap_size=normal&image_type=jdk"
                        + "&jvm_impl=hotspot&os=windows&page=" + page + "&page_size=100"
                        + "&project=jdk&sort_method=DATE&sort_order=DESC&vendor=eclipse";
                String json = http.get(url);
                Matcher matcher = LINK_PATTERN.matcher(json);
                int foundThisPage = 0;
                while (matcher.find()) {
                    String downloadUrl = matcher.group(1).replace("\\/", "/");
                    if (!isWindowsJdkZip(downloadUrl)) {
                        continue;
                    }
                    String version = extractVersion(downloadUrl);
                    items.putIfAbsent(version, new VersionItem(
                            version,
                            "Temurin " + version + " (JDK " + feature + ")",
                            downloadUrl,
                            "Adoptium API"));
                    foundThisPage++;
                }
                if (foundThisPage == 0) {
                    break;
                }
            } catch (Exception ignored) {
                // Continue trying next feature line.
                break;
            }
        }
    }

    private boolean isWindowsJdkZip(String link) {
        String lower = link.toLowerCase();
        return lower.endsWith(".zip")
                && lower.contains("windows")
                && (lower.contains("jdk_x64_windows") || lower.contains("jdk_x64"));
    }

    private String extractVersion(String link) {
        String file = filename(link).toLowerCase();

        Matcher jdk8 = JDK8_VERSION_PATTERN.matcher(file);
        if (jdk8.find()) {
            return jdk8.group(1).toUpperCase();
        }

        Matcher modern = MODERN_VERSION_PATTERN.matcher(file);
        if (modern.find()) {
            String base = modern.group(1);
            String build = modern.group(2);
            if (build != null && !build.trim().isEmpty()) {
                return base + "+" + build;
            }
            return base;
        }

        Matcher generic = GENERIC_VERSION_PATTERN.matcher(file);
        if (generic.find()) {
            return generic.group(1);
        }
        return file;
    }

    private String filename(String link) {
        int slash = link.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < link.length()) {
            return link.substring(slash + 1);
        }
        return link;
    }

    private String toAbsoluteUrl(String base, String link) throws Exception {
        if (link == null || link.trim().isEmpty()) {
            return base;
        }
        if (link.startsWith("http://") || link.startsWith("https://")) {
            return link;
        }
        return new URL(new URL(base), link).toString();
    }
}
