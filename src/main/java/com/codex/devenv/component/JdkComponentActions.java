package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.ZipUtil;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VerifyResult;
import com.codex.devenv.spi.Configurator;
import com.codex.devenv.spi.Installer;
import com.codex.devenv.spi.Verifier;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JdkComponentActions implements Installer, Configurator, Verifier {
    private static final Pattern MODERN_VERSION_PATTERN = Pattern.compile("^\\d+(?:\\.\\d+)+(?:\\+\\d+)?$");
    private static final Pattern FEATURE_PREFIX_PATTERN = Pattern.compile("^(\\d+)");
    private static final Pattern TEMURIN_REPO_FEATURE =
            Pattern.compile("/temurin([0-9]+)-binaries/", Pattern.CASE_INSENSITIVE);
    private static final Pattern TEMURIN_FILE_FEATURE =
            Pattern.compile("^OpenJDK([0-9]+)U-jdk_x64_windows_hotspot_.*\\.zip$", Pattern.CASE_INSENSITIVE);
    private final Downloader downloader;
    private final EnvManagerWindows env;
    private final CommandRunner runner;

    public JdkComponentActions(Downloader downloader, EnvManagerWindows env, CommandRunner runner) {
        this.downloader = downloader;
        this.env = env;
        this.runner = runner;
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        ctx.log("Step Download");
        Path installDir = Paths.get(ctx.getRequired("installDir"));
        String url = ctx.getRequired("downloadUrl");
        String version = ctx.getRequired("version");
        Path zip = ctx.workspace().resolve(".cache").resolve("jdk-" + version + ".zip");
        List<String> urls = buildDownloadCandidates(version, url);
        ctx.log("JDK download candidates: " + urls.size());
        for (int i = 0; i < urls.size(); i++) {
            ctx.log("JDK candidate " + (i + 1) + ": " + urls.get(i));
        }
        downloader.download(urls, zip, pct -> ctx.progress(10 + (int) (pct * 0.45)), ctx::status);

        ctx.log("Step Install");
        if (Files.exists(installDir)) {
            ctx.log("Install directory exists and will be reused: " + installDir);
        }
        ZipUtil.unzip(zip, installDir);
        InstallLayoutUtil.flattenSingleRoot(installDir);
        Path resolvedHome = resolveJdkHome(installDir);
        if (!resolvedHome.toAbsolutePath().normalize().equals(installDir.toAbsolutePath().normalize())) {
            ctx.log("Detected JDK home: " + resolvedHome);
        }
        ctx.put("resolvedHome", resolvedHome.toString());
        ctx.progress(65);
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        ctx.log("Step Configure");
        String home = ctx.get("resolvedHome");
        if (home == null || home.trim().isEmpty()) {
            home = detectJdkHomeFromContext(ctx);
        }
        if (Boolean.parseBoolean(ctx.get("setJavaHome"))) {
            env.setUserEnv("JAVA_HOME", home, ctx);
        }
        if (Boolean.parseBoolean(ctx.get("appendPath"))) {
            if (Boolean.parseBoolean(ctx.get("setJavaHome"))) {
                env.appendUserPath("%JAVA_HOME%\\bin", ctx);
            } else {
                env.appendUserPath(home + "\\bin", ctx);
            }
        }
        ctx.progress(85);
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        ctx.log("Step Verify");
        String home = ctx.get("resolvedHome");
        if (home == null || home.trim().isEmpty()) {
            home = detectJdkHomeFromContext(ctx);
        }
        List<String> cmd;
        if (home != null && !home.trim().isEmpty()) {
            Path javaExe = Paths.get(home).resolve("bin").resolve("java.exe");
            cmd = Arrays.asList(javaExe.toString(), "-version");
        } else {
            cmd = Arrays.asList("java", "-version");
        }
        runner.runChecked(cmd, null, Duration.ofSeconds(20), ctx::log);
        return VerifyResult.ok(I18n.t("verify.success", "JDK"));
    }

    private List<String> buildDownloadCandidates(String version, String primaryUrl) {
        Set<String> urls = new LinkedHashSet<String>();
        if (primaryUrl != null && !primaryUrl.trim().isEmpty()) {
            String trimmed = primaryUrl.trim();
            String mirror = buildTemurinMirrorUrl(trimmed);
            if (mirror != null) {
                urls.add(mirror);
            }
            urls.add(trimmed);
        }

        String normalized = normalizeVersion(version);
        if (MODERN_VERSION_PATTERN.matcher(normalized).matches()) {
            urls.add("https://api.adoptium.net/v3/binary/version/jdk-" + normalized
                    + "/windows/x64/jdk/hotspot/normal/eclipse?project=jdk");
        }

        int feature = detectFeature(version);
        if (feature > 0) {
            urls.add("https://api.adoptium.net/v3/binary/latest/" + feature
                    + "/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk");
        }
        return new ArrayList<String>(urls);
    }

    private String buildTemurinMirrorUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            return null;
        }
        if (!rawUrl.startsWith("https://github.com/adoptium/") || rawUrl.indexOf("/releases/download/") < 0) {
            return null;
        }

        String fileName = extractFileName(rawUrl);
        if (fileName == null || fileName.trim().isEmpty()) {
            return null;
        }

        String feature = detectTemurinFeature(rawUrl, fileName);
        if (feature == null || feature.trim().isEmpty()) {
            return null;
        }
        return "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/"
                + feature
                + "/jdk/x64/windows/"
                + fileName;
    }

    private String detectTemurinFeature(String rawUrl, String fileName) {
        Matcher repo = TEMURIN_REPO_FEATURE.matcher(rawUrl);
        if (repo.find()) {
            return repo.group(1);
        }
        Matcher file = TEMURIN_FILE_FEATURE.matcher(fileName);
        if (file.matches()) {
            return file.group(1);
        }
        return null;
    }

    private String extractFileName(String rawUrl) {
        int slash = rawUrl.lastIndexOf('/');
        String file = slash >= 0 && slash + 1 < rawUrl.length() ? rawUrl.substring(slash + 1) : rawUrl;
        int q = file.indexOf('?');
        if (q >= 0) {
            file = file.substring(0, q);
        }
        int f = file.indexOf('#');
        if (f >= 0) {
            file = file.substring(0, f);
        }
        try {
            return URLDecoder.decode(file, "UTF-8");
        } catch (Exception ignored) {
            return file;
        }
    }

    private String normalizeVersion(String version) {
        if (version == null) {
            return "";
        }
        String v = version.trim();
        if (v.startsWith("jdk-")) {
            return v.substring("jdk-".length());
        }
        return v;
    }

    private int detectFeature(String version) {
        if (version == null) {
            return -1;
        }
        String v = version.trim().toLowerCase();
        if (v.startsWith("8u")) {
            return 8;
        }

        Matcher matcher = FEATURE_PREFIX_PATTERN.matcher(v);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }
        return -1;
    }

    private String detectJdkHomeFromContext(TaskContext ctx) {
        String installDir = ctx.get("installDir");
        if (installDir == null || installDir.trim().isEmpty()) {
            return "";
        }
        Path home = resolveJdkHome(Paths.get(installDir));
        return home.toString();
    }

    private Path resolveJdkHome(Path installDir) {
        if (installDir == null) {
            return null;
        }
        if (isJdkHome(installDir)) {
            return installDir;
        }
        try (Stream<Path> level1 = Files.list(installDir)) {
            Path[] dirs = level1.filter(Files::isDirectory).toArray(Path[]::new);
            for (Path dir : dirs) {
                if (isJdkHome(dir)) {
                    return dir;
                }
            }
        } catch (Exception ignored) {
            // Fallback to installDir.
        }
        return installDir;
    }

    private boolean isJdkHome(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        Path javaExe = dir.resolve("bin").resolve("java.exe");
        return Files.exists(javaExe);
    }
}

