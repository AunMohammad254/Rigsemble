package com.rigsemble.catalog;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleCatalogTest {

    private final Catalog catalog = SampleCatalog.create();

    @Test
    void hasExpectedPartCountPerCategory() {
        assertEquals(List.of(3, 5, 3, 3, 3, 2, 2, 3),
            Arrays.stream(Category.values()).map(c -> catalog.parts(c).size()).toList());
    }

    @Test
    void categoryLabels() {
        assertEquals(List.of("Processor", "Cooler", "Graphics", "Motherboard", "Memory", "Storage", "Power", "Case"),
            Arrays.stream(Category.values()).map(Category::label).toList());
    }

    @Test
    void looksUpByIdAndRejectsUnknown() {
        assertEquals(585_000, catalog.byId("gpu-rtx-4090").pricePkr());
        NoSuchElementException e = assertThrows(NoSuchElementException.class, () -> catalog.byId("nope"));
        assertTrue(e.getMessage().contains("nope"));
    }

    @Test
    void idsAndPrices() {
        List<String> expected = List.of(
            "cpu-7800x3d:112000", "cpu-7600:58500", "cpu-14700k:118000",
            "cool-ak400:9500", "cool-ak620:15500", "cool-le520:21000", "cool-le720:29500", "cool-basic:3500",
            "gpu-rtx-4070s:189000", "gpu-rx-7800xt:162000", "gpu-rtx-4090:585000",
            "mb-b650:72000", "mb-z790:68000", "mb-z790-d4:64000",
            "ram-32:34500", "ram-64:66000", "ram-32-d4:24000",
            "ssd-990pro:41000", "ssd-sn770:21500",
            "psu-750:29000", "psu-1000:46000",
            "case-o11:42000", "case-h5:26000", "case-compact:18000");
        assertEquals(expected, catalog.all().stream().map(p -> p.id() + ":" + p.pricePkr()).toList());
    }

    @Test
    void partsReportTheirCategory() {
        for (Category c : Category.values()) {
            for (Part p : catalog.parts(c)) {
                assertEquals(c, p.category());
            }
        }
    }

    @Test
    void namesShortNamesAndSpecsComeFromPrototype() {
        Part cpu = catalog.byId("cpu-7800x3d");
        assertEquals("AMD Ryzen 7 7800X3D", cpu.name());
        assertEquals("Ryzen 7 7800X3D", cpu.shortName());
        assertEquals("8C/16T · AM5 · 120W", cpu.spec());
        Part ram = catalog.byId("ram-32");
        assertEquals("32GB DDR5-6000 CL30", ram.name());
        assertEquals(ram.name(), ram.shortName());
    }

    @Test
    void cpuFields() {
        Cpu c = (Cpu) catalog.byId("cpu-14700k");
        assertEquals(Socket.LGA1700, c.socket());
        assertEquals(253, c.tdpW());
        assertEquals(90, c.score());
    }

    @Test
    void gpuFields() {
        Gpu a = (Gpu) catalog.byId("gpu-rtx-4070s");
        Gpu b = (Gpu) catalog.byId("gpu-rx-7800xt");
        Gpu c = (Gpu) catalog.byId("gpu-rtx-4090");
        assertEquals(List.of(220, 263, 450), List.of(a.tdpW(), b.tdpW(), c.tdpW()));
        assertEquals(List.of(72, 69, 100), List.of(a.score(), b.score(), c.score()));
        assertEquals(List.of(300, 322, 372), List.of(a.lengthPx(), b.lengthPx(), c.lengthPx()));
        assertEquals(List.of(40, 46, 60), List.of(a.heightPx(), b.heightPx(), c.heightPx()));
        assertEquals(List.of(2, 2, 3), List.of(a.fans(), b.fans(), c.fans()));
    }

    @Test
    void motherboardMemoryPsuAndCaseFields() {
        assertEquals(Socket.AM5, ((Motherboard) catalog.byId("mb-b650")).socket());
        assertEquals(Socket.LGA1700, ((Motherboard) catalog.byId("mb-z790")).socket());
        Memory m = (Memory) catalog.byId("ram-64");
        assertEquals(64, m.capacityGb());
        assertEquals(96, m.score());
        PowerSupply p750 = (PowerSupply) catalog.byId("psu-750");
        PowerSupply p1000 = (PowerSupply) catalog.byId("psu-1000");
        assertEquals(750, p750.watts());
        assertEquals(1000, p1000.watts());
        assertEquals(150, p750.widthPx());
        assertEquals(190, p1000.widthPx());
        Case o11 = (Case) catalog.byId("case-o11");
        Case h5 = (Case) catalog.byId("case-h5");
        assertEquals(600, o11.widthPx());
        assertEquals(460, o11.heightPx());
        assertTrue(o11.glass());
        assertEquals(500, h5.widthPx());
        assertEquals(430, h5.heightPx());
        assertFalse(h5.glass());
    }

    @Test
    void partsAreEqualByClassAndId() {
        Cpu a = (Cpu) catalog.byId("cpu-7600");
        Cpu copy = new Cpu(a.id(), "other", "other", "other", 1, Socket.AM5, 1, 1);
        assertEquals(a, copy);
        assertEquals(a.hashCode(), copy.hashCode());
        assertNotEquals(a, catalog.byId("cpu-7800x3d"));
    }

    @Test
    void returnedListsAreUnmodifiable() {
        assertThrows(UnsupportedOperationException.class, () -> catalog.all().clear());
        assertThrows(UnsupportedOperationException.class, () -> catalog.parts(Category.CPU).clear());
    }

    @Test
    void rejectsDuplicateIds() {
        Part cpu = catalog.byId("cpu-7600");
        assertThrows(IllegalArgumentException.class, () -> new Catalog(List.of(cpu, cpu)));
    }
}
