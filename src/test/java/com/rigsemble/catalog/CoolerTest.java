package com.rigsemble.catalog;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoolerTest {

    private final Catalog catalog = SampleCatalog.create();

    private Cooler cooler(String id) {
        return (Cooler) catalog.byId(id);
    }

    private Case pcCase(String id) {
        return (Case) catalog.byId(id);
    }

    @Test
    void anAirCoolerFitsByItsHeight() {
        assertEquals(155, assertInstanceOf(AirCooler.class, cooler("cool-ak400")).heightMm());
        assertTrue(cooler("cool-ak400").fits(pcCase("case-o11")));
        assertFalse(cooler("cool-ak400").fits(pcCase("case-compact")));
        assertEquals("155 mm tall", cooler("cool-ak400").sizeText());
    }

    @Test
    void aLiquidCoolerFitsByItsRadiator() {
        assertEquals(360, assertInstanceOf(LiquidCooler.class, cooler("cool-le720")).radiatorMm());
        assertTrue(cooler("cool-le720").fits(pcCase("case-h5")));
        assertFalse(cooler("cool-le720").fits(pcCase("case-compact")));
        assertTrue(cooler("cool-le520").fits(pcCase("case-compact")));
        assertEquals("360 mm radiator", cooler("cool-le720").sizeText());
    }

    @Test
    void aCoolerThatExactlyReachesTheLimitFits() {
        Case tight = new Case("c", "c", "c", "c", 1, 500, 400, false, 300, 155, 240);
        assertTrue(cooler("cool-ak400").fits(tight));
    }

    @Test
    void theSupportedSocketsCantBeChangedFromOutside() {
        assertEquals(Set.of(Socket.AM5), cooler("cool-basic").sockets());
        assertThrows(UnsupportedOperationException.class, () -> cooler("cool-basic").sockets().add(Socket.LGA1700));
    }
}
