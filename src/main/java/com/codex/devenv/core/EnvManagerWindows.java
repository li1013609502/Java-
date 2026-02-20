package com.codex.devenv.core;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

public final class EnvManagerWindows {
    private final CommandRunner runner;

    public EnvManagerWindows(CommandRunner runner) {
        this.runner = runner;
    }

    public void setUserEnv(String key, String value, TaskContext ctx) throws Exception {
        String script = "$ErrorActionPreference='Stop'; "
                + "[Environment]::SetEnvironmentVariable('"
                + escape(key) + "','" + escape(value) + "','User')";
        runPowerShell(script, ctx);
    }

    public void appendUserPath(String pathPart, TaskContext ctx) throws Exception {
        String script = "$ErrorActionPreference='Stop'; "
                + "$cur=[Environment]::GetEnvironmentVariable('Path','User'); "
                + "if([string]::IsNullOrWhiteSpace($cur)){ $cur='' }; "
                + "$part='" + escape(pathPart) + "'; "
                + "$items=@(); if($cur.Length -gt 0){$items=$cur.Split(';')}; "
                + "if(-not ($items -contains $part)){ "
                + "  $new = if($cur.Length -gt 0){$cur + ';' + $part}else{$part}; "
                + "  [Environment]::SetEnvironmentVariable('Path',$new,'User') "
                + "}";
        runPowerShell(script, ctx);
    }

    private void runPowerShell(String script, TaskContext ctx) throws Exception {
        ctx.log("Writing user environment variables");
        List<String> command = Arrays.asList(
                "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", script);
        CommandRunner.CommandResult result = runner.run(command, null, Duration.ofMinutes(1), ctx::log);
        if (result.exitCode() != 0) {
            throw new IllegalStateException("Environment update failed: " + result.tail(20));
        }
    }

    private String escape(String text) {
        return text.replace("'", "''");
    }
}
