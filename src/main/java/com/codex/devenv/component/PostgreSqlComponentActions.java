package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.FileUtil;
import com.codex.devenv.core.PortUtil;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.ZipUtil;
import com.codex.devenv.i18n.I18n;
import com.codex.devenv.model.VerifyResult;
import com.codex.devenv.spi.Configurator;
import com.codex.devenv.spi.Installer;
import com.codex.devenv.spi.ServiceController;
import com.codex.devenv.spi.Verifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

public final class PostgreSqlComponentActions implements Installer, Configurator, ServiceController, Verifier {
    private final Downloader downloader;
    private final CommandRunner runner;
    private final EnvManagerWindows env;

    public PostgreSqlComponentActions(Downloader downloader, CommandRunner runner, EnvManagerWindows env) {
        this.downloader = downloader;
        this.runner = runner;
        this.env = env;
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        String version = ctx.getRequired("version");
        Path installDir = Paths.get(ctx.getRequired("installDir"));
        Path dataDir = Paths.get(ctx.getRequired("dataDir"));
        String portText = ctx.getRequired("port");
        int port = Integer.parseInt(portText);
        String username = ctx.get("pgUser") == null ? "postgres" : ctx.get("pgUser");
        String password = ctx.getRequired("pgPassword");

        ctx.log("Step Download");
        Path zip = ctx.workspace().resolve(".cache").resolve("pgsql-" + version + ".zip");
        List<String> candidates = downloader.resolveCandidates(ctx.getRequired("downloadUrl"));
        ctx.log("PostgreSQL download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("PostgreSQL candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, zip, pct -> ctx.progress(10 + (int) (pct * 0.35)), ctx::status);

        ctx.log("Step Install");
        ZipUtil.unzip(zip, installDir);
        InstallLayoutUtil.flattenSingleRoot(installDir);
        Path home = resolvePgHome(installDir);
        if (!home.toAbsolutePath().normalize().equals(installDir.toAbsolutePath().normalize())) {
            ctx.log("Detected PostgreSQL home: " + home);
        }
        FileUtil.ensureDirectory(dataDir);

        Path pgVersion = dataDir.resolve("PG_VERSION");
        if (!Files.exists(pgVersion)) {
            Path pwFile = home.resolve("pwfile.txt");
            try {
                FileUtil.writeUtf8(pwFile, password);
                Path initdb = home.resolve("bin").resolve("initdb.exe");
                runner.runChecked(
                        Arrays.asList(
                                initdb.toString(),
                                "-D", dataDir.toString(),
                                "-U", username,
                                "-A", "scram-sha-256",
                                "--pwfile=" + pwFile),
                        home,
                        Duration.ofMinutes(10),
                        ctx::log);
            } finally {
                Files.deleteIfExists(pwFile);
            }
        } else {
            ctx.log("Existing PostgreSQL data directory detected, skip initdb");
        }

        ensurePortConfig(dataDir.resolve("postgresql.conf"), port);

        ctx.put("resolvedHome", home.toString());
        ctx.put("dataDir", dataDir.toString());
        ctx.put("port", portText);
        startServer(home, dataDir, portText, ctx);
        ctx.progress(75);
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        String home = ctx.get("resolvedHome");
        if (home == null || home.trim().isEmpty()) {
            home = ctx.getRequired("installDir");
        }
        env.setUserEnv("PG_HOME", home, ctx);
        if (Boolean.parseBoolean(ctx.get("appendPath"))) {
            env.appendUserPath("%PG_HOME%\\bin", ctx);
        }
        ctx.progress(85);
    }

    @Override
    public void start(TaskContext ctx) throws Exception {
        Path home = resolvePgHomeFromContext(ctx);
        Path dataDir = Paths.get(ctx.getRequired("dataDir"));
        String port = ctx.get("port") == null ? "5432" : ctx.get("port");
        startServer(home, dataDir, port, ctx);
    }

    @Override
    public void stop(TaskContext ctx) throws Exception {
        Path home = resolvePgHomeFromContext(ctx);
        Path dataDir = Paths.get(ctx.getRequired("dataDir"));
        Path pgCtl = home.resolve("bin").resolve("pg_ctl.exe");
        runner.runChecked(
                Arrays.asList(pgCtl.toString(), "-D", dataDir.toString(), "stop"),
                home,
                Duration.ofMinutes(2),
                ctx::log);
    }

    @Override
    public String status(TaskContext ctx) {
        int port = Integer.parseInt(ctx.get("port") == null ? "5432" : ctx.get("port"));
        return PortUtil.canConnectLocalhost(port, 1000) ? "RUNNING" : "STOPPED";
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        Path home = resolvePgHomeFromContext(ctx);
        Path psql = home.resolve("bin").resolve("psql.exe");
        runner.runChecked(
                Arrays.asList(psql.toString(), "--version"),
                home,
                Duration.ofSeconds(20),
                ctx::log);
        Path ready = home.resolve("bin").resolve("pg_isready.exe");
        String port = ctx.get("port") == null ? "5432" : ctx.get("port");
        CommandRunner.CommandResult last = waitUntilReady(home, ready, port, ctx);
        if (last == null || last.exitCode() != 0) {
            String tail = readPgLogTail(Paths.get(ctx.getRequired("dataDir")).resolve("postgresql.log"), 80);
            throw new IllegalStateException(
                    "PostgreSQL is not ready on 127.0.0.1:" + port
                            + (tail.isEmpty() ? "" : (System.lineSeparator() + "postgresql.log tail:" + System.lineSeparator() + tail)));
        }
        return VerifyResult.ok(I18n.t("verify.success", "PostgreSQL"));
    }

    private Path resolvePgHomeFromContext(TaskContext ctx) {
        String resolved = ctx.get("resolvedHome");
        if (resolved != null && !resolved.trim().isEmpty()) {
            return Paths.get(resolved);
        }
        return resolvePgHome(Paths.get(ctx.getRequired("installDir")));
    }

    private Path resolvePgHome(Path installDir) {
        if (installDir == null) {
            return null;
        }
        if (isPgHome(installDir)) {
            return installDir;
        }
        try (Stream<Path> level1 = Files.list(installDir)) {
            Path[] dirs = level1.filter(Files::isDirectory).toArray(Path[]::new);
            for (Path dir : dirs) {
                if (isPgHome(dir)) {
                    return dir;
                }
            }
        } catch (Exception ignored) {
            // Fallback to installDir.
        }
        return installDir;
    }

    private boolean isPgHome(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        return Files.exists(dir.resolve("bin").resolve("pg_ctl.exe"));
    }

    private void ensurePortConfig(Path conf, int port) throws Exception {
        if (!Files.exists(conf)) {
            return;
        }
        String text = new String(Files.readAllBytes(conf), StandardCharsets.UTF_8);
        String replaced = text.replaceAll("(?m)^\\s*#?\\s*port\\s*=\\s*.*$", "port = " + port);
        if (replaced.equals(text)) {
            replaced = text + System.lineSeparator() + "port = " + port + System.lineSeparator();
        }
        Path tmp = conf.resolveSibling(conf.getFileName().toString() + ".tmp");
        Files.write(tmp, replaced.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        Files.move(tmp, conf, StandardCopyOption.REPLACE_EXISTING);
    }

    private CommandRunner.CommandResult waitUntilReady(Path home, Path readyExe, String port, TaskContext ctx) throws Exception {
        CommandRunner.CommandResult last = null;
        for (int i = 1; i <= 30; i++) {
            last = runner.run(
                    Arrays.asList(readyExe.toString(), "-h", "127.0.0.1", "-p", port),
                    home,
                    Duration.ofSeconds(8),
                    ctx::log);
            if (last.exitCode() == 0) {
                return last;
            }
            Thread.sleep(1000L);
        }
        return last;
    }

    private String readPgLogTail(Path logFile, int lines) {
        try {
            if (!Files.exists(logFile)) {
                return "";
            }
            List<String> all = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            int from = Math.max(0, all.size() - lines);
            return String.join(System.lineSeparator(), all.subList(from, all.size()));
        } catch (Exception ex) {
            return "";
        }
    }

    private void startServer(Path home, Path dataDir, String port, TaskContext ctx) throws Exception {
        int portValue = Integer.parseInt(port);
        Path pgCtl = home.resolve("bin").resolve("pg_ctl.exe");
        Path ready = home.resolve("bin").resolve("pg_isready.exe");
        Path log = dataDir.resolve("postgresql.log");
        FileUtil.ensureDirectory(dataDir);

        if (PortUtil.isPortOccupied(portValue)) {
            CommandRunner.CommandResult readyResult = runner.run(
                    Arrays.asList(ready.toString(), "-h", "127.0.0.1", "-p", port),
                    home,
                    Duration.ofSeconds(8),
                    ctx::log);
            if (readyResult.exitCode() == 0) {
                ctx.log("PostgreSQL already running on 127.0.0.1:" + port);
                return;
            }
            throw new IllegalStateException("Port " + port + " is already occupied by another process");
        }

        runner.runChecked(
                Arrays.asList(
                        pgCtl.toString(),
                        "-D", dataDir.toString(),
                        "-l", log.toString(),
                        "-o", "-p " + port,
                        "-w",
                        "-t", "120",
                        "start"),
                home,
                Duration.ofMinutes(3),
                ctx::log);
    }
}

