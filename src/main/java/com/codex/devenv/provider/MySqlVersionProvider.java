package com.codex.devenv.provider;

import com.codex.devenv.core.HttpTextClient;
import com.codex.devenv.model.VersionItem;
import com.codex.devenv.spi.VersionProvider;
import com.codex.devenv.util.VersionComparator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MySqlVersionProvider implements VersionProvider {
    private static final String[][] MIRROR_DOWNLOAD_ROOTS = new String[][] {
            {"https://repo.huaweicloud.com/mysql/Downloads/", "huaweicloud"},
            {"https://mirrors.aliyun.com/mysql/Downloads/", "aliyun-mirror"},
            {"https://mirrors.cloud.tencent.com/mysql/Downloads/", "tencent-mirror"}
    };
    private static final String[][] OFFICIAL_DOWNLOAD_ROOTS = new String[][] {
            {"https://cdn.mysql.com/Downloads/", "cdn.mysql.com"},
            {"https://archive.mysql.com/Downloads/", "archive.mysql.com"}
    };
    private static final List<String> KNOWN_MAJOR_PAGES = Arrays.asList("9.0", "8.4", "8.3", "8.2", "8.1", "8.0", "5.7", "5.6");
    private static final List<String> KNOWN_FAMILIES = Arrays.asList("9.0", "8.4", "8.3", "8.2", "8.1", "8.0", "5.7", "5.6");
    private static final Pattern ZIP_NAME_PATTERN =
            Pattern.compile("mysql-([0-9]+\\.[0-9]+\\.[0-9]+)-winx64\\.zip", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT_URL_PATTERN = Pattern.compile(
            "(https://dev\\.mysql\\.com/get/Downloads/MySQL-[^\\\"']+?mysql-([0-9]+\\.[0-9]+\\.[0-9]+)-winx64\\.zip)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FAMILY_LINK_PATTERN =
            Pattern.compile("href=\"MySQL-([0-9]+\\.[0-9]+)/?\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEV_MAJOR_LINK_PATTERN =
            Pattern.compile("/downloads/mysql/([0-9]+\\.[0-9]+)\\.html", Pattern.CASE_INSENSITIVE);

    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> all = new LinkedHashMap<String, VersionItem>();

        fetchFromMirrorListings(all);
        if (all.isEmpty()) {
            fetchFromOfficialListings(all);
            fetchFromDevSite(all);
        }

        List<VersionItem> list = new ArrayList<VersionItem>(all.values());
        list.sort((a, b) -> VersionComparator.DESC.compare(a.version(), b.version()));
        return list;
    }

    private void fetchFromDevSite(Map<String, VersionItem> target) {
        for (String major : discoverDevMajorPages()) {
            try {
                String page = "https://dev.mysql.com/downloads/mysql/" + major + ".html";
                String html = http.get(page);
                parseHtmlInto(target, html, "dev.mysql.com");
            } catch (Exception ignored) {
                // dev.mysql.com may return 403 in some networks.
            }
        }
    }

    private void fetchFromMirrorListings(Map<String, VersionItem> target) {
        for (String[] root : MIRROR_DOWNLOAD_ROOTS) {
            fetchFromListingRoot(target, root[0], root[1]);
        }
    }

    private void fetchFromOfficialListings(Map<String, VersionItem> target) {
        for (String[] root : OFFICIAL_DOWNLOAD_ROOTS) {
            fetchFromListingRoot(target, root[0], root[1]);
        }
    }

    private void fetchFromListingRoot(Map<String, VersionItem> target, String downloadsRoot, String sourceName) {
        for (String family : discoverFamiliesFromIndex(downloadsRoot)) {
            fetchFromFamilyIndex(target, downloadsRoot, family, "MySQL-", sourceName);
            fetchFromFamilyIndex(target, downloadsRoot, family, "mysql-", sourceName);
        }
    }

    private void fetchFromFamilyIndex(
            Map<String, VersionItem> target,
            String downloadsRoot,
            String family,
            String prefix,
            String sourceName) {
        try {
            String index = downloadsRoot + prefix + family + "/";
            String html = http.get(index);
            parseZipNamesByFamily(target, html, index, sourceName);
        } catch (Exception ignored) {
            // Listing may be blocked depending on network policy.
        }
    }

    private void parseHtmlInto(Map<String, VersionItem> target, String html, String source) {
        Matcher directUrl = DIRECT_URL_PATTERN.matcher(html);
        while (directUrl.find()) {
            String url = directUrl.group(1);
            String version = directUrl.group(2);
            target.putIfAbsent(version, new VersionItem(
                    version,
                    "MySQL " + version + " (Windows x64 ZIP)",
                    url,
                    source));
        }

        Matcher zipName = ZIP_NAME_PATTERN.matcher(html);
        while (zipName.find()) {
            String version = zipName.group(1);
            String family = familyOf(version);
            if (family == null) {
                continue;
            }
            String url = "https://dev.mysql.com/get/Downloads/MySQL-" + family
                    + "/mysql-" + version + "-winx64.zip";
            target.putIfAbsent(version, new VersionItem(
                    version,
                    "MySQL " + version + " (Windows x64 ZIP)",
                    url,
                    source));
        }
    }

    private void parseZipNamesByFamily(Map<String, VersionItem> target, String html, String familyBaseUrl, String source) {
        Matcher zipName = ZIP_NAME_PATTERN.matcher(html);
        while (zipName.find()) {
            String version = zipName.group(1);
            String url = familyBaseUrl + "mysql-" + version + "-winx64.zip";
            target.putIfAbsent(version, new VersionItem(
                    version,
                    "MySQL " + version + " (Windows x64 ZIP)",
                    url,
                    source));
        }
    }

    private String familyOf(String version) {
        String[] parts = version.split("\\.");
        if (parts.length >= 2) {
            return parts[0] + "." + parts[1];
        }
        return null;
    }

    private List<String> discoverFamiliesFromIndex(String rootUrl) {
        Map<String, String> families = new LinkedHashMap<String, String>();
        for (String known : KNOWN_FAMILIES) {
            families.put(known, known);
        }
        try {
            String html = http.get(rootUrl);
            Matcher matcher = FAMILY_LINK_PATTERN.matcher(html);
            while (matcher.find()) {
                String family = matcher.group(1);
                if (!families.containsKey(family)) {
                    families.put(family, family);
                }
            }
        } catch (Exception ignored) {
            // Ignore unavailable source and keep existing families.
        }
        return new ArrayList<String>(families.values());
    }

    private List<String> discoverDevMajorPages() {
        Map<String, String> pages = new LinkedHashMap<String, String>();
        for (String known : KNOWN_MAJOR_PAGES) {
            pages.put(known, known);
        }
        try {
            String html = http.get("https://dev.mysql.com/downloads/mysql/");
            Matcher matcher = DEV_MAJOR_LINK_PATTERN.matcher(html);
            while (matcher.find()) {
                String major = matcher.group(1);
                if (!pages.containsKey(major)) {
                    pages.put(major, major);
                }
            }
        } catch (Exception ignored) {
            // dev.mysql.com may be blocked by network policy.
        }
        return new ArrayList<String>(pages.values());
    }
}
