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

public final class DockerDesktopVersionProvider implements VersionProvider {
    private static final String[][] APPCASTS = new String[][] {
            {"https://ghproxy.com/https://desktop.docker.com/win/main/amd64/appcast.xml", "Docker appcast mirror"},
            {"https://mirror.ghproxy.com/https://desktop.docker.com/win/main/amd64/appcast.xml", "Docker appcast mirror"},
            {"https://desktop.docker.com/win/main/amd64/appcast.xml", "Docker appcast"}
    };
    private static final Pattern ITEM_PATTERN = Pattern.compile("<item[\\s\\S]*?</item>", Pattern.CASE_INSENSITIVE);
    private static final Pattern URL_PATTERN =
            Pattern.compile("<enclosure[^>]*\\burl\\s*=\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_URL_PATTERN =
            Pattern.compile("<link>([^<]*Docker(?:%20|\\s)Desktop(?:%20|\\s)Installer\\.exe[^<]*)</link>", Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSION_ATTR_PATTERN =
            Pattern.compile("sparkle:shortVersionString\\s*=\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSION_TAG_PATTERN =
            Pattern.compile("<sparkle:shortVersionString>([^<]+)</sparkle:shortVersionString>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_VERSION_PATTERN =
            Pattern.compile("<title>[^<]*?([0-9]+\\.[0-9]+\\.[0-9]+)[^<]*</title>", Pattern.CASE_INSENSITIVE);
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> items = new LinkedHashMap<String, VersionItem>();
        for (String[] source : APPCASTS) {
            String appcastUrl = source[0];
            String sourceName = source[1];
            try {
                String xml = http.get(appcastUrl);
                Matcher itemMatcher = ITEM_PATTERN.matcher(xml);
                while (itemMatcher.find()) {
                    String item = itemMatcher.group();
                    String version = detectVersion(item);
                    String url = detectUrl(item);
                    if (version == null || version.trim().isEmpty() || url == null || url.trim().isEmpty()) {
                        continue;
                    }
                    items.putIfAbsent(version, new VersionItem(
                            version,
                            "Docker Desktop " + version,
                            decodeXml(url),
                            sourceName));
                }
            } catch (Exception ignored) {
                // appcast may be blocked by network policy.
            }
        }

        List<VersionItem> result = new ArrayList<VersionItem>(items.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return result;
    }

    private String detectVersion(String item) {
        Matcher attr = VERSION_ATTR_PATTERN.matcher(item);
        if (attr.find()) {
            return attr.group(1).trim();
        }
        Matcher tag = VERSION_TAG_PATTERN.matcher(item);
        if (tag.find()) {
            return tag.group(1).trim();
        }
        Matcher title = TITLE_VERSION_PATTERN.matcher(item);
        if (title.find()) {
            return title.group(1).trim();
        }
        return null;
    }

    private String detectUrl(String item) {
        Matcher url = URL_PATTERN.matcher(item);
        if (url.find()) {
            return url.group(1).trim();
        }
        Matcher link = TITLE_URL_PATTERN.matcher(item);
        if (link.find()) {
            return link.group(1).trim();
        }
        return null;
    }

    private String decodeXml(String raw) {
        return raw.replace("&amp;", "&");
    }
}
