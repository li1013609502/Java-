package com.codex.devenv.component;

import com.codex.devenv.core.CommandRunner;
import com.codex.devenv.core.Downloader;
import com.codex.devenv.core.EnvManagerWindows;
import com.codex.devenv.core.FileUtil;
import com.codex.devenv.core.TaskContext;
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
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

public final class MavenComponentActions implements Installer, Configurator, Verifier {
    private final Downloader downloader;
    private final EnvManagerWindows env;
    private final CommandRunner runner;

    public MavenComponentActions(Downloader downloader, EnvManagerWindows env, CommandRunner runner) {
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
        Path zip = ctx.workspace().resolve(".cache").resolve("maven-" + version + ".zip");
        List<String> candidates = downloader.resolveCandidates(url);
        ctx.log("Maven download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("Maven candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, zip, pct -> ctx.progress(10 + (int) (pct * 0.45)), ctx::status);

        ctx.log("Step Install");
        ZipUtil.unzip(zip, installDir);
        InstallLayoutUtil.flattenSingleRoot(installDir);
        Path resolvedHome = resolveMavenHome(installDir);
        if (!resolvedHome.toAbsolutePath().normalize().equals(installDir.toAbsolutePath().normalize())) {
            ctx.log("Detected Maven home: " + resolvedHome);
        }
        ctx.put("resolvedHome", resolvedHome.toString());
        ctx.progress(65);
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        ctx.log("Step Configure");
        String home = ctx.get("resolvedHome");
        if (home == null || home.trim().isEmpty()) {
            home = ctx.getRequired("installDir");
        }
        if (Boolean.parseBoolean(ctx.get("setMavenHome"))) {
            env.setUserEnv("MAVEN_HOME", home, ctx);
        }
        if (Boolean.parseBoolean(ctx.get("appendPath"))) {
            if (Boolean.parseBoolean(ctx.get("setMavenHome"))) {
                env.appendUserPath("%MAVEN_HOME%\\bin", ctx);
            } else {
                env.appendUserPath(home + "\\bin", ctx);
            }
        }

        Path settings = Paths.get(System.getProperty("user.home"), ".m2", "settings.xml");
        String localRepo = ctx.get("localRepo");
        String mirrorUrl = ctx.get("mirrorUrl");
        if (localRepo == null || localRepo.trim().isEmpty()) {
            localRepo = "D:\\DevEnv\\m2repo";
        }
        if (mirrorUrl == null || mirrorUrl.trim().isEmpty()) {
            mirrorUrl = "https://maven.aliyun.com/repository/public";
        }
        String xml = buildSettingsXml(localRepo, mirrorUrl);
        FileUtil.writeUtf8(settings, xml);
        ctx.progress(85);
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        ctx.log("Step Verify");
        String home = ctx.get("resolvedHome");
        if (home == null || home.trim().isEmpty()) {
            home = ctx.get("installDir");
        }
        if (home != null && !home.trim().isEmpty()) {
            Path mvnCmd = Paths.get(home).resolve("bin").resolve("mvn.cmd");
            if (java.nio.file.Files.exists(mvnCmd)) {
                runner.runChecked(
                        Arrays.asList("cmd", "/c", mvnCmd.toString(), "-v"),
                        Paths.get(home),
                        Duration.ofSeconds(30),
                        ctx::log);
                return VerifyResult.ok(I18n.t("verify.success", "Maven"));
            }
            Path mvnBat = Paths.get(home).resolve("bin").resolve("mvn.bat");
            if (java.nio.file.Files.exists(mvnBat)) {
                runner.runChecked(
                        Arrays.asList("cmd", "/c", mvnBat.toString(), "-v"),
                        Paths.get(home),
                        Duration.ofSeconds(30),
                        ctx::log);
                return VerifyResult.ok(I18n.t("verify.success", "Maven"));
            }
        }
        runner.runChecked(Arrays.asList("cmd", "/c", "mvn", "-v"), null, Duration.ofSeconds(20), ctx::log);
        return VerifyResult.ok(I18n.t("verify.success", "Maven"));
    }

    private String buildSettingsXml(String localRepo, String mirrorUrl) {
        String escapedLocalRepo = xmlEscape(localRepo);
        String escapedMirrorUrl = xmlEscape(mirrorUrl);
        StringBuilder sb = new StringBuilder();
        sb.append("<settings xmlns=\"http://maven.apache.org/SETTINGS/1.0.0\"\n");
        sb.append("          xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n");
        sb.append("          xsi:schemaLocation=\"http://maven.apache.org/SETTINGS/1.0.0 https://maven.apache.org/xsd/settings-1.0.0.xsd\">\n");
        sb.append("  <localRepository>").append(escapedLocalRepo).append("</localRepository>\n");
        sb.append("  <mirrors>\n");
        sb.append("    <mirror>\n");
        sb.append("      <id>mirror-default</id>\n");
        sb.append("      <name>mirror-default</name>\n");
        sb.append("      <url>").append(escapedMirrorUrl).append("</url>\n");
        sb.append("      <mirrorOf>*</mirrorOf>\n");
        sb.append("    </mirror>\n");
        sb.append("  </mirrors>\n");
        sb.append("</settings>\n");
        return sb.toString();
    }

    private String xmlEscape(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private Path resolveMavenHome(Path installDir) {
        if (installDir == null) {
            return null;
        }
        if (isMavenHome(installDir)) {
            return installDir;
        }

        try (Stream<Path> level1 = Files.list(installDir)) {
            Path[] dirs = level1.filter(Files::isDirectory).toArray(Path[]::new);
            for (Path dir : dirs) {
                if (isMavenHome(dir)) {
                    return dir;
                }
            }
        } catch (Exception ignored) {
            // Fallback to installDir.
        }
        return installDir;
    }

    private boolean isMavenHome(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        Path mvnCmd = dir.resolve("bin").resolve("mvn.cmd");
        Path mvnBat = dir.resolve("bin").resolve("mvn.bat");
        return Files.exists(mvnCmd) || Files.exists(mvnBat);
    }
}

