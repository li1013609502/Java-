package com.codex.devenv.core;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class TaskContext {
    private final Consumer<String> logConsumer;
    private final IntConsumer progressConsumer;
    private final Consumer<String> statusConsumer;
    private final Path workspace;
    private final Map<String, String> values;

    public TaskContext(
            Consumer<String> logConsumer,
            IntConsumer progressConsumer,
            Consumer<String> statusConsumer,
            Path workspace) {
        this.logConsumer = logConsumer;
        this.progressConsumer = progressConsumer;
        this.statusConsumer = statusConsumer;
        this.workspace = workspace;
        this.values = new ConcurrentHashMap<String, String>();
    }

    public void log(String message) {
        logConsumer.accept(message);
    }

    public void progress(int value) {
        progressConsumer.accept(Math.max(0, Math.min(100, value)));
    }

    public void status(String message) {
        statusConsumer.accept(message == null ? "" : message);
    }

    public Path workspace() {
        return workspace;
    }

    public void put(String key, String value) {
        values.put(key, value);
    }

    public String get(String key) {
        return values.get(key);
    }

    public String getRequired(String key) {
        String value = values.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing context field: " + key);
        }
        return value;
    }
}
