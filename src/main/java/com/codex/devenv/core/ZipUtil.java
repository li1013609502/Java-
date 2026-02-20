package com.codex.devenv.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ZipUtil {
    private ZipUtil() {
    }

    public static void unzip(Path zip, Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        try (ZipFile zipFile = new ZipFile(zip.toFile())) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                Path output = safeResolve(targetDir, entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(output);
                } else {
                    Files.createDirectories(output.getParent());
                    try (InputStream in = zipFile.getInputStream(entry)) {
                        Files.copy(in, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }

    private static Path safeResolve(Path targetDir, String entryName) {
        Path out = targetDir.resolve(entryName).normalize();
        if (!out.startsWith(targetDir.normalize())) {
            throw new IllegalStateException("检测到 ZipSlip 风险条目: " + entryName);
        }
        return out;
    }
}
