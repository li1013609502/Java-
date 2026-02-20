package com.codex.devenv.core;

import com.codex.devenv.i18n.I18n;
import java.time.Duration;
import java.util.Arrays;

public final class PrerequisiteChecker {
    private final CommandRunner runner;

    public PrerequisiteChecker(CommandRunner runner) {
        this.runner = runner;
    }

    public void requireCommand(String command, String suggestion, TaskContext ctx) throws Exception {
        CommandRunner.CommandResult result = runner.run(
                Arrays.asList("where", command),
                null,
                Duration.ofSeconds(10),
                ctx == null ? null : ctx::log);
        if (result.exitCode() != 0) {
            String tip = suggestion == null || suggestion.trim().isEmpty()
                    ? ""
                    : ("\n" + I18n.t("error.suggestion") + ": " + suggestion);
            throw new IllegalStateException(I18n.t("error.missingCommand", command) + tip);
        }
    }
}
