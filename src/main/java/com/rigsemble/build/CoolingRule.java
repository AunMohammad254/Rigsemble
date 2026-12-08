package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The cooler must be rated for at least the power the processor uses. */
public final class CoolingRule extends CompatibilityRule {

    @Override
    protected Set<Category> needs() {
        return Set.of(Category.COOLER, Category.CPU);
    }

    @Override
    protected CheckResult test(Build build) {
        int cooling = build.cooler().coolingW();
        int heat = build.cpu().tdpW();
        return cooling >= heat
            ? CheckResult.pass("Cooling: " + cooling + "W cooler for a " + heat + "W processor")
            : CheckResult.fail("Cooler handles " + cooling + "W, the processor needs " + heat + "W", Set.of(Category.COOLER));
    }
}
