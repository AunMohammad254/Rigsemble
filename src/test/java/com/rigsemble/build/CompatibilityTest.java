package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.rigsemble.catalog.Category.CPU;
import static com.rigsemble.catalog.Category.MOTHERBOARD;
import static com.rigsemble.catalog.Category.PSU;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompatibilityTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Compatibility compat = new Compatibility();
    private final Build starter = Build.starter(catalog);

    private Part part(String id) {
        return catalog.byId(id);
    }

    @Test
    void starterIsCompatibleWithExpectedTotal() {
        assertEquals(529_000, starter.totalPkr());
        assertEquals(450, starter.drawW());
        assertTrue(compat.isCompatible(starter));
        assertTrue(compat.issues(starter).isEmpty());
    }

    @Test
    void partsAreInCategoryOrderAndUnmodifiable() {
        List<Part> parts = starter.parts();
        assertEquals(Category.values().length, parts.size());
        for (int i = 0; i < parts.size(); i++) {
            assertEquals(Category.values()[i], parts.get(i).category());
        }
        assertThrows(UnsupportedOperationException.class, () -> parts.add(part("cpu-7600")));
        assertSame(starter.cpu(), starter.part(CPU));
        assertEquals(part("case-o11"), starter.pcCase());
    }

    @Test
    void buildsAreEqualWhenPartsAreEqual() {
        assertEquals(starter, Build.starter(catalog));
        assertEquals(starter.hashCode(), Build.starter(catalog).hashCode());
        assertNotEquals(starter, starter.with(part("cpu-7600")));
    }

    @Test
    void withLeavesOriginalUnchanged() {
        Build changed = starter.with(part("cpu-7600"));
        assertEquals(part("cpu-7800x3d"), starter.cpu());
        assertEquals(part("cpu-7600"), changed.cpu());
        assertEquals(starter.gpu(), changed.gpu());
    }

    @Test
    void socketMismatchIsReported() {
        // The 14700K also outgrows the starter's PSU and cooler, so isolate the socket issue with bigger ones.
        var intel = compat.issues(starter.with(part("cpu-14700k")).with(part("psu-1000")).with(part("cool-ak620")));
        assertEquals(1, intel.size());
        assertEquals(Set.of(CPU, MOTHERBOARD), intel.getFirst().parts());
        assertEquals("Socket mismatch: Core i7-14700K is LGA1700, board is AM5", intel.getFirst().message());
    }

    @Test
    void underSpecPsuIsReported() {
        var big = starter.with(part("gpu-rtx-4090"));
        var issues = compat.issues(big);
        assertEquals(1, issues.size());
        assertEquals(Set.of(PSU), issues.getFirst().parts());
        assertEquals("PSU under-spec: 680W draw needs ≥950W with transient headroom", issues.getFirst().message());
        assertTrue(compat.isCompatible(big.with(part("psu-1000"))));
    }

    @Test
    void bigBuildOnThousandWattPsuStillFails() {
        var max = starter.with(part("gpu-rtx-4090")).with(part("cpu-14700k")).with(part("mb-z790")).with(part("psu-1000"))
            .with(part("cool-ak620"));
        assertEquals(1100, Compatibility.requiredWatts(max.drawW()));
        assertFalse(compat.isCompatible(max));
    }

    @Test
    void requiredWattsRoundsUpToNextFifty() {
        assertEquals(1350, Compatibility.requiredWatts(1000));
        assertEquals(1400, Compatibility.requiredWatts(1001));
        assertEquals(50, Compatibility.requiredWatts(37));
        assertEquals(0, Compatibility.requiredWatts(0));
    }

    @Test
    void checkReturnsSevenResultsInOrderWithPassingMessages() {
        var results = compat.check(starter);
        assertEquals(List.of("CPU ↔ board socket: AM5", "Power: 450W draw on 750W unit", "Memory: DDR5 suits the motherboard",
                "Graphics card: 244 mm long, the case fits 430 mm", "Cooler supports AM5",
                "Cooling: 220W cooler for a 120W processor", "Cooler: 155 mm tall, the case fits 174 mm"),
            results.stream().map(CheckResult::message).toList());
        for (var r : results) {
            assertTrue(r.ok());
            assertTrue(r.parts().isEmpty());
        }
    }

    @Test
    void failingResultsComeBackInRuleOrder() {
        var both = starter.with(part("cpu-14700k")).with(part("gpu-rtx-4090"));
        var results = compat.check(both);
        assertFalse(results.get(0).ok());
        assertFalse(results.get(1).ok());
        assertEquals(3, compat.issues(both).size());
        assertTrue(compat.issues(both).get(0).message().startsWith("Socket mismatch"));
    }

    @Test
    void checkResultPartsAreUnmodifiable() {
        var intel = compat.issues(starter.with(part("cpu-14700k"))).getFirst();
        assertThrows(UnsupportedOperationException.class, () -> intel.parts().add(PSU));
    }
}
