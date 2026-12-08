package com.rigsemble.catalog;

import com.rigsemble.build.Build;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The measurements that the compatibility checks rely on. Sources are in docs/PART-SOURCES.md. */
class MeasurementsTest {

    private final Catalog catalog = SampleCatalog.create();

    @Test
    void graphicsCardLengths() {
        assertEquals(List.of(244, 267, 304),
                catalog.parts(Category.GPU).stream().map(p -> ((Gpu) p).lengthMm()).toList());
    }

    @Test
    void caseLimits() {
        assertEquals(List.of(List.of(430, 174, 360), List.of(410, 170, 360), List.of(280, 150, 240)),
                catalog.parts(Category.CASE).stream().map(p -> (Case) p)
                        .map(c -> List.of(c.maxGpuMm(), c.maxCoolerMm(), c.maxRadiatorMm())).toList());
    }

    @Test
    void coolers() {
        assertEquals(List.of("cool-ak400 9500 220", "cool-ak620 15500 260", "cool-le520 21000 220", "cool-le720 29500 250",
                        "cool-basic 3500 65"),
                catalog.parts(Category.COOLER).stream().map(p -> (Cooler) p)
                        .map(c -> c.id() + " " + c.pricePkr() + " " + c.coolingW()).toList());
    }

    @Test
    void memoryTypes() {
        assertEquals(List.of(MemoryType.DDR5, MemoryType.DDR5, MemoryType.DDR4),
                catalog.parts(Category.MOTHERBOARD).stream().map(p -> ((Motherboard) p).memoryType()).toList());
        assertEquals(List.of(MemoryType.DDR5, MemoryType.DDR5, MemoryType.DDR4),
                catalog.parts(Category.MEMORY).stream().map(p -> ((Memory) p).memoryType()).toList());
    }

    @Test
    void theSuggestedPcIncludesACooler() {
        Build starter = Build.starter(catalog);
        assertEquals("cool-ak400", starter.cooler().id());
        assertEquals(529_000, starter.totalPkr());
    }
}
