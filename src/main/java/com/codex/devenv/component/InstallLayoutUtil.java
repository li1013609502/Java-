package com.codex.devenv.component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class InstallLayoutUtil {
    private InstallLayoutUtil() {
    }

    static Path flattenSingleRoot(Path installDir) throws IOException {
        List<Path> children;
        try (Stream<Path> stream = Files.list(installDir)) {
            children = stream.collect(Collectors.toList());
        }
        if (children.size() != 1 || !Files.isDirectory(children.get(0))) {
            return installDir;
        }

        Path onlyDir = children.get(0);
        List<Path> nestedChildren;
        try (Stream<Path> nested = Files.list(onlyDir)) {
            nestedChildren = nested.collect(Collectors.toList());
        }
        for (Path child : nestedChildren) {
            Files.move(child, installDir.resolve(child.getFileName()));
        }
        Files.deleteIfExists(onlyDir);
        return installDir;
    }
}
