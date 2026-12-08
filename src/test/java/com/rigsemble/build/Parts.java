package com.rigsemble.build;

import com.rigsemble.catalog.Part;

import java.lang.reflect.Field;

/** Test helper: copies of parts under another id. */
public final class Parts {

    private Parts() {
    }

    public static Part copy(Part part, String id, long pricePkr) {
        try {
            Part copy = part.withPrice(pricePkr);
            Field field = Part.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(copy, id);
            return copy;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
