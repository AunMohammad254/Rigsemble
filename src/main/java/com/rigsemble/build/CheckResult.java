package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The outcome of one rule. {@code parts} names the categories at fault and is empty unless the rule failed. */
public record CheckResult(State state, String message, Set<Category> parts) {

    /** WAITING means that the parts needed for the check aren't chosen yet. */
    public enum State { PASSED, FAILED, WAITING }

    public CheckResult {
        parts = state == State.FAILED ? Set.copyOf(parts) : Set.of();
    }

    static CheckResult pass(String message) {
        return new CheckResult(State.PASSED, message, Set.of());
    }

    static CheckResult fail(String message, Set<Category> parts) {
        return new CheckResult(State.FAILED, message, parts);
    }

    static CheckResult waiting(String message) {
        return new CheckResult(State.WAITING, message, Set.of());
    }

    /** Whether the check was made and passed. */
    public boolean ok() {
        return state == State.PASSED;
    }

    public boolean failed() {
        return state == State.FAILED;
    }
}
