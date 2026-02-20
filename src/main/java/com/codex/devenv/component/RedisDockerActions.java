package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.FileUtil;
import com.codex.devenv.core.PortUtil;
import com.codex.devenv.core.PrerequisiteChecker;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VerifyResult;
import com.codex.devenv.spi.Configurator;
import com.codex.devenv.spi.Installer;
import com.codex.devenv.spi.ServiceController;
import com.codex.devenv.spi.Verifier;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Arrays;

public final class RedisDockerActions implements Installer, Configurator, ServiceController, Verifier {
    private final CommandRunner runner;
    private final PrerequisiteChecker checker;

    public RedisDockerActions(CommandRunner runner) {
        this.runner = runner;
        this.checker = new PrerequisiteChecker(runner);
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        String composeDir = ctx.getRequired("installDir");
        String dataDir = defaultIfBlank(ctx.get("dataDir"), "D:\\DevEnv\\data\\redis");
        int port = parseInt(defaultIfBlank(ctx.get("port"), "6379"), 6379);
        String version = defaultIfBlank(ctx.get("version"), "latest");

        Path dir = Paths.get(composeDir);
        Path compose = dir.resolve("docker-compose.yml");
        String content = composeContent(version, port, dataDir);
        FileUtil.writeUtf8(compose, content);
        ctx.put("composeFile", compose.toString());
    }

    @Override
    public void configure(TaskContext ctx) {
        // No extra config for docker-compose mode.
    }

    @Override
    public void start(TaskContext ctx) throws Exception {
        checker.requireCommand("docker", I18n.t("hint.installDocker"), ctx);
        Path compose = composePath(ctx);
        runner.runChecked(
                Arrays.asList("docker", "compose", "-f", compose.toString(), "up", "-d"),
                compose.getParent(),
                Duration.ofMinutes(5),
                ctx::log);
    }

    @Override
    public void stop(TaskContext ctx) throws Exception {
        checker.requireCommand("docker", I18n.t("hint.installDocker"), ctx);
        Path compose = composePath(ctx);
        runner.runChecked(
                Arrays.asList("docker", "compose", "-f", compose.toString(), "down"),
                compose.getParent(),
                Duration.ofMinutes(3),
                ctx::log);
    }

    @Override
    public String status(TaskContext ctx) {
        int port = parseInt(defaultIfBlank(ctx.get("port"), "6379"), 6379);
        return PortUtil.canConnectLocalhost(port, 1000) ? "RUNNING" : "STOPPED";
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        checker.requireCommand("docker", I18n.t("hint.installDocker"), ctx);
        CommandRunner.CommandResult docker = runner.run(
                Arrays.asList("docker", "--version"),
                null,
                Duration.ofSeconds(15),
                ctx::log);
        if (docker.exitCode() != 0) {
            return VerifyResult.fail(I18n.t("verify.notAvailable", "Docker") + "\n" + docker.tail(20));
        }
        return VerifyResult.ok(I18n.t("verify.success", "Docker"));
    }

    private Path composePath(TaskContext ctx) {
        String val = defaultIfBlank(ctx.get("composeFile"), null);
        if (val != null) {
            return Paths.get(val);
        }
        return Paths.get(ctx.getRequired("installDir")).resolve("docker-compose.yml");
    }

    private String composeContent(String version, int port, String dataDir) {
        String dataPath = dataDir.replace('\\', '/');
        return "services:\n"
                + "  redis:\n"
                + "    image: redis:" + version + "\n"
                + "    container_name: dev-redis\n"
                + "    ports:\n"
                + "      - \"" + port + ":6379\"\n"
                + "    command: [\"redis-server\", \"--appendonly\", \"yes\"]\n"
                + "    volumes:\n"
                + "      - \"" + dataPath + ":/data\"\n";
    }

    private int parseInt(String text, int def) {
        try {
            return Integer.parseInt(text);
        } catch (Exception ex) {
            return def;
        }
    }

    private String defaultIfBlank(String text, String def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        return text;
    }
}
