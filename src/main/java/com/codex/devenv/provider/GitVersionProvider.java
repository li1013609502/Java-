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

public final class GitVersionProvider implements VersionProvider {
    private static final int TARGET_ITEMS = 25;
    private static final int MAX_API_PAGES = 3;
    private static final int MAX_HTML_PAGES = 2;
    private static final String[] RELEASES_APIS = new String[] {
            "https://ghproxy.com/https://api.github.com/repos/git-for-windows/git/releases?per_page=100&page=",
            "https://mirror.ghproxy.com/https://api.github.com/repos/git-for-windows/git/releases?per_page=100&page=",
            "https://api.github.com/repos/git-for-windows/git/releases?per_page=100&page="
    };
    private static final String[] TAGS_APIS = new String[] {
            "https://ghproxy.com/https://api.github.com/repos/git-for-windows/git/tags?per_page=100&page=",
            "https://mirror.ghproxy.com/https://api.github.com/repos/git-for-windows/git/tags?per_page=100&page=",
            "https://api.github.com/repos/git-for-windows/git/tags?per_page=100&page="
    };
    private static final String[] RELEASE_PAGES = new String[] {
            "https://ghproxy.com/https://github.com/git-for-windows/git/releases?page=",
            "https://github.com/git-for-windows/git/releases?page="
    };
    private static final Pattern RELEASE_TAG_PATTERN = Pattern.compile(
            "\"tag_name\"\\s*:\\s*\"([^\"]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TAGS_API_PATTERN = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern INSTALLER_ASSET_PATTERN = Pattern.compile(
            "\"browser_download_url\"\\s*:\\s*\"([^\"]*?/Git-[^\"]*?-64-bit\\.exe)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG_LINK_PATTERN =
            Pattern.compile("href=\"/git-for-windows/git/releases/tag/([^\"#?]+)\"", Pattern.CASE_INSENSITIVE);
    private final HttpTextClient http = new HttpTextClient();

    @Override
    public List<VersionItem> fetchAllVersions() {
        Map<String, VersionItem> items = new LinkedHashMap<String, VersionItem>();
        fetchFromReleasesApis(items);

        if (items.size() < TARGET_ITEMS) {
            fetchFromTagsApis(items);
        }
        if (items.size() < TARGET_ITEMS) {
            fetchFromReleasePages(items);
        }

        List<VersionItem> result = new ArrayList<VersionItem>(items.values());
        result.sort((a, b) -> VersionComparator.DESC.compare(normalizeTag(a.version()), normalizeTag(b.version())));
        return result;
    }

    private void fetchFromReleasesApis(Map<String, VersionItem> items) {
        for (String apiBase : RELEASES_APIS) {
            if (items.size() >= TARGET_ITEMS) {
                return;
            }
            fetchFromReleasesApi(items, apiBase);
        }
    }

    private void fetchFromReleasesApi(Map<String, VersionItem> items, String apiBase) {
        try {
            for (int page = 1; page <= MAX_API_PAGES; page++) {
                if (items.size() >= TARGET_ITEMS) {
                    break;
                }
                String json = http.getFast(apiBase + page);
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

            Matcher installerMatcher = INSTALLER_ASSET_PATTERN.matcher(block);
            if (installerMatcher.find()) {
                String cleanedTag = stripLeadingV(rawTag);
                String displayVersion = normalizeTag(cleanedTag);
                String url = installerMatcher.group(1).replace("\\/", "/");
                items.putIfAbsent(cleanedTag, new VersionItem(
                        cleanedTag,
                        "Git " + displayVersion + " (installer)",
                        url,
                        "GitHub Releases API"));
                found++;
                if (items.size() >= TARGET_ITEMS) {
                    return found;
                }
            }
            from = blockEnd;
        }
        return found;
    }

    private void fetchFromTagsApis(Map<String, VersionItem> items) {
        for (String apiBase : TAGS_APIS) {
            if (items.size() >= TARGET_ITEMS) {
                return;
            }
            fetchFromTagsApi(items, apiBase);
        }
    }

    private void fetchFromTagsApi(Map<String, VersionItem> items, String apiBase) {
        try {
            for (int page = 1; page <= MAX_API_PAGES; page++) {
                if (items.size() >= TARGET_ITEMS) {
                    break;
                }
                String json = http.getFast(apiBase + page);
                Matcher matcher = TAGS_API_PATTERN.matcher(json);
                int foundThisPage = 0;
                while (matcher.find()) {
                    String rawTag = matcher.group(1);
                    String cleanedTag = stripLeadingV(rawTag);
                    if (cleanedTag.isEmpty()) {
                        continue;
                    }
                    String displayVersion = normalizeTag(cleanedTag);
                    String downloadTag = rawTag.startsWith("v") ? rawTag : ("v" + rawTag);
                    String url = "https://github.com/git-for-windows/git/releases/download/"
                            + downloadTag + "/Git-" + displayVersion + "-64-bit.exe";
                    items.putIfAbsent(cleanedTag, new VersionItem(
                            cleanedTag,
                            "Git " + displayVersion + " (installer)",
                            url,
                            "GitHub Tags API"));
                    foundThisPage++;
                    if (items.size() >= TARGET_ITEMS) {
                        break;
                    }
                }
                if (foundThisPage == 0) {
                    break;
                }
            }
        } catch (Exception ignored) {
            // GitHub tags API may also be blocked.
        }
    }

    private String normalizeTag(String tag) {
        if (tag == null) {
            return "";
        }
        String value = stripLeadingV(tag);
        int idx = value.indexOf(".windows.");
        if (idx > 0) {
            return value.substring(0, idx);
        }
        return value;
    }

    private String stripLeadingV(String tag) {
        if (tag == null) {
            return "";
        }
        String t = tag.trim();
        if (t.startsWith("v") || t.startsWith("V")) {
            return t.substring(1);
        }
        return t;
    }

    private void fetchFromReleasePages(Map<String, VersionItem> items) {
        for (String pageBase : RELEASE_PAGES) {
            if (items.size() >= TARGET_ITEMS) {
                return;
            }
            try {
                for (int page = 1; page <= MAX_HTML_PAGES; page++) {
                    if (items.size() >= TARGET_ITEMS) {
                        break;
                    }
                    String html = http.getFast(pageBase + page);
                    Matcher matcher = TAG_LINK_PATTERN.matcher(html);
                    int foundThisPage = 0;
                    while (matcher.find()) {
                        String rawTag = matcher.group(1);
                        String cleanedTag = stripLeadingV(rawTag);
                        String displayVersion = normalizeTag(cleanedTag);
                        String downloadTag = rawTag.startsWith("v") ? rawTag : ("v" + rawTag);
                        String url = "https://github.com/git-for-windows/git/releases/download/"
                                + downloadTag + "/Git-" + displayVersion + "-64-bit.exe";
                        items.putIfAbsent(cleanedTag, new VersionItem(
                                cleanedTag,
                                "Git " + displayVersion + " (installer)",
                                url,
                                pageBase.contains("ghproxy") ? "GitHub Releases Mirror Page" : "GitHub Releases Page"));
                        foundThisPage++;
                        if (items.size() >= TARGET_ITEMS) {
                            break;
                        }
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
}
