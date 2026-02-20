package com.codex.devenv.spi;

import com.codex.devenv.model.VersionItem;
import java.util.List;

public interface VersionProvider {
    List<VersionItem> fetchAllVersions() throws Exception;
}
