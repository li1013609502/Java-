package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.FileUtil;
import com.codex.devenv.core.PortUtil;
import com.codex.devenv.core.TaskContext;
import com.codex.devenv.core.WindowsPrivilegeUtil;
import com.codex.devenv.core.ZipUtil;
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
import java.util.List;
import java.util.stream.Stream;

public final class MySqlComponentActions implements Installer, Configurator, ServiceController, Verifier {
    private final Downloader downloader;
    private final CommandRunner runner;
    private final EnvManagerWindows env;

    public MySqlComponentActions(Downloader downloader, CommandRunner runner, EnvManagerWindows env) {
        this.downloader = downloader;
        this.runner = runner;
        this.env = env;
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        String version = ctx.getRequired("version");
        Path installDir = Paths.get(ctx.getRequired("installDir"));
        Path dataDir = Paths.get(ctx.getRequired("dataDir"));
        int port = Integer.parseInt(ctx.getRequired("port"));
        boolean registerService = Boolean.parseBoolean(ctx.get("registerService"));

        if (registerService && !WindowsPrivilegeUtil.isAdministrator(runner, ctx)) {
            throw new IllegalStateException(I18n.t("error.adminRequired", "MySQL"));
        }

        ctx.log("Step Download");
        Path zip = ctx.workspace().resolve(".cache").resolve("mysql-" + version + ".zip");
        List<String> candidates = downloader.resolveCandidates(ctx.getRequired("downloadUrl"));
        ctx.log("MySQL download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("MySQL candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, zip, pct -> ctx.progress(10 + (int) (pct * 0.35)), ctx::status);

        ctx.log("Step Install");
        ZipUtil.unzip(zip, installDir);
        InstallLayoutUtil.flattenSingleRoot(installDir);
        Path home = resolveMySqlHome(installDir);
        if (!home.toAbsolutePath().normalize().equals(installDir.toAbsolutePath().normalize())) {
            ctx.log("Detected MySQL home: " + home);
        }
        FileUtil.ensureDirectory(dataDir);

        ctx.log("Step Configure");
        Path myIni = home.resolve("my.ini");
        FileUtil.writeUtf8(myIni, buildMyIni(home, dataDir, port));
        ctx.put("myIni", myIni.toString());
        ctx.put("resolvedHome", home.toString());

        ctx.log("Step Initialize");
        Path mysqld = home.resolve("bin").resolve("mysqld.exe");
        runner.runChecked(
                Arrays.asList(mysqld.toString(), "--initialize-insecure", "--defaults-file=" + myIni),
                home,
                Duration.ofMinutes(10),
                ctx::log);

        if (registerService) {
            String serviceName = ctx.getRequired("serviceName");
            ctx.log("Step Register Service: " + serviceName);
            runner.runChecked(
                    Arrays.asList(mysqld.toString(), "--install", serviceName, "--defaults-file=" + myIni),
                    home,
                    Duration.ofMinutes(1),
                    ctx::log);
        }
        ctx.progress(75);
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        String home = ctx.get("resolvedHome");
        if (home == null || home.trim().isEmpty()) {
            home = ctx.getRequired("installDir");
        }
        env.setUserEnv("MYSQL_HOME", home, ctx);
        if (Boolean.parseBoolean(ctx.get("appendPath"))) {
            env.appendUserPath("%MYSQL_HOME%\\bin", ctx);
        }

        String rootPassword = ctx.get("rootPassword");
        if (rootPassword != null && !rootPassword.trim().isEmpty()) {
            int port = parsePort(ctx.get("port"), 3306);
            Path mysql = Paths.get(home).resolve("bin").resolve("mysql.exe");
            String sql = "ALTER USER 'root'@'localhost' IDENTIFIED BY '" + escapeSqlLiteral(rootPassword)
                    + "'; FLUSH PRIVILEGES;" + System.lineSeparator();
            CommandRunner.CommandResult setPwd = runner.runWithInput(
                    Arrays.asList(mysql.toString(), "-u", "root", "-h", "127.0.0.1", "-P", Integer.toString(port)),
                    Paths.get(home),
                    Duration.ofMinutes(2),
                    ctx::log,
                    sql);
            if (setPwd.exitCode() != 0) {
                ctx.log("Setting root password returned non-zero exit code");
            }
        }
        ctx.progress(85);
    }

    @Override
    public void start(TaskContext ctx) throws Exception {
        String serviceName = ctx.get("serviceName");
        boolean registerService = Boolean.parseBoolean(ctx.get("registerService"));
        if (registerService && serviceName != null && !serviceName.trim().isEmpty()) {
            if (!WindowsPrivilegeUtil.isAdministrator(runner, ctx)) {
                throw new IllegalStateException(I18n.t("error.adminRequired", "MySQL"));
            }
            runner.runChecked(Arrays.asList("net", "start", serviceName), null, Duration.ofMinutes(2), ctx::log);
            return;
        }
        Path home = resolveMySqlHomeFromContext(ctx);
        Path mysqld = home.resolve("bin").resolve("mysqld.exe");
        String myIni = ctx.getRequired("myIni");
        runner.runChecked(
                Arrays.asList("cmd", "/c", "start", "", mysqld.toString(), "--defaults-file=" + myIni, "--console"),
                home,
                Duration.ofSeconds(10),
                ctx::log);
    }

    @Override
    public void stop(TaskContext ctx) throws Exception {
        String serviceName = ctx.get("serviceName");
        boolean registerService = Boolean.parseBoolean(ctx.get("registerService"));
        if (registerService && serviceName != null && !serviceName.trim().isEmpty()) {
            if (!WindowsPrivilegeUtil.isAdministrator(runner, ctx)) {
                throw new IllegalStateException(I18n.t("error.adminRequired", "MySQL"));
            }
            runner.runChecked(Arrays.asList("net", "stop", serviceName), null, Duration.ofMinutes(2), ctx::log);
            return;
        }
        Path home = resolveMySqlHomeFromContext(ctx);
        Path mysqlAdmin = home.resolve("bin").resolve("mysqladmin.exe");
        int port = parsePort(ctx.get("port"), 3306);
        String rootPassword = ctx.get("rootPassword");
        if (rootPassword == null || rootPassword.trim().isEmpty()) {
            runner.runChecked(
                    Arrays.asList(mysqlAdmin.toString(), "-u", "root", "-h", "127.0.0.1", "-P", Integer.toString(port), "shutdown"),
                    home,
                    Duration.ofMinutes(2),
                    ctx::log);
            return;
        }
        Path defaultsFile = createClientDefaultsFile(home, rootPassword);
        try {
            runner.runChecked(
                    Arrays.asList(
                            mysqlAdmin.toString(),
                            "--defaults-extra-file=" + defaultsFile.toString(),
                            "-h", "127.0.0.1",
                            "-P", Integer.toString(port),
                            "shutdown"),
                    home,
                    Duration.ofMinutes(2),
                    ctx::log);
        } finally {
            java.nio.file.Files.deleteIfExists(defaultsFile);
        }
    }

    @Override
    public String status(TaskContext ctx) {
        int port = Integer.parseInt(ctx.get("port") == null ? "3306" : ctx.get("port"));
        return PortUtil.canConnectLocalhost(port, 1000) ? "RUNNING" : "STOPPED";
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        Path home = resolveMySqlHomeFromContext(ctx);
        Path mysql = home.resolve("bin").resolve("mysql.exe");
        runner.runChecked(
                Arrays.asList(mysql.toString(), "--version"),
                home,
                Duration.ofSeconds(20),
                ctx::log);
        String pwd = ctx.get("rootPassword");
        if (pwd != null && !pwd.trim().isEmpty()) {
            int port = parsePort(ctx.get("port"), 3306);
            Path defaultsFile = createClientDefaultsFile(home, pwd);
            try {
                runner.runChecked(
                        Arrays.asList(
                                mysql.toString(),
                                "--defaults-extra-file=" + defaultsFile.toString(),
                                "-h", "127.0.0.1",
                                "-P", Integer.toString(port),
                                "-e", "SELECT VERSION();"),
                        home,
                        Duration.ofSeconds(20),
                        ctx::log);
            } finally {
                java.nio.file.Files.deleteIfExists(defaultsFile);
            }
        }
        return VerifyResult.ok(I18n.t("verify.success", "MySQL"));
    }

    private String buildMyIni(Path home, Path dataDir, int port) {
        StringBuilder sb = new StringBuilder();
        sb.append("[mysqld]\n");
        sb.append("basedir=").append(home).append("\n");
        sb.append("datadir=").append(dataDir).append("\n");
        sb.append("port=").append(port).append("\n");
        sb.append("character-set-server=utf8mb4\n");
        sb.append("collation-server=utf8mb4_0900_ai_ci\n");
        sb.append("default-time-zone=+08:00\n");
        sb.append("skip-log-bin\n");
        return sb.toString();
    }

    private Path createClientDefaultsFile(Path home, String password) throws Exception {
        Path parent = home == null ? Paths.get(System.getProperty("java.io.tmpdir")) : home;
        Path file = java.nio.file.Files.createTempFile(parent, "mysql-client-", ".cnf");
        StringBuilder sb = new StringBuilder();
        sb.append("[client]").append('\n');
        sb.append("user=root").append('\n');
        sb.append("password=").append(password == null ? "" : password).append('\n');
        FileUtil.writeUtf8(file, sb.toString());
        return file;
    }

    private int parsePort(String text, int def) {
        if (text == null || text.trim().isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ex) {
            return def;
        }
    }

    private String escapeSqlLiteral(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\").replace("'", "''");
    }

    private Path resolveMySqlHomeFromContext(TaskContext ctx) {
        String resolved = ctx.get("resolvedHome");
        if (resolved != null && !resolved.trim().isEmpty()) {
            return Paths.get(resolved);
        }
        return resolveMySqlHome(Paths.get(ctx.getRequired("installDir")));
    }

    private Path resolveMySqlHome(Path installDir) {
        if (installDir == null) {
            return null;
        }
        if (isMySqlHome(installDir)) {
            return installDir;
        }
        try (Stream<Path> level1 = java.nio.file.Files.list(installDir)) {
            Path[] dirs = level1.filter(java.nio.file.Files::isDirectory).toArray(Path[]::new);
            for (Path dir : dirs) {
                if (isMySqlHome(dir)) {
                    return dir;
                }
            }
        } catch (Exception ignored) {
            // Fallback to installDir.
        }
        return installDir;
    }

    private boolean isMySqlHome(Path dir) {
        if (dir == null || !java.nio.file.Files.isDirectory(dir)) {
            return false;
        }
        return java.nio.file.Files.exists(dir.resolve("bin").resolve("mysqld.exe"));
    }
}

