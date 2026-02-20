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
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

public final class NginxComponentActions implements Installer, Configurator, ServiceController, Verifier {
    private final Downloader downloader;
    private final CommandRunner runner;
    private final EnvManagerWindows env;

    public NginxComponentActions(Downloader downloader, CommandRunner runner, EnvManagerWindows env) {
        this.downloader = downloader;
        this.runner = runner;
        this.env = env;
    }

    @Override
    public void install(TaskContext ctx) throws Exception {
        String version = ctx.getRequired("version");
        String url = ctx.getRequired("downloadUrl");
        Path installDir = Paths.get(ctx.getRequired("installDir"));
        Path zip = ctx.workspace().resolve(".cache").resolve("nginx-" + version + ".zip");
        List<String> candidates = downloader.resolveCandidates(url);
        ctx.log("Nginx download candidates: " + candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            ctx.log("Nginx candidate " + (i + 1) + ": " + candidates.get(i));
        }
        downloader.download(candidates, zip, pct -> ctx.progress(10 + (int) (pct * 0.50)), ctx::status);
        ZipUtil.unzip(zip, installDir);
        InstallLayoutUtil.flattenSingleRoot(installDir);
        ctx.put("resolvedHome", installDir.toString());
    }

    @Override
    public void configure(TaskContext ctx) throws Exception {
        String home = defaultIfBlank(ctx.get("resolvedHome"), ctx.getRequired("installDir"));
        int port = parseInt(defaultIfBlank(ctx.get("port"), "80"), 80);
        if (Boolean.parseBoolean(ctx.get("generateConf"))) {
            Path conf = Paths.get(home, "conf", "nginx.conf");
            String content = buildConf(port);
            FileUtil.writeUtf8(conf, content);
        }
        if (Boolean.parseBoolean(ctx.get("appendPath"))) {
            env.appendUserPath(home, ctx);
        }
    }

    @Override
    public void start(TaskContext ctx) throws Exception {
        String home = defaultIfBlank(ctx.get("resolvedHome"), ctx.getRequired("installDir"));
        Path exe = Paths.get(home, "nginx.exe");
        runner.runChecked(Arrays.asList(exe.toString()), Paths.get(home), Duration.ofSeconds(20), ctx::log);
    }

    @Override
    public void stop(TaskContext ctx) throws Exception {
        String home = defaultIfBlank(ctx.get("resolvedHome"), ctx.getRequired("installDir"));
        Path exe = Paths.get(home, "nginx.exe");
        runner.runChecked(Arrays.asList(exe.toString(), "-s", "stop"), Paths.get(home), Duration.ofSeconds(20), ctx::log);
    }

    @Override
    public String status(TaskContext ctx) {
        int port = parseInt(defaultIfBlank(ctx.get("port"), "80"), 80);
        return PortUtil.canConnectLocalhost(port, 1000) ? "RUNNING" : "STOPPED";
    }

    @Override
    public VerifyResult verify(TaskContext ctx) throws Exception {
        String home = defaultIfBlank(ctx.get("resolvedHome"), ctx.getRequired("installDir"));
        Path exe = Paths.get(home, "nginx.exe");
        runner.runChecked(
                Arrays.asList(exe.toString(), "-v"),
                Paths.get(home),
                Duration.ofSeconds(20),
                ctx::log);
        return VerifyResult.ok(I18n.t("verify.success", "Nginx"));
    }

    private String buildConf(int port) {
        return "worker_processes  1;\n"
                + "events { worker_connections  1024; }\n"
                + "http {\n"
                + "    include       mime.types;\n"
                + "    default_type  application/octet-stream;\n"
                + "    sendfile      on;\n"
                + "    keepalive_timeout 65;\n"
                + "    server {\n"
                + "        listen       " + port + ";\n"
                + "        server_name  localhost;\n"
                + "        location / {\n"
                + "            root   html;\n"
                + "            index  index.html index.htm;\n"
                + "        }\n"
                + "    }\n"
                + "}\n";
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

