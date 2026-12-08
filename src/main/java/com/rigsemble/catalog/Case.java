package com.rigsemble.catalog;

public final class Case extends Part {

    private final int widthPx;
    private final int heightPx;
    private final boolean glass;

    public Case(String id, String name, String shortName, String spec, long pricePkr, int widthPx, int heightPx, boolean glass) {
        super(id, name, shortName, spec, pricePkr);
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.glass = glass;
    }

    public int widthPx() {
        return widthPx;
    }

    public int heightPx() {
        return heightPx;
    }

    public boolean glass() {
        return glass;
    }

    @Override
    public Category category() {
        return Category.CASE;
    }
}
