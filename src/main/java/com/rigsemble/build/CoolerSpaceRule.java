package com.rigsemble.build;

import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Cooler;

import java.util.Set;

/** The cooler must fit in the case. The cooler itself knows how to tell. */
public final class CoolerSpaceRule extends CompatibilityRule {

    @Override
    protected Set<Category> needs() {
        return Set.of(Category.COOLER, Category.CASE);
    }

    @Override
    protected CheckResult test(Build build) {
        Cooler cooler = build.cooler();
        String size = "Cooler: " + cooler.sizeText() + ", the case fits ";
        String limit = cooler.limitText(build.pcCase());
        return cooler.fits(build.pcCase())
            ? CheckResult.pass(size + limit)
            : CheckResult.fail(size + "only " + limit, needs());
    }
}
