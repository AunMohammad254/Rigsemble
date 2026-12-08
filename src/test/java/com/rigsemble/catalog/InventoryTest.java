package com.rigsemble.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Inventory inventory = Inventory.of(catalog, 2);

    @Test
    void stockNeverGoesBelowZero() {
        StockItem item = inventory.item("cpu-7600");
        item.take(2);
        assertEquals(0, item.quantity());
        assertThrows(IllegalStateException.class, () -> item.take(1));
        assertEquals(0, item.quantity());
        item.putBack(1);
        assertEquals(1, item.quantity());
        assertThrows(IllegalArgumentException.class, () -> item.setQuantity(-1));
        assertThrows(IllegalArgumentException.class, () -> item.take(-1));
        assertThrows(IllegalArgumentException.class, () -> item.putBack(0));
    }

    @Test
    void soldOutPartsAreShownButNotAvailable() {
        Part part = catalog.byId("cpu-7600");
        assertTrue(inventory.isAvailable(part));
        inventory.item("cpu-7600").take(2);
        assertFalse(inventory.isAvailable(part));
        assertTrue(inventory.visibleCatalog().all().contains(part));
    }

    @Test
    void hiddenPartsDisappearForCustomers() {
        Part part = catalog.byId("cpu-7600");
        inventory.hide("cpu-7600");
        assertFalse(inventory.visibleCatalog().all().contains(part));
        assertFalse(inventory.isAvailable(part));
        inventory.show("cpu-7600");
        assertTrue(inventory.isAvailable(part));
    }

    @Test
    void theLastVisiblePartOfATypeStays() {
        inventory.hide("psu-750");
        assertThrows(IllegalStateException.class, () -> inventory.hide("psu-1000"));
        assertFalse(inventory.item("psu-1000").hidden());
    }

    @Test
    void shortagesNameEveryPartThatRunsOut() {
        assertEquals(List.of(), inventory.shortages(Map.of("cpu-7600", 2, "psu-750", 1)));
        assertEquals(List.of(catalog.byId("cpu-7600")), inventory.shortages(Map.of("cpu-7600", 3, "psu-750", 2)));
        inventory.hide("psu-750");
        assertEquals(List.of(catalog.byId("psu-750")), inventory.shortages(Map.of("psu-750", 1)));
    }
}
