package com.codex.devenv.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class CommandRunner {

    public CommandResult run(List<String> command, Path workDir, Duration timeout, Consumer<String> lineConsumer)
            throws Exception {
        return runWithInput(command, workDir, timeout, lineConsumer, null);
    }

    public CommandResult runWithInput(
            List<String> command,
            Path workDir,
            Duration timeout,
            Consumer<String> lineConsumer,
            String stdinText) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(command);
        if (workDir != null) {
            builder.directory(workDir.toFile());
        }
        builder.redirectErrorStream(true);
        Process process = builder.start();

        List<String> output = Collections.synchronizedList(new ArrayList<String>());
        Thread outputThread = new Thread(new Runnable() {
            @Override
            public void run() {
                readOutput(process, output, lineConsumer);
            }
        });
        outputThread.setDaemon(true);
        outputThread.start();
        writeInput(process, stdinText);

        boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException(
                    "Command timeout: " + CommandExecutionException.sanitizeCommandLine(command));
        }
        outputThread.join();
        int exit = process.exitValue();
        return new CommandResult(exit, output);
    }

    public CommandResult runChecked(
            List<String> command,
            Path workDir,
            Duration timeout,
            Consumer<String> lineConsumer) throws Exception {
        CommandResult result = run(command, workDir, timeout, lineConsumer);
        if (result.exitCode() != 0) {
            throw new CommandExecutionException(command, result.exitCode(), result.tail(50));
        }
        return result;
    }

    private void writeInput(Process process, String stdinText) {
        try (OutputStream os = process.getOutputStream()) {
            if (stdinText != null && !stdinText.isEmpty()) {
                os.write(stdinText.getBytes(StandardCharsets.UTF_8));
            }
            os.flush();
        } catch (IOException ignored) {
            // Child process may have already exited or closed stdin.
        }
    }

    private void readOutput(Process process, List<String> output, Consumer<String> lineConsumer) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.add(line);
                if (lineConsumer != null) {
                    lineConsumer.accept(line);
                }
            }
        } catch (IOException ignored) {
            // Output stream may close early on process termination.
        }
    }

    public static final class CommandResult {
        private final int exitCode;
        private final List<String> outputLines;

        public CommandResult(int exitCode, List<String> outputLines) {
            this.exitCode = exitCode;
            this.outputLines = outputLines;
        }

        public int exitCode() {
            return exitCode;
        }

        public List<String> outputLines() {
            return outputLines;
        }

        public String tail(int lineCount) {
            if (outputLines == null || outputLines.isEmpty()) {
                return "";
            }
            int start = Math.max(0, outputLines.size() - lineCount);
            return String.join(System.lineSeparator(), outputLines.subList(start, outputLines.size()));
        }
    }
}
