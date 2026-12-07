package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The outcome of one rule. {@code parts} names the categories at fault and is empty when {@code ok}. */
public record CheckResult(boolean ok, String message, Set<Category> parts) {

    public CheckResult {
        parts = ok ? Set.of() : Set.copyOf(parts);
    }

    static CheckResult pass(String message) {
        return new CheckResult(true, message, Set.of());
    }

    static CheckResult fail(String message, Set<Category> parts) {
        return new CheckResult(false, message, parts);
    }
}
