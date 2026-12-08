package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;

import java.util.Optional;
import java.util.function.BiPredicate;

/** Finds builds by searching every combination of parts, in catalog order. */
public final class AutoBuilder {

    private final PerformanceEstimator estimator = new PerformanceEstimator();
    private final Compatibility compatibility = new Compatibility();

    /**
     * The compatible build within budget (total at most the budget) with the highest score for the purpose,
     * then the lowest price, then the earliest in catalog order. Empty if none exists.
     */
    public Optional<Build> find(Catalog catalog, PurposeProfile purpose, long budgetPkr) {
        return search(catalog, budgetPkr, (candidate, best) -> {
            int cs = estimator.score(candidate, purpose);
            int bs = estimator.score(best, purpose);
            return cs > bs || (cs == bs && candidate.totalPkr() < best.totalPkr());
        });
    }

    /** The cheapest compatible build; the earliest in catalog order among equals. Empty if none exists. */
    public Optional<Build> cheapest(Catalog catalog) {
        return search(catalog, Long.MAX_VALUE, (candidate, best) -> candidate.totalPkr() < best.totalPkr());
    }

    /** Visits every combination in catalog order; a candidate replaces the best only if strictly better. */
    private Optional<Build> search(Catalog catalog, long budgetPkr, BiPredicate<Build, Build> better) {
        for (Category c : Category.values()) {
            if (catalog.parts(c).isEmpty()) {
                return Optional.empty();
            }
        }
        // Every category has a part, so the starter exists; each level replaces one part of it.
        Build[] best = new Build[1];
        recurse(catalog, 0, Build.starter(catalog), budgetPkr, better, best);
        return Optional.ofNullable(best[0]);
    }

    private void recurse(Catalog catalog, int index, Build current, long budget,
                         BiPredicate<Build, Build> better, Build[] best) {
        Category[] categories = Category.values();
        if (index == categories.length) {
            if (current.totalPkr() <= budget && compatibility.isCompatible(current)
                && (best[0] == null || better.test(current, best[0]))) {
                best[0] = current;
            }
            return;
        }
        for (Part p : catalog.parts(categories[index])) {
            recurse(catalog, index + 1, current.with(p), budget, better, best);
        }
    }
}
