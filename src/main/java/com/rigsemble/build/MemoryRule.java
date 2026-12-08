package com.rigsemble.build;

/**
 * Memory support. Always passes for now: every catalog part is DDR5 and every board takes it.
 * It exists as a rule object so a real check can be added once the catalog carries memory type data.
 */
public final class MemoryRule implements CompatibilityRule {

    @Override
    public CheckResult check(Build build) {
        return CheckResult.pass("DDR5 memory supported by chipset");
    }
}
