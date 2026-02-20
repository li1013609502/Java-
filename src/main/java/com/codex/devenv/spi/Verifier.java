package com.codex.devenv.spi;

import com.codex.devenv.core.TaskContext;
import com.codex.devenv.model.VerifyResult;

public interface Verifier {
    VerifyResult verify(TaskContext ctx) throws Exception;
}
