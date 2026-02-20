package com.codex.devenv.component;

import com.codex.devenv.core.CommandExecutionException;
import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.FileUtil;
import com.codex.devenv.core.PrerequisiteChecker;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.WindowsSignatureUtil;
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
import java.util.List;
import java.util.stream.Stream;

public final class PythonComponentActions implements Installer, Configurator, Verifier {
    private final Downloader downloader;
    private final CommandRunner runner;
    private final PrerequisiteChecker checker;

    public PythonComponentActions(Downloader downloader, CommandRunner runner) {
        this.downloader = downloader;
        this.runner = runner;
        this.checker = new PrerequisiteChecker(runner);
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        String version = ctx.getRequired("version");
        String url = ctx.getRequired("downloadUrl");
        Path requestedInstallDir = Paths.get(ctx.getRequired("installDir"));
        Path installDir = resolveInstallDir(ctx, version, requestedInstallDir);
        boolean silentInstall = Boolean.parseBoolean(defaultIfBlank(ctx.get("silentInstall"), "true"));

        if (isSameVersionInstalled(installDir, version, ctx)) {
            ctx.log("Python " + version + " already installed at " + installDir + ", skip installer.");
            ctx.progress(65);
            return;
        }

        Path installer = ctx.workspace().resolve(".cache").resolve("python-" + version + ".exe");
        List<String> candidates = downloader.resolveCandidates(url);
        ctx.log("Python download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("Python candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, installer, pct -> ctx.progress(10 + (int) (pct * 0.50)), ctx::status);
        WindowsSignatureUtil.requireValidAuthenticode(installer, runner, ctx, "Python");
        List<String> installerCommand = buildInstallerCommand(installer, installDir, silentInstall);
        if (silentInstall) {
            runInstallerWithHelpfulError(installerCommand, Duration.ofMinutes(20), ctx);
        } else {
            runInstallerWithHelpfulError(installerCommand, Duration.ofMinutes(90), ctx);
        }
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        if (!Boolean.parseBoolean(ctx.get("pipMirrorEnabled"))) {
            return;
        }
        String mirrorUrl = defaultIfBlank(ctx.get("pipMirrorUrl"), "https://pypi.tuna.tsinghua.edu.cn/simple");
        String host = hostOf(mirrorUrl);
        Path pipIni = Paths.get(System.getenv("APPDATA"), "pip", "pip.ini");
        String content = "[global]\n"
                + "index-url = " + mirrorUrl + "\n"
                + "trusted-host = " + host + "\n";
        FileUtil.writeUtf8(pipIni, content);
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        List<String> pythonCmd = resolvePythonCommand(ctx);
        runner.runChecked(
                append(pythonCmd, "--version"),
                null,
                Duration.ofSeconds(20),
                ctx::log);

        CommandRunner.CommandResult pipResult = runner.run(
                append(pythonCmd, "-m", "pip", "--version"),
                null,
                Duration.ofSeconds(20),
                ctx::log);
        if (pipResult.exitCode() != 0) {
            ctx.log("pip not ready, trying ensurepip...");
            runner.runChecked(
                    append(pythonCmd, "-m", "ensurepip", "--upgrade"),
                    null,
                    Duration.ofMinutes(2),
                    ctx::log);
            runner.runChecked(
                    append(pythonCmd, "-m", "pip", "--version"),
                    null,
                    Duration.ofSeconds(20),
                    ctx::log);
        }
        return VerifyResult.ok(I18n.t("verify.success", "Python"));
    }

    private List<String> resolvePythonCommand(TaskContext ctx) throws Exception {
        String installDir = ctx.get("installDir");
        if (installDir != null && !installDir.trim().isEmpty()) {
            Path exe = Paths.get(installDir.trim(), "python.exe");
            if (Files.exists(exe)) {
                return Arrays.asList(exe.toString());
            }
        }
        checker.requireCommand("python", I18n.t("hint.installPython"), ctx);
        return Arrays.asList("python");
    }

    private List<String> append(List<String> base, String... args) {
        java.util.ArrayList<String> command = new java.util.ArrayList<String>(base);
        if (args != null) {
            command.addAll(Arrays.asList(args));
        }
        return command;
    }

    private String hostOf(String url) {
        String u = url;
        if (u.startsWith("https://")) {
            u = u.substring("https://".length());
        } else if (u.startsWith("http://")) {
            u = u.substring("http://".length());
        }
        int slash = u.indexOf('/');
        if (slash > 0) {
            return u.substring(0, slash);
        }
        return u;
    }

    private String defaultIfBlank(String text, String def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        return text;
    }

    private List<String> buildInstallerCommand(Path installer, Path installDir, boolean silentInstall) {
        List<String> command = new ArrayList<String>();
        command.add(installer.toString());
        if (silentInstall) {
            command.add("/quiet");
        }
        command.add("InstallAllUsers=0");
        command.add("PrependPath=1");
        command.add("Include_pip=1");
        command.add("TargetDir=" + installDir.toString());
        return command;
    }

    private void runInstallerWithHelpfulError(List<String> command, Duration timeout, TaskContext ctx) throws Exception {
        try {
            runner.runChecked(command, null, timeout, ctx::log);
        } catch (CommandExecutionException ex) {
            if (ex.exitCode() == 1603) {
                throw new IllegalStateException(
                        "Python installer failed with exitCode=1603. "
                                + "This is usually caused by a non-empty/locked install directory or a running Python process. "
                                + "Try a clean install directory and close related Python/pip processes."
                                + System.lineSeparator()
                                + ex.outputTail());
            }
            throw ex;
        }
    }

    private Path resolveInstallDir(TaskContext ctx, String version, Path requested) throws Exception {
        if (!Files.exists(requested) || isDirectoryEmpty(requested)) {
            ctx.put("installDir", requested.toString());
            return requested;
        }
        if (isSameVersionInstalled(requested, version, ctx)) {
            ctx.put("installDir", requested.toString());
            return requested;
        }

        Path alt = buildAlternativeInstallDir(requested, version);
        FileUtil.ensureDirectory(alt);
        ctx.log("Install directory not empty, switch to: " + alt);
        ctx.put("installDir", alt.toString());
        return alt;
    }

    private Path buildAlternativeInstallDir(Path requested, String version) {
        String dirName = requested.getFileName() == null ? "" : requested.getFileName().toString().trim().toLowerCase();
        String versionDir = "python-" + version;
        Path parent = requested.getParent() == null ? requested : requested.getParent();
        if ("current".equals(dirName)) {
            return parent.resolve(versionDir);
        }
        return requested.resolve(versionDir);
    }

    private boolean isDirectoryEmpty(Path dir) {
        if (!Files.exists(dir)) {
            return true;
        }
        if (!Files.isDirectory(dir)) {
            return false;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            return !stream.findAny().isPresent();
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isSameVersionInstalled(Path installDir, String version, TaskContext ctx) {
        try {
            Path exe = installDir.resolve("python.exe");
            if (!Files.exists(exe)) {
                return false;
            }
            CommandRunner.CommandResult r = runner.run(
                    Arrays.asList(exe.toString(), "--version"),
                    null,
                    Duration.ofSeconds(15),
                    ctx::log);
            if (r.exitCode() != 0) {
                return false;
            }
            String text = String.join(" ", r.outputLines());
            return text.contains(version);
        } catch (Exception ex) {
            return false;
        }
    }
}

