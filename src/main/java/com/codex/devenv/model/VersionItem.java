package com.codex.devenv.model;

import java.util.Objects;

public final class VersionItem {
    private final String version;
    private final String display;
    private final String downloadUrl;
    private final String source;

    public VersionItem(String version, String display, String downloadUrl, String source) {
        this.version = version;
        this.display = display;
        this.downloadUrl = downloadUrl;
        this.source = source;
    }

    public String version() {
        return version;
    }

    public String display() {
        return display;
    }

    public String downloadUrl() {
        return downloadUrl;
    }

    public String source() {
        return source;
    }

    @Override
    public String toString() {
        return display;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof VersionItem)) {
            return false;
        }
        VersionItem that = (VersionItem) o;
        return Objects.equals(version, that.version) && Objects.equals(downloadUrl, that.downloadUrl);
    }

    @Override
    public int hashCode() {
        return Objects.hash(version, downloadUrl);
    }
}
