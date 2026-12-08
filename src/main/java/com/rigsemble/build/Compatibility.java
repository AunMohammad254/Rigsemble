package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.List;

/** Runs the compatibility rules over a build. A build with any issue must never be sold. */
public final class Compatibility {

    private final List<CompatibilityRule> rules;

    public Compatibility() {
        this.rules = List.of(new SocketRule(), new PowerRule(), new MemoryRule(), new ClearanceRule(),
            new CoolerSocketRule(), new CoolingRule(), new CoolerSpaceRule());
    }

    /** One result per rule, in order: socket, power, memory, graphics card space, then the cooler's socket, rating and space. */
    public List<CheckResult> check(Build build) {
        return rules.stream().map(r -> r.check(build)).toList();
    }

    /** Only the failing results, in rule order. */
    public List<CheckResult> issues(Build build) {
        return check(build).stream().filter(CheckResult::failed).toList();
    }

    /** Whether a check that involves this category fails. Faster than {@link #issues} after changing one part. */
    boolean hasIssueWith(Build build, Category category) {
        for (CompatibilityRule rule : rules) {
            if (rule.needs().contains(category) && rule.check(build).failed()) {
                return true;
            }
        }
        return false;
    }

    /** Whether every part is chosen and no check fails. */
    public boolean isCompatible(Build build) {
        return build.isComplete() && issues(build).isEmpty();
    }

    /** The highest draw that a power supply of this size covers with the same headroom. */
    static int maxDrawW(int supplyW) {
        return supplyW * 100 / 135;
    }

    /** Draw x 1.35 rounded up to the next 50W. */
    public static int requiredWatts(int drawW) {
        return Math.ceilDiv(drawW * 135, 5000) * 50;
    }
}
