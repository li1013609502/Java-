package com.codex.devenv.model;

public final class VerifyResult {
    private final boolean success;
    private final String message;

    public VerifyResult(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public boolean success() {
        return success;
    }

    public String message() {
        return message;
    }

    public static VerifyResult ok(String message) {
        return new VerifyResult(true, message);
    }

    public static VerifyResult fail(String message) {
        return new VerifyResult(false, message);
    }
}
