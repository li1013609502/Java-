package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.PrerequisiteChecker;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.WindowsSignatureUtil;
import com.codex.devenv.core.ZipUtil;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VerifyResult;
import com.codex.devenv.spi.Configurator;
import com.codex.devenv.spi.Installer;
import com.codex.devenv.spi.Verifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class GitComponentActions implements Installer, Configurator, Verifier {
    private static final String[] COMMON_GIT_HOMES = new String[] {
            "C:\\Program Files\\Git",
            "C:\\Program Files (x86)\\Git"
    };

    private final Downloader downloader;
    private final CommandRunner runner;
    private final EnvManagerWindows env;
    private final PrerequisiteChecker checker;

    public GitComponentActions(Downloader downloader, CommandRunner runner, EnvManagerWindows env) {
        this.downloader = downloader;
        this.runner = runner;
        this.env = env;
        this.checker = new PrerequisiteChecker(runner);
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        String version = ctx.getRequired("version");
        String mode = defaultIfBlank(ctx.get("installMode"), "installer");
        boolean silentInstall = Boolean.parseBoolean(defaultIfBlank(ctx.get("silentInstall"), "true"));
        Path installDir = Paths.get(ctx.getRequired("installDir"));
        String downloadUrl = ctx.getRequired("downloadUrl");

        if ("portable".equalsIgnoreCase(mode)) {
            downloadUrl = buildPortableUrl(version);
        }

        ctx.log("Git install mode: " + mode + ("installer".equalsIgnoreCase(mode)
                ? (silentInstall ? " (silent)" : " (interactive)") : ""));
        ctx.log("Git download url: " + downloadUrl);

        String ext = fileExt(downloadUrl);
        Path pkg = ctx.workspace().resolve(".cache").resolve("git-" + version + "-" + mode + ext);
        List<String> downloadCandidates = buildDownloadCandidates(downloadUrl);
        ctx.log("Git download candidates: " + downloadCandidates.size());
        ctx.log("Downloading package to: " + pkg.toAbsolutePath());
        downloader.download(downloadCandidates, pkg, pct -> ctx.progress(10 + (int) (pct * 0.50)), ctx::status);
        if (Files.exists(pkg)) {
            ctx.log("Download complete, package size: " + Files.size(pkg) + " bytes");
        }
        if (pkg.getFileName().toString().toLowerCase().endsWith(".exe")) {
            WindowsSignatureUtil.requireValidAuthenticode(pkg, runner, ctx, "Git");
        }
        ctx.progress(65);

        if ("portable".equalsIgnoreCase(mode)) {
            ctx.log("Installing portable Git ...");
            if (downloadUrl.endsWith(".zip")) {
                ZipUtil.unzip(pkg, installDir);
            } else {
                runner.runChecked(
                        Arrays.asList(pkg.toString(), "-y", "-o" + installDir.toString()),
                        installDir.getParent(),
                        Duration.ofMinutes(10),
                        ctx::log);
            }
            ctx.log("Portable Git install done.");
            ctx.progress(85);
            ctx.put("resolvedHome", installDir.toString());
            return;
        }

        if (silentInstall) {
            ctx.log("Running Git installer silently ...");
        } else {
            ctx.log("Running Git installer with wizard ...");
        }
        ctx.progress(70);
        List<String> installerCmd;
        Duration timeout;
        if (silentInstall) {
            installerCmd = Arrays.asList(
                    pkg.toString(),
                    "/VERYSILENT",
                    "/NORESTART",
                    "/DIR=" + installDir.toString());
            timeout = Duration.ofMinutes(15);
        } else {
            installerCmd = Arrays.asList(pkg.toString());
            timeout = Duration.ofMinutes(90);
        }
        runner.runChecked(installerCmd, null, timeout, ctx::log);
        ctx.log("Git installer finished.");
        ctx.put("resolvedHome", installDir.toString());
        Path resolved = resolveInstalledGitHome(installDir);
        if (resolved != null) {
            ctx.log("Detected Git home: " + resolved);
            if (!resolved.toAbsolutePath().normalize().equals(installDir.toAbsolutePath().normalize())) {
                ctx.log("Detected path differs from configured install dir, configured dir will still be used for PATH.");
            }
        }
        ctx.progress(85);
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        String mode = defaultIfBlank(ctx.get("installMode"), "installer");
        if (Boolean.parseBoolean(ctx.get("appendPath"))) {
            String home = defaultIfBlank(ctx.get("resolvedHome"), ctx.getRequired("installDir"));
            env.appendUserPath(home + "\\cmd", ctx);
        }
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        String mode = defaultIfBlank(ctx.get("installMode"), "installer");
        Path gitExe = resolveGitExeFromContext(ctx);
        List<String> cmd = null;
        if (gitExe != null) {
            cmd = Arrays.asList(gitExe.toString(), "--version");
        } else if (!"portable".equalsIgnoreCase(mode)) {
            checker.requireCommand("git", I18n.t("hint.installGit"), ctx);
            cmd = Arrays.asList("git", "--version");
        } else {
            String home = defaultIfBlank(ctx.get("resolvedHome"), ctx.getRequired("installDir"));
            cmd = Arrays.asList(Paths.get(home, "cmd", "git.exe").toString(), "--version");
        }
        runner.runChecked(cmd, null, Duration.ofSeconds(20), ctx::log);
        return VerifyResult.ok(I18n.t("verify.success", "Git"));
    }

    private String buildPortableUrl(String releaseTag) {
        String coreVersion = releaseTag;
        int idx = releaseTag.indexOf(".windows.");
        if (idx > 0) {
            coreVersion = releaseTag.substring(0, idx);
        }
        return "https://github.com/git-for-windows/git/releases/download/v"
                + releaseTag + "/PortableGit-" + coreVersion + "-64-bit.7z.exe";
    }

    private String fileExt(String url) {
        int idx = url.lastIndexOf('.');
        if (idx >= 0) {
            return url.substring(idx);
        }
        return ".pkg";
    }

    private List<String> buildDownloadCandidates(String primaryUrl) {
        Set<String> urls = new LinkedHashSet<String>();
        if (primaryUrl == null || primaryUrl.trim().isEmpty()) {
            return new ArrayList<String>();
        }
        String trimmed = primaryUrl.trim();

        String marker = "https://github.com/git-for-windows/git/releases/download/";
        if (trimmed.startsWith(marker)) {
            String suffix = trimmed.substring(marker.length());
            urls.add("https://npmmirror.com/mirrors/git-for-windows/" + suffix);
        }
        urls.add(trimmed);
        if (trimmed.startsWith(marker)) {
            urls.add("https://ghproxy.com/" + trimmed);
        }
        return new ArrayList<String>(urls);
    }

    private Path resolveGitExeFromContext(TaskContext ctx) {
        String resolvedHome = defaultIfBlank(ctx.get("resolvedHome"), null);
        if (resolvedHome != null) {
            Path exe = Paths.get(resolvedHome, "cmd", "git.exe");
            if (Files.exists(exe)) {
                return exe;
            }
        }

        String installDir = defaultIfBlank(ctx.get("installDir"), null);
        if (installDir != null) {
            Path exe = Paths.get(installDir, "cmd", "git.exe");
            if (Files.exists(exe)) {
                return exe;
            }
        }

        for (String home : COMMON_GIT_HOMES) {
            Path exe = Paths.get(home, "cmd", "git.exe");
            if (Files.exists(exe)) {
                return exe;
            }
        }
        return null;
    }

    private Path resolveInstalledGitHome(Path installDir) {
        if (installDir != null) {
            Path candidate = installDir.resolve("cmd").resolve("git.exe");
            if (Files.exists(candidate)) {
                return installDir;
            }
        }
        for (String home : COMMON_GIT_HOMES) {
            Path candidate = Paths.get(home, "cmd", "git.exe");
            if (Files.exists(candidate)) {
                return Paths.get(home);
            }
        }
        return null;
    }

    private String defaultIfBlank(String text, String def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        return text;
    }
}
