package com.codex.devenv.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class CommandExecutionException extends Exception {
    private final List<String> command;
    private final int exitCode;
    private final String outputTail;

    public CommandExecutionException(List<String> command, int exitCode, String outputTail) {
        super(buildMessage(command, exitCode, outputTail));
        this.command = command == null ? Collections.<String>emptyList() : new ArrayList<String>(command);
        this.exitCode = exitCode;
        this.outputTail = outputTail == null ? "" : outputTail;
    }

    public List<String> command() {
        return new ArrayList<String>(command);
    }

    public int exitCode() {
        return exitCode;
    }

    public String outputTail() {
        return outputTail;
    }

    public String commandLine() {
        return sanitizeCommandLine(command);
    }

    private static String buildMessage(List<String> command, int exitCode, String outputTail) {
        String cmd = sanitizeCommandLine(command);
        String tail = outputTail == null ? "" : outputTail;
        return "Command failed: " + cmd + " (exitCode=" + exitCode + ")\n" + tail;
    }

    public static String sanitizeCommandLine(List<String> command) {
        if (command == null || command.isEmpty()) {
            return "";
        }
        List<String> masked = new ArrayList<String>(command.size());
        boolean maskNext = false;
        for (String token : command) {
            String value = token == null ? "" : token;
            String lower = value.toLowerCase(Locale.ROOT);
            if (maskNext) {
                masked.add("***");
                maskNext = false;
                continue;
            }
            if (isSensitiveKey(value, lower)) {
                masked.add(value);
                maskNext = true;
                continue;
            }
            if (isSensitiveInline(value, lower)) {
                masked.add(maskInline(value));
                continue;
            }
            masked.add(value);
        }
        return String.join(" ", masked);
    }

    private static boolean isSensitiveKey(String value, String lower) {
        return "--password".equals(lower)
                || "-password".equals(lower)
                || "password".equals(lower)
                || "--pass".equals(lower)
                || "-p".equals(value);
    }

    private static boolean isSensitiveInline(String value, String lower) {
        return value.startsWith("-p")
                || lower.startsWith("--password=")
                || lower.startsWith("password=");
    }

    private static String maskInline(String original) {
        int idx = original.indexOf('=');
        if (idx > 0) {
            return original.substring(0, idx + 1) + "***";
        }
        if (original.length() > 2 && (original.startsWith("-p") || original.startsWith("-P"))) {
            return original.substring(0, 2) + "***";
        }
        return "***";
    }
}
