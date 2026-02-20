package com.codex.devenv.spi;

import com.codex.devenv.core.TaskContext;

public interface ServiceController {
    void start(TaskContext ctx) throws Exception;

    void stop(TaskContext ctx) throws Exception;

    String status(TaskContext ctx) throws Exception;
}
