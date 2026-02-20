package com.codex.devenv.spi;

import com.codex.devenv.core.TaskContext;

public interface Configurator {
    void configure(TaskContext ctx) throws Exception;
}
