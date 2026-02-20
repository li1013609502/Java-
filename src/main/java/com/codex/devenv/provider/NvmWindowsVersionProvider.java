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

public final class NvmWindowsVersionProvider implements VersionProvider {
    private static final String[] RELEASES_APIS = new String[] {
            "https://ghproxy.com/https://api.github.com/repos/coreybutler/nvm-windows/releases?per_page=100&page=",
            "https://mirror.ghproxy.com/https://api.github.com/repos/coreybutler/nvm-windows/releases?per_page=100&page=",
            "https://api.github.com/repos/coreybutler/nvm-windows/releases?per_page=100&page="
    };
    private static final String[] TAGS_APIS = new String[] {
            "https://ghproxy.com/https://api.github.com/repos/coreybutler/nvm-windows/tags?per_page=100&page=",
            "https://mirror.ghproxy.com/https://api.github.com/repos/coreybutler/nvm-windows/tags?per_page=100&page=",
            "https://api.github.com/repos/coreybutler/nvm-windows/tags?per_page=100&page="
    };
    private static final String[] RELEASE_PAGES = new String[] {
            "https://ghproxy.com/https://github.com/coreybutler/nvm-windows/releases?page=",
            "https://github.com/coreybutler/nvm-windows/releases?page="
    };
    private static final String NPM_MIRROR_INDEX = "https://registry.npmmirror.com/-/binary/nvm-windows/";
    private static final Pattern RELEASE_TAG_PATTERN = Pattern.compile(
            "\"tag_name\"\\s*:\\s*\"([^\"]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TAGS_API_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern SETUP_ASSET_PATTERN = Pattern.compile(
            "\"browser_download_url\"\\s*:\\s*\"([^\"]*?/nvm-setup\\.exe)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG_LINK_PATTERN = Pattern.compile(
            "href=\"/coreybutler/nvm-windows/releases/tag/([^\"#?]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSION_DIR_PATTERN = Pattern.compile("([0-9]+\\.[0-9]+\\.[0-9]+)/");
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> items = new LinkedHashMap<String, VersionItem>();
        fetchFromReleasesApis(items);

        if (items.size() < 5) {
            fetchFromTagsApis(items);
        }
        if (items.size() < 5) {
            fetchFromReleasePages(items);
        }
        if (items.size() < 5) {
            fetchFromMirrorIndex(items);
        }

        List<VersionItem> result = new ArrayList<VersionItem>(items.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(normalizeTag(a.version()), normalizeTag(b.version())));
        return result;
    }

    private void fetchFromReleasesApis(Map<String, VersionItem> items) {
        for (String apiBase : RELEASES_APIS) {
            if (items.size() >= 5) {
                return;
            }
            fetchFromReleasesApi(items, apiBase);
        }
    }

    private void fetchFromReleasesApi(Map<String, VersionItem> items, String apiBase) {
        try {
            for (int page = 1; page <= 10; page++) {
                String json = http.get(apiBase + page);
                int found = parseReleaseJsonPage(items, json);
                if (found == 0) {
                    break;
                }
            }
        } catch (Exception ignored) {
            // GitHub API may be blocked or rate-limited.
        }
    }

    private int parseReleaseJsonPage(Map<String, VersionItem> items, String json) {
        int found = 0;
        int from = 0;
        while (from < json.length()) {
            Matcher tagMatcher = RELEASE_TAG_PATTERN.matcher(json);
            tagMatcher.region(from, json.length());
            if (!tagMatcher.find()) {
                break;
            }
            String rawTag = tagMatcher.group(1);
            int blockStart = tagMatcher.end();

            Matcher nextTag = RELEASE_TAG_PATTERN.matcher(json);
            nextTag.region(blockStart, json.length());
            int blockEnd = nextTag.find() ? nextTag.start() : json.length();
            String block = json.substring(blockStart, blockEnd);

            Matcher setupMatcher = SETUP_ASSET_PATTERN.matcher(block);
            if (setupMatcher.find()) {
                String url = setupMatcher.group(1).replace("\\/", "/");
                String version = normalizeTag(rawTag);
                items.putIfAbsent(version, new VersionItem(
                        version,
                        "nvm-windows " + version,
                        url,
                        "GitHub Releases API"));
                found++;
            }
            from = blockEnd;
        }
        return found;
    }

    private void fetchFromTagsApis(Map<String, VersionItem> items) {
        for (String apiBase : TAGS_APIS) {
            if (items.size() >= 5) {
                return;
            }
            fetchFromTagsApi(items, apiBase);
        }
    }

    private void fetchFromTagsApi(Map<String, VersionItem> items, String apiBase) {
        try {
            for (int page = 1; page <= 10; page++) {
                String json = http.get(apiBase + page);
                Matcher matcher = TAGS_API_PATTERN.matcher(json);
                int foundThisPage = 0;
                while (matcher.find()) {
                    String rawTag = matcher.group(1);
                    String version = normalizeTag(rawTag);
                    if (version.isEmpty()) {
                        continue;
                    }
                    String url = "https://github.com/coreybutler/nvm-windows/releases/download/"
                            + rawTag + "/nvm-setup.exe";
                    items.putIfAbsent(version, new VersionItem(
                            version,
                            "nvm-windows " + version,
                            url,
                            "GitHub Tags API"));
                    foundThisPage++;
                }
                if (foundThisPage == 0) {
                    break;
                }
            }
        } catch (Exception ignored) {
            // GitHub tags API may be blocked.
        }
    }

    private void fetchFromReleasePages(Map<String, VersionItem> items) {
        for (String pageBase : RELEASE_PAGES) {
            if (items.size() >= 5) {
                return;
            }
            try {
                for (int page = 1; page <= 10; page++) {
                    String html = http.get(pageBase + page);
                    Matcher matcher = TAG_LINK_PATTERN.matcher(html);
                    int foundThisPage = 0;
                    while (matcher.find()) {
                        String tag = matcher.group(1);
                        String version = normalizeTag(tag);
                        String url = "https://github.com/coreybutler/nvm-windows/releases/download/"
                                + tag + "/nvm-setup.exe";
                        items.putIfAbsent(version, new VersionItem(
                                version,
                                "nvm-windows " + version,
                                url,
                                pageBase.contains("ghproxy") ? "GitHub Releases Mirror Page" : "GitHub Releases Page"));
                        foundThisPage++;
                    }
                    if (foundThisPage == 0) {
                        break;
                    }
                }
            } catch (Exception ignored) {
                // Page parsing can also fail in restricted networks.
            }
        }
    }

    private void fetchFromMirrorIndex(Map<String, VersionItem> items) {
        try {
            String html = http.get(NPM_MIRROR_INDEX);
            Matcher matcher = VERSION_DIR_PATTERN.matcher(html);
            while (matcher.find()) {
                String version = matcher.group(1);
                String url = NPM_MIRROR_INDEX + version + "/nvm-setup.exe";
                items.putIfAbsent(version, new VersionItem(
                        version,
                        "nvm-windows " + version,
                        url,
                        "npmmirror"));
            }
        } catch (Exception ignored) {
            // Mirror index may be unavailable.
        }
    }

    private String normalizeTag(String tag) {
        if (tag == null) {
            return "";
        }
        String t = tag.trim();
        if (t.startsWith("v") || t.startsWith("V")) {
            t = t.substring(1);
        }
        return t;
    }
}
