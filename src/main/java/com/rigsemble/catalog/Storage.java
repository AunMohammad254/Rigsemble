package com.rigsemble.catalog;

import java.util.Map;

/** A storage drive. It fits in every PC, so it adds nothing to what all parts have. */
public final class Storage extends Part {

    public Storage(String id, String name, String shortName, String spec, long pricePkr) {
        super(id, name, shortName, spec, pricePkr);
    }

    @Override
    public Category category() {
        return Category.STORAGE;
    }

    @Override
    public Storage withPrice(long pricePkr) {
        return new Storage(id(), name(), shortName(), spec(), pricePkr);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of();
    }
}
