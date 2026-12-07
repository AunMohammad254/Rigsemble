package com.rigsemble.catalog;

public final class Storage extends Part {

    public Storage(String id, String name, String shortName, String spec, long pricePkr) {
        super(id, name, shortName, spec, pricePkr);
    }

    @Override
    public Category category() {
        return Category.STORAGE;
    }
}
