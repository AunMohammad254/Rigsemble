package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;

/** The graphics card must not be longer than the case allows. */
public final class ClearanceRule extends CompatibilityRule {

    @Override
    protected Set<Category> needs() {
        return Set.of(Category.GPU, Category.CASE);
    }

    @Override
    protected CheckResult test(Build build) {
        int length = build.gpu().lengthMm();
        int limit = build.pcCase().maxGpuMm();
        return length <= limit
            ? CheckResult.pass("Graphics card: " + length + " mm long, the case fits " + limit + " mm")
            : CheckResult.fail("Graphics card is " + length + " mm long, the case fits " + limit + " mm", needs());
    }
}
