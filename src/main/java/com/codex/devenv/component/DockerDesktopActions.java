package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.PrerequisiteChecker;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.WindowsSignatureUtil;
import com.codex.devenv.core.WindowsPrivilegeUtil;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VerifyResult;
import com.codex.devenv.spi.Configurator;
import com.codex.devenv.spi.Installer;
import com.codex.devenv.spi.Verifier;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class DockerDesktopActions implements Installer, Configurator, Verifier {
    private final Downloader downloader;
    private final CommandRunner runner;
    private final PrerequisiteChecker checker;

    public DockerDesktopActions(Downloader downloader, CommandRunner runner) {
        this.downloader = downloader;
        this.runner = runner;
        this.checker = new PrerequisiteChecker(runner);
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        if (!WindowsPrivilegeUtil.isAdministrator(runner, ctx)) {
            throw new IllegalStateException(I18n.t("error.adminRequired", "Docker Desktop"));
        }
        String version = defaultIfBlank(ctx.get("version"), "latest");
        boolean silentInstall = Boolean.parseBoolean(defaultIfBlank(ctx.get("silentInstall"), "true"));
        String installDir = defaultIfBlank(ctx.get("installDir"), "C:\\Program Files\\Docker");
        String url = defaultIfBlank(
                ctx.get("downloadUrl"),
                "https://desktop.docker.com/win/main/amd64/Docker%20Desktop%20Installer.exe");
        Path installer = ctx.workspace().resolve(".cache").resolve("docker-desktop-" + version + ".exe");
        List<String> candidates = downloader.resolveCandidates(url);
        ctx.log("Docker Desktop download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("Docker Desktop candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, installer, pct -> ctx.progress(10 + (int) (pct * 0.50)), ctx::status);
        WindowsSignatureUtil.requireValidAuthenticode(installer, runner, ctx, "Docker Desktop");
        List<String> cmd;
        Duration timeout;
        if (silentInstall) {
            cmd = new ArrayList<String>(Arrays.asList(installer.toString(), "install", "--quiet"));
            cmd.add("--installation-dir=" + Paths.get(installDir).toAbsolutePath());
            timeout = Duration.ofMinutes(30);
        } else {
            cmd = Arrays.asList(installer.toString());
            timeout = Duration.ofMinutes(120);
        }
        runner.runChecked(cmd, null, timeout, ctx::log);
    }

    @Override
    public void configure(TaskContext ctx) {
        // Docker Desktop manages configuration on its own in this phase.
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        checker.requireCommand("docker", I18n.t("hint.installDocker"), ctx);
        runner.runChecked(
                Arrays.asList("docker", "--version"),
                null,
                Duration.ofSeconds(20),
                ctx::log);
        runner.runChecked(
                Arrays.asList("docker", "compose", "version"),
                null,
                Duration.ofSeconds(20),
                ctx::log);
        return VerifyResult.ok(I18n.t("verify.success", "Docker Desktop"));
    }

    private String defaultIfBlank(String text, String def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        return text;
    }
}

