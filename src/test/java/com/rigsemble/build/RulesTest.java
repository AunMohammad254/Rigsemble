package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each rule on its own: passing, failing, and waiting for parts. */
class RulesTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Compatibility compat = new Compatibility();

    /** The suggested PC with some parts swapped. */
    private Build with(String... ids) {
        Build build = Build.starter(catalog);
        for (String id : ids) {
            build = build.with(catalog.byId(id));
        }
        return build;
    }

    private static void assertPasses(CompatibilityRule rule, Build build, String message) {
        assertEquals(new CheckResult(CheckResult.State.PASSED, message, Set.of()), rule.check(build));
    }

    private static void assertFails(CompatibilityRule rule, Build build, String message, Category... parts) {
        assertEquals(new CheckResult(CheckResult.State.FAILED, message, Set.of(parts)), rule.check(build));
    }

    @Test
    void memoryMustBeTheTypeTheMotherboardTakes() {
        assertPasses(new MemoryRule(), with(), "Memory: DDR5 suits the motherboard");
        assertPasses(new MemoryRule(), with("mb-z790-d4", "ram-32-d4"), "Memory: DDR4 suits the motherboard");
        assertFails(new MemoryRule(), with("ram-32-d4"), "Memory is DDR4, the motherboard takes DDR5",
                Category.MEMORY, Category.MOTHERBOARD);
    }

    @Test
    void theGraphicsCardMustFitTheCase() {
        assertPasses(new ClearanceRule(), with(), "Graphics card: 244 mm long, the case fits 430 mm");
        assertPasses(new ClearanceRule(), with("gpu-rx-7800xt", "case-compact"),
                "Graphics card: 267 mm long, the case fits 280 mm");
        assertFails(new ClearanceRule(), with("gpu-rtx-4090", "case-compact"),
                "Graphics card is 304 mm long, the case fits 280 mm", Category.GPU, Category.CASE);
    }

    @Test
    void theCoolerMustSupportTheSocket() {
        assertPasses(new CoolerSocketRule(), with("cool-basic"), "Cooler supports AM5");
        assertFails(new CoolerSocketRule(), with("cool-basic", "cpu-14700k"), "Cooler doesn't support LGA1700",
                Category.COOLER, Category.CPU);
    }

    @Test
    void theCoolerMustHandleTheProcessor() {
        assertPasses(new CoolingRule(), with("cool-ak620", "cpu-14700k"), "Cooling: 260W cooler for a 253W processor");
        assertPasses(new CoolingRule(), with("cool-basic", "cpu-7600"), "Cooling: 65W cooler for a 65W processor");
        assertFails(new CoolingRule(), with("cpu-14700k"), "Cooler handles 220W, the processor needs 253W", Category.COOLER);
    }

    @Test
    void theCoolerMustFitTheCase() {
        assertPasses(new CoolerSpaceRule(), with(), "Cooler: 155 mm tall, the case fits 174 mm");
        assertFails(new CoolerSpaceRule(), with("case-compact"), "Cooler: 155 mm tall, the case fits only 150 mm",
                Category.COOLER, Category.CASE);
        assertPasses(new CoolerSpaceRule(), with("cool-le520", "case-compact"),
                "Cooler: 240 mm radiator, the case fits a 240 mm radiator");
        assertFails(new CoolerSpaceRule(), with("cool-le720", "case-compact"),
                "Cooler: 360 mm radiator, the case fits only a 240 mm radiator", Category.COOLER, Category.CASE);
    }

    @Test
    void anEmptyBuildHasNoTicksAndNoProblems() {
        List<CheckResult> results = compat.check(Build.empty());
        assertEquals(7, results.size());
        assertTrue(results.stream().allMatch(r -> r.state() == CheckResult.State.WAITING));
        assertTrue(results.stream().noneMatch(CheckResult::ok));
        assertEquals(List.of(), compat.issues(Build.empty()));
        assertFalse(compat.isCompatible(Build.empty()), "an unfinished PC can't be sold");
        assertEquals("Choose a processor and a motherboard to check this", results.getFirst().message());
    }

    @Test
    void aWaitingCheckNamesOnlyWhatIsMissing() {
        Build cpuOnly = Build.empty().with(catalog.byId("cpu-7600"));
        assertEquals("Choose a motherboard to check this", new SocketRule().check(cpuOnly).message());
        assertEquals("Choose a graphics card and a power supply to check this", new PowerRule().check(cpuOnly).message());
        assertEquals("Choose memory to check this",
                new MemoryRule().check(Build.empty().with(catalog.byId("mb-b650"))).message());
    }

    @Test
    void aConflictShowsBeforeTheBuildIsFinished() {
        Build two = Build.empty().with(catalog.byId("cpu-14700k")).with(catalog.byId("mb-b650"));
        assertEquals(1, compat.issues(two).size());
    }
}
