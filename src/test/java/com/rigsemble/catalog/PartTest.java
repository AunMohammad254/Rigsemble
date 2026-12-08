package com.rigsemble.catalog;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PartTest {

    @Test
    void aNewPriceKeepsEverythingElse() throws Exception {
        for (Part part : SampleCatalog.create().all()) {
            Part changed = part.withPrice(123);
            assertEquals(123, changed.pricePkr());
            assertSame(part.getClass(), changed.getClass());
            for (Class<?> c = part.getClass(); c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers()) && !field.getName().equals("pricePkr")) {
                        field.setAccessible(true);
                        assertEquals(field.get(part), field.get(changed), part.id() + " " + field.getName());
                    }
                }
            }
        }
    }

    @Test
    void aPriceMustBeAboveZero() {
        Part part = SampleCatalog.create().all().getFirst();
        assertThrows(IllegalArgumentException.class, () -> part.withPrice(0));
        assertThrows(IllegalArgumentException.class, () -> part.withPrice(-5));
    }
}
