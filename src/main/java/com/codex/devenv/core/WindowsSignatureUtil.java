package com.codex.devenv.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

public final class WindowsSignatureUtil {
    private WindowsSignatureUtil() {
    }

    public static void requireValidAuthenticode(Path file, CommandRunner runner, TaskContext ctx, String componentName)
            throws Exception {
        if (file == null || !Files.exists(file)) {
            throw new IllegalArgumentException("Installer file not found: " + file);
        }
        String script = "$sig = Get-AuthenticodeSignature -FilePath '" + escapePs(file.toAbsolutePath().toString()) + "'; "
                + "Write-Output ('STATUS=' + $sig.Status); "
                + "if ($sig.SignerCertificate -ne $null) { Write-Output ('SUBJECT=' + $sig.SignerCertificate.Subject) }";
        List<String> cmd = Arrays.asList(
                "powershell",
                "-NoProfile",
                "-ExecutionPolicy",
                "Bypass",
                "-Command",
                script);
        CommandRunner.CommandResult result = runner.run(cmd, null, Duration.ofMinutes(1), ctx == null ? null : ctx::log);
        if (result.exitCode() != 0) {
            throw new IllegalStateException("Failed to verify installer signature for " + componentName);
        }

        String status = "";
        String subject = "";
        for (String line : result.outputLines()) {
            if (line == null) {
                continue;
            }
            String trimmed = line.trim();
            if (trimmed.startsWith("STATUS=")) {
                status = trimmed.substring("STATUS=".length()).trim();
            } else if (trimmed.startsWith("SUBJECT=")) {
                subject = trimmed.substring("SUBJECT=".length()).trim();
            }
        }
        if (!"Valid".equalsIgnoreCase(status)) {
            throw new IllegalStateException(
                    "Installer signature validation failed for " + componentName + ": status=" + status);
        }
        if (ctx != null && subject != null && !subject.isEmpty()) {
            ctx.log(componentName + " installer signer: " + subject);
        }
    }

    private static String escapePs(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("'", "''");
    }
}
