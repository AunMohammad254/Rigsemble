package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The CPU and motherboard must share a socket. */
public final class SocketRule extends CompatibilityRule {

    @Override
    protected Set<Category> needs() {
        return Set.of(Category.CPU, Category.MOTHERBOARD);
    }

    @Override
    protected CheckResult test(Build build) {
        var cpu = build.cpu();
        var board = build.motherboard();
        if (cpu.socket() == board.socket()) {
            return CheckResult.pass("CPU ↔ board socket: " + cpu.socket());
        }
        return CheckResult.fail(
            "Socket mismatch: " + cpu.shortName() + " is " + cpu.socket() + ", board is " + board.socket(), needs());
    }
}
