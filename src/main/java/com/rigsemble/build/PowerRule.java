package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The power supply must cover the build's draw plus transient headroom. */
public final class PowerRule implements CompatibilityRule {

    @Override
    public CheckResult check(Build build) {
        int draw = build.drawW();
        int psuW = build.psu().watts();
        int required = Compatibility.requiredWatts(draw);
        if (psuW >= required) {
            return CheckResult.pass("Power: " + draw + "W draw on " + psuW + "W unit");
        }
        return CheckResult.fail(
            "PSU under-spec: " + draw + "W draw needs ≥" + required + "W with transient headroom",
            Set.of(Category.PSU));
    }
}
