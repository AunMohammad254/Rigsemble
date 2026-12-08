package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The memory must be the type that the motherboard takes. */
public final class MemoryRule extends CompatibilityRule {

    @Override
    protected Set<Category> needs() {
        return Set.of(Category.MEMORY, Category.MOTHERBOARD);
    }

    @Override
    protected CheckResult test(Build build) {
        var type = build.memory().memoryType();
        var wanted = build.motherboard().memoryType();
        return type == wanted
            ? CheckResult.pass("Memory: " + type + " suits the motherboard")
            : CheckResult.fail("Memory is " + type + ", the motherboard takes " + wanted, needs());
    }
}
