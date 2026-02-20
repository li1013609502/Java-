package com.codex.devenv.spi;

import com.codex.devenv.core.TaskContext;

public interface Installer {
    void install(TaskContext ctx) throws Exception;
}
