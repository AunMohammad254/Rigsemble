package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Estimates, advice and Auto-build when not every part is chosen or available. */
class UnfinishedBuildTest {

    private final Catalog catalog = SampleCatalog.create();
    private final PerformanceEstimator estimator = new PerformanceEstimator();

    private Build of(String... ids) {
        Build build = Build.empty();
        for (String id : ids) {
            build = build.with(catalog.byId(id));
        }
        return build;
    }

    @Test
    void thereIsNoEstimateUntilItsPartsAreChosen() {
        assertEquals(OptionalInt.empty(), estimator.fps(Build.empty()));
        assertEquals(OptionalInt.empty(), estimator.fps(of("cpu-7800x3d")));
        assertEquals(OptionalInt.of(135), estimator.fps(of("cpu-7800x3d", "gpu-rtx-4070s")));
        assertEquals(OptionalInt.empty(), estimator.score(of("cpu-7800x3d", "gpu-rtx-4070s"), PurposeProfile.GAMING));
        assertEquals(OptionalInt.of(78),
                estimator.score(of("cpu-7800x3d", "gpu-rtx-4070s", "ram-32"), PurposeProfile.GAMING));
    }

    @Test
    void anUnfinishedBuildHasAPlainName() {
        assertEquals("Your Gaming PC", estimator.buildName(Build.empty(), PurposeProfile.GAMING));
        assertEquals("Vanguard Pro", estimator.buildName(of("cpu-7800x3d", "gpu-rtx-4070s"), PurposeProfile.GAMING));
    }

    @Test
    void adviceIsOnlyAboutChosenParts() {
        Advisor advisor = new Advisor();
        assertEquals(List.of(), advisor.advise(Build.empty()));
        assertEquals(List.of("Socket longevity"), advisor.advise(of("cpu-7600")).stream().map(Advice::title).toList());
        assertEquals("32GB DDR4 now. A matching kit can be added later if slots are free.",
                advisor.advise(of("ram-32-d4")).getFirst().text());
    }

    @Test
    void powerAdviceIsWorkedOutFromTheBuild() {
        // 750W covers a 555W draw. Less 110W for small parts and 120W for the processor leaves 325W.
        assertEquals("750W can run a graphics card of up to about 320W with this processor.",
                new Advisor().advise(of("cpu-7800x3d", "psu-750")).getLast().text());
    }

    @Test
    void autoBuildUsesOnlyTheGivenParts() {
        Catalog without = catalog.where(part -> !part.id().equals("cool-basic"));
        Build found = new AutoBuilder().cheapest(without).orElseThrow();
        assertTrue(found.parts().stream().noneMatch(part -> part.id().equals("cool-basic")));
        assertTrue(found.totalPkr() > 399_000);
    }

    @Test
    void autoBuildStaysFastWithManyParts() {
        List<Part> parts = new ArrayList<>(catalog.all());
        for (Category category : Category.values()) {
            List<Part> originals = catalog.parts(category);
            for (int i = originals.size(); i < 10; i++) {
                Part original = originals.get(i % originals.size());
                parts.add(Parts.copy(original, original.id() + "-copy" + i, original.pricePkr() + i));
            }
        }
        Catalog large = new Catalog(parts);
        assertEquals(80, large.all().size());
        for (PurposeProfile purpose : PurposeProfile.all()) {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> new AutoBuilder().find(large, purpose, 700_000));
        }
    }
}
