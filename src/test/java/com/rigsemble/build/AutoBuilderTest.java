package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoBuilderTest {

    private final Catalog catalog = SampleCatalog.create();
    private final AutoBuilder auto = new AutoBuilder();
    private final PerformanceEstimator estimator = new PerformanceEstimator();
    private final Compatibility compat = new Compatibility();

    /** Every combination in catalog order, built the plain way. */
    private List<Build> allBuilds(Catalog c) {
        List<Build> out = new ArrayList<>();
        for (Part cpu : c.parts(Category.CPU))
            for (Part gpu : c.parts(Category.GPU))
                for (Part mb : c.parts(Category.MOTHERBOARD))
                    for (Part ram : c.parts(Category.MEMORY))
                        for (Part ssd : c.parts(Category.STORAGE))
                            for (Part psu : c.parts(Category.PSU))
                                for (Part cs : c.parts(Category.CASE))
                                    for (Part cooler : c.parts(Category.COOLER))
                                        out.add(Build.empty().with(cooler).with(cpu).with(gpu).with(mb).with(ram).with(ssd).with(psu).with(cs));
        return out;
    }

    private Optional<Build> bruteForce(Catalog c, PurposeProfile purpose, long budget) {
        Build best = null;
        for (Build b : allBuilds(c)) {
            if (b.totalPkr() > budget || !compat.isCompatible(b)) {
                continue;
            }
            if (best == null) {
                best = b;
                continue;
            }
            int s = estimator.score(b, purpose).orElseThrow();
            int bs = estimator.score(best, purpose).orElseThrow();
            if (s > bs || (s == bs && b.totalPkr() < best.totalPkr())) {
                best = b;
            }
        }
        return Optional.ofNullable(best);
    }

    @Test
    void cheapestSampleBuildIs399000() {
        assertEquals(399_000, auto.cheapest(catalog).orElseThrow().totalPkr());
    }

    @Test
    void budgetBoundary() {
        for (PurposeProfile p : PurposeProfile.all()) {
            assertEquals(399_000, auto.find(catalog, p, 410_000).orElseThrow().totalPkr());
            assertEquals(399_000, auto.find(catalog, p, 399_000).orElseThrow().totalPkr());
            assertTrue(auto.find(catalog, p, 398_999).isEmpty());
            assertTrue(auto.find(catalog, p, 390_000).isEmpty());
        }
    }

    @Test
    void largeBudgetGivesCompatibleBuildWithinBudget() {
        for (PurposeProfile p : PurposeProfile.all()) {
            Build b = auto.find(catalog, p, 1_200_000).orElseThrow();
            assertTrue(compat.isCompatible(b));
            assertTrue(b.totalPkr() <= 1_200_000);
        }
    }

    @Test
    void matchesBruteForceForEveryPurposeAndBudget() {
        long[] budgets = {399_000, 410_000, 450_000, 500_000, 560_000, 650_000, 700_000, 800_000, 900_000, 1_000_000, 1_200_000, 5_000_000};
        for (PurposeProfile p : PurposeProfile.all()) {
            for (long budget : budgets) {
                assertEquals(bruteForce(catalog, p, budget), auto.find(catalog, p, budget), p + " @ " + budget);
            }
        }
    }

    @Test
    void cheapestMatchesBruteForce() {
        Build expected = null;
        for (Build b : allBuilds(catalog)) {
            if (compat.isCompatible(b) && (expected == null || b.totalPkr() < expected.totalPkr())) {
                expected = b;
            }
        }
        assertEquals(expected, auto.cheapest(catalog).orElseThrow());
    }

    @Test
    void missingCategoryGivesEmpty() {
        List<Part> noCase = catalog.all().stream().filter(p -> p.category() != Category.CASE).toList();
        Catalog partial = new Catalog(noCase);
        assertTrue(auto.find(partial, PurposeProfile.GAMING, 10_000_000).isEmpty());
        assertTrue(auto.cheapest(partial).isEmpty());
        assertTrue(auto.find(new Catalog(List.of()), PurposeProfile.GAMING, 10_000_000).isEmpty());
    }

    @Test
    void ties_firstInCatalogOrderWins() {
        // Two identical-price, identical-score cases: the first listed must win.
        List<Part> parts = new ArrayList<>(catalog.all());
        parts.removeIf(p -> p.category() == Category.CASE);
        parts.add(new com.rigsemble.catalog.Case("case-a", "A", "A", "a", 30_000, 600, 460, true, 430, 174, 360));
        parts.add(new com.rigsemble.catalog.Case("case-b", "B", "B", "b", 30_000, 600, 460, true, 430, 174, 360));
        Catalog tied = new Catalog(parts);
        assertEquals("case-a", auto.find(tied, PurposeProfile.GAMING, 10_000_000).orElseThrow().pcCase().id());
        assertEquals("case-a", auto.cheapest(tied).orElseThrow().pcCase().id());
    }

    @Test
    void worksOnACatalogWithOneComboOnly() {
        List<Part> parts = new ArrayList<>();
        for (Category c : Category.values()) {
            parts.add(catalog.parts(c).getFirst());
        }
        Catalog tiny = new Catalog(parts);
        assertEquals(Build.starter(tiny), auto.find(tiny, PurposeProfile.EDITING, 529_000).orElseThrow());
        assertTrue(auto.find(tiny, PurposeProfile.EDITING, 528_999).isEmpty());
    }

    /** Many parts, of which no case has room for any cooler: the slowest search there is. */
    @Test
    void anImpossibleSearchIsFastToo() {
        Catalog sample = SampleCatalog.create();
        List<Part> parts = new ArrayList<>();
        for (Category category : Category.values()) {
            for (int i = 0; i < 10; i++) {
                List<Part> options = sample.parts(category);
                Part part = category == Category.CASE ? sample.byId("case-compact")
                        : category == Category.COOLER ? sample.byId(i % 2 == 0 ? "cool-ak620" : "cool-le720")
                        : options.get(i % options.size());
                parts.add(Parts.copy(part, part.id() + "-" + i, part.pricePkr() + i));
            }
        }
        Catalog catalog = new Catalog(parts);
        AutoBuilder builder = new AutoBuilder();
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            assertTrue(builder.find(catalog, PurposeProfile.GAMING, 1_200_000).isEmpty());
            assertTrue(builder.cheapest(catalog).isEmpty());
        });
    }
}
