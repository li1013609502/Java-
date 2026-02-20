package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.PrerequisiteChecker;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.WindowsSignatureUtil;
import com.codex.devenv.i18n.I18n;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

public final class NvmNodeManager {
    private static final String NODE_MIRROR = "https://npmmirror.com/mirrors/node/";
    private static final String NPM_MIRROR = "https://npmmirror.com/mirrors/npm/";
    private final Downloader downloader;
    private final CommandRunner runner;
    private final EnvManagerWindows env;
    private final PrerequisiteChecker checker;

    public NvmNodeManager(Downloader downloader, CommandRunner runner, EnvManagerWindows env) {
        this.downloader = downloader;
        this.runner = runner;
        this.env = env;
        this.checker = new PrerequisiteChecker(runner);
    }

    public void installNvm(TaskContext ctx) throws Exception {
        String version = ctx.getRequired("version");
        String url = ctx.getRequired("downloadUrl");
        boolean silentInstall = Boolean.parseBoolean(defaultIfBlank(ctx.get("silentInstall"), "true"));
        String nvmHome = defaultIfBlank(ctx.get("nvmHome"), "C:\\nvm");
        String nvmLink = defaultIfBlank(ctx.get("nvmLink"), "C:\\Program Files\\nodejs");
        Path installer = ctx.workspace().resolve(".cache").resolve("nvm-setup-" + version + ".exe");
        List<String> candidates = downloader.resolveCandidates(url);
        ctx.log("NVM download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("NVM candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, installer, pct -> ctx.progress(10 + (int) (pct * 0.50)), ctx::status);
        WindowsSignatureUtil.requireValidAuthenticode(installer, runner, ctx, "NVM");
        if (silentInstall) {
            runner.runChecked(
                    Arrays.asList(installer.toString(), "/SILENT", "/DIR=" + nvmHome),
                    null,
                    Duration.ofMinutes(10),
                    ctx::log);
        } else {
            runner.runChecked(
                    Arrays.asList(installer.toString()),
                    null,
                    Duration.ofMinutes(60),
                    ctx::log);
        }
        env.setUserEnv("NVM_HOME", nvmHome, ctx);
        env.setUserEnv("NVM_SYMLINK", nvmLink, ctx);
        env.appendUserPath("%NVM_HOME%", ctx);
        env.appendUserPath("%NVM_SYMLINK%", ctx);
    }

    public void installNode(TaskContext ctx, String nodeVersion) throws Exception {
        checker.requireCommand("nvm", I18n.t("hint.installNvm"), ctx);
        applyNvmMirrors(ctx);
        runner.runChecked(
                Arrays.asList("nvm", "install", nodeVersion),
                null,
                Duration.ofMinutes(10),
                ctx::log);
    }

    public void useNode(TaskContext ctx, String nodeVersion) throws Exception {
        checker.requireCommand("nvm", I18n.t("hint.installNvm"), ctx);
        runner.runChecked(
                Arrays.asList("nvm", "use", nodeVersion),
                null,
                Duration.ofMinutes(2),
                ctx::log);
    }

    public void verify(TaskContext ctx) throws Exception {
        checker.requireCommand("nvm", I18n.t("hint.installNvm"), ctx);
        runner.runChecked(Arrays.asList("nvm", "version"), null, Duration.ofSeconds(20), ctx::log);
        runner.runChecked(Arrays.asList("node", "-v"), null, Duration.ofSeconds(20), ctx::log);
        runner.runChecked(Arrays.asList("npm", "-v"), null, Duration.ofSeconds(20), ctx::log);
    }

    private String defaultIfBlank(String text, String def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        return text;
    }

    private void applyNvmMirrors(TaskContext ctx) {
        ctx.log("Set NVM node mirror: " + NODE_MIRROR);
        CommandRunner.CommandResult nodeMirrorResult = runNvmMirrorCommand("node_mirror", NODE_MIRROR, ctx);
        if (nodeMirrorResult.exitCode() != 0) {
            ctx.log("NVM node_mirror command failed, continue with current mirror config.");
        }

        ctx.log("Set NVM npm mirror: " + NPM_MIRROR);
        CommandRunner.CommandResult npmMirrorResult = runNvmMirrorCommand("npm_mirror", NPM_MIRROR, ctx);
        if (npmMirrorResult.exitCode() != 0) {
            ctx.log("NVM npm_mirror command failed, continue with current mirror config.");
        }
    }

    private CommandRunner.CommandResult runNvmMirrorCommand(String key, String mirror, TaskContext ctx) {
        try {
            return runner.run(
                    Arrays.asList("nvm", key, mirror),
                    null,
                    Duration.ofSeconds(30),
                    ctx::log);
        } catch (Exception ex) {
            ctx.log("NVM " + key + " command error: " + ex.getMessage());
            return new CommandRunner.CommandResult(-1, Arrays.asList(ex.getMessage()));
        }
    }
}

