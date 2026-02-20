package com.codex.devenv.provider;

import com.codex.devenv.core.HttpTextClient;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.util.VersionComparator;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PostgreSqlVersionProvider implements VersionProvider {
    private static final String[] MIRROR_SOURCE_INDEXES = new String[] {
            "https://mirrors.tuna.tsinghua.edu.cn/postgresql/source/",
            "https://mirrors.aliyun.com/postgresql/source/",
            "https://repo.huaweicloud.com/postgresql/source/",
            "https://mirrors.cloud.tencent.com/postgresql/source/"
    };
    private static final String[] OFFICIAL_PAGES = new String[] {
            "https://www.enterprisedb.com/download-postgresql-binaries",
            "https://www.enterprisedb.com/download-postgresql-binaries-archive"
    };
    private static final String OFFICIAL_LISTING = "https://get.enterprisedb.com/postgresql/";
    private static final Pattern WINDOWS_ZIP = Pattern.compile(
            "(https://[^\\\"']+?postgresql-([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)-([0-9]+)-windows-x64-binaries\\.zip)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GET_EDB_ZIP = Pattern.compile(
            "(https://get\\.enterprisedb\\.com/postgresql/postgresql-([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)-([0-9]+)-windows-x64-binaries\\.zip)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MIRROR_DIR_VERSION = Pattern.compile(
            "href=\"v?([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)/?\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MIRROR_TARBALL_VERSION = Pattern.compile(
            "postgresql-([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)\\.tar\\.(?:gz|bz2|xz)",
            Pattern.CASE_INSENSITIVE);
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> versions = new LinkedHashMap<String, VersionItem>();
        Set<String> mirrorVersions = discoverFromMirrors();
        if (!mirrorVersions.isEmpty()) {
            for (String version : mirrorVersions) {
                putWithBuild(versions, version, "1", "CN Mirror Version Index");
            }
        } else {
            fetchFromOfficial(versions);
        }

        List<VersionItem> list = new ArrayList<VersionItem>(versions.values());
        list.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return list;
    }

    private Set<String> discoverFromMirrors() {
        Set<String> versions = new LinkedHashSet<String>();
        for (String indexUrl : MIRROR_SOURCE_INDEXES) {
            try {
                String html = http.get(indexUrl);
                collectMirrorVersions(versions, html);
            } catch (Exception ignored) {
                // Mirror index may be blocked in some networks.
            }
        }
        return versions;
    }

    private void collectMirrorVersions(Set<String> target, String html) {
        Matcher dirMatcher = MIRROR_DIR_VERSION.matcher(html);
        while (dirMatcher.find()) {
            target.add(dirMatcher.group(1));
        }
        Matcher tarMatcher = MIRROR_TARBALL_VERSION.matcher(html);
        while (tarMatcher.find()) {
            target.add(tarMatcher.group(1));
        }
    }

    private void fetchFromOfficial(Map<String, VersionItem> versions) {
        for (String pageUrl : OFFICIAL_PAGES) {
            try {
                String html = http.get(pageUrl);
                parseInto(versions, html, "EDB Binaries");
            } catch (Exception ignored) {
                // Some EDB pages may be blocked by network policy.
            }
        }
        try {
            String listing = http.get(OFFICIAL_LISTING);
            parseInto(versions, listing, "get.enterprisedb.com");
        } catch (Exception ignored) {
            // Directory listing may be blocked.
        }
    }

    private void parseInto(Map<String, VersionItem> versions, String html, String source) {
        Matcher matcher = WINDOWS_ZIP.matcher(html);
        while (matcher.find()) {
            String link = matcher.group(1).replace("\\/", "/");
            String version = matcher.group(2);
            String build = matcher.group(3);
            put(versions, version, build, link, source);
        }

        Matcher direct = GET_EDB_ZIP.matcher(html);
        while (direct.find()) {
            String link = direct.group(1).replace("\\/", "/");
            String version = direct.group(2);
            String build = direct.group(3);
            put(versions, version, build, link, source);
        }
    }

    private void putWithBuild(Map<String, VersionItem> versions, String version, String build, String source) {
        String link = "https://get.enterprisedb.com/postgresql/postgresql-"
                + version + "-" + build + "-windows-x64-binaries.zip";
        put(versions, version, build, link, source);
    }

    private void put(Map<String, VersionItem> versions, String version, String build, String link, String source) {
        String key = version + "-" + build;
        versions.putIfAbsent(key, new VersionItem(
                version,
                "PostgreSQL " + version + " (build " + build + ")",
                link,
                source));
    }
}
