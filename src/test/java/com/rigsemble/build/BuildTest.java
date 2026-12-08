package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildTest {

    private final Catalog catalog = SampleCatalog.create();

    @Test
    void anEmptyBuildHasNothingAndCostsNothing() {
        Build empty = Build.empty();
        assertFalse(empty.isComplete());
        assertEquals(List.of(Category.values()), empty.missing());
        assertEquals(0, empty.totalPkr());
        assertEquals(Optional.empty(), empty.find(Category.CPU));
        assertThrows(IllegalStateException.class, empty::cpu);
    }

    @Test
    void partsCanBeAddedAndRemoved() {
        Build one = Build.empty().with(catalog.byId("cpu-7600"));
        assertTrue(one.has(Category.CPU));
        assertEquals(58_500, one.totalPkr());
        assertEquals(Build.empty(), one.without(Category.CPU));
        assertTrue(one.has(Category.CPU), "the original is unchanged");
    }

    @Test
    void aBuildIsCompleteOnlyWithEveryPart() {
        Build starter = Build.starter(catalog);
        assertTrue(starter.isComplete());
        for (Category category : Category.values()) {
            Build without = starter.without(category);
            assertFalse(without.isComplete());
            assertEquals(List.of(category), without.missing());
        }
    }
}
