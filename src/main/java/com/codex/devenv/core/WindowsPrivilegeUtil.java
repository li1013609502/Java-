package com.codex.devenv.core;

import java.time.Duration;
import java.util.Arrays;

public final class WindowsPrivilegeUtil {
    private WindowsPrivilegeUtil() {
    }

    public static boolean isAdministrator(CommandRunner runner, TaskContext ctx) {
        try {
            CommandRunner.CommandResult result = runner.run(
                    Arrays.asList("net", "session"),
                    null,
                    Duration.ofSeconds(10),
                    ctx == null ? null : ctx::log);
            return result.exitCode() == 0;
        } catch (Exception ex) {
            return false;
        }
    }
}
