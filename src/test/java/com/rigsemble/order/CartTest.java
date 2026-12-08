package com.rigsemble.order;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CartTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Build starter = Build.starter(catalog);

    @Test
    void incompatibleBuildIsRefused() {
        Build bad = starter.with(catalog.byId("cpu-14700k"));
        Cart cart = new Cart();
        assertThrows(IllegalArgumentException.class, () -> cart.add("Bad", bad));
        assertTrue(cart.lines().isEmpty());
        assertEquals(0, cart.itemCount());
    }

    @Test
    void changingTheBuildersBuildLeavesTheCartLineAlone() {
        Cart cart = new Cart();
        Build mine = starter;
        CartLine line = cart.add("Vanguard", mine);
        mine = mine.with(catalog.byId("cpu-7600"));
        assertEquals(catalog.byId("cpu-7800x3d"), cart.lines().getFirst().build().cpu());
        assertEquals(starter.totalPkr(), line.unitPricePkr());
        assertNotEquals(mine, line.build());
    }

    @Test
    void quantityTwoDoublesSubtotal() {
        Cart cart = new Cart();
        CartLine line = cart.add("Vanguard", starter);
        assertEquals(529_000, cart.subtotalPkr());
        cart.setQuantity(line.id(), 2);
        assertEquals(1_058_000, cart.subtotalPkr());
        assertEquals(2, cart.itemCount());
        assertEquals(1_058_000, cart.lines().getFirst().totalPkr());
    }

    @Test
    void quantityLimits() {
        Cart cart = new Cart();
        UUID id = cart.add("A", starter).id();
        cart.setQuantity(id, 10);
        assertEquals(10, cart.itemCount());
        assertThrows(IllegalArgumentException.class, () -> cart.setQuantity(id, 0));
        assertThrows(IllegalArgumentException.class, () -> cart.setQuantity(id, 11));
        assertEquals(10, cart.itemCount());
        assertThrows(NoSuchElementException.class, () -> cart.setQuantity(UUID.randomUUID(), 2));
    }

    @Test
    void sameBuildTwiceMakesTwoLinesInOrder() {
        Cart cart = new Cart();
        CartLine a = cart.add("A", starter);
        CartLine b = cart.add("B", starter);
        assertNotEquals(a.id(), b.id());
        assertEquals(List.of(a, b), cart.lines());
        cart.setQuantity(b.id(), 3);
        assertEquals(4, cart.itemCount());
    }

    @Test
    void removeAndClear() {
        Cart cart = new Cart();
        CartLine a = cart.add("A", starter);
        cart.add("B", starter);
        cart.remove(UUID.randomUUID());
        assertEquals(2, cart.lines().size());
        cart.remove(a.id());
        assertEquals(1, cart.lines().size());
        cart.clear();
        assertTrue(cart.lines().isEmpty());
        assertEquals(0, cart.subtotalPkr());
    }

    @Test
    void linesIsAnUnmodifiableSnapshot() {
        Cart cart = new Cart();
        cart.add("A", starter);
        List<CartLine> snapshot = cart.lines();
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        cart.add("B", starter);
        assertEquals(1, snapshot.size());
    }
}
