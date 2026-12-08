package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The cooler must have a mount for the processor's socket. */
public final class CoolerSocketRule extends CompatibilityRule {

    @Override
    protected Set<Category> needs() {
        return Set.of(Category.COOLER, Category.CPU);
    }

    @Override
    protected CheckResult test(Build build) {
        var socket = build.cpu().socket();
        return build.cooler().sockets().contains(socket)
            ? CheckResult.pass("Cooler supports " + socket)
            : CheckResult.fail("Cooler doesn't support " + socket, needs());
    }
}
