package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The CPU and motherboard must share a socket. */
public final class SocketRule implements CompatibilityRule {

    @Override
    public CheckResult check(Build build) {
        var cpu = build.cpu();
        var board = build.motherboard();
        if (cpu.socket() == board.socket()) {
            return CheckResult.pass("CPU ↔ board socket: " + cpu.socket());
        }
        return CheckResult.fail(
            "Socket mismatch: " + cpu.shortName() + " is " + cpu.socket() + ", board is " + board.socket(),
            Set.of(Category.CPU, Category.MOTHERBOARD));
    }
}
