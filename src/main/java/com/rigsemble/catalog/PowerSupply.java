package com.rigsemble.catalog;

import java.util.Map;

/** A power supply. Its watts limit what the other parts may use. */
public final class PowerSupply extends Part {

    private final int watts;
    private final int widthPx;

    public PowerSupply(String id, String name, String shortName, String spec, long pricePkr, int watts, int widthPx) {
        super(id, name, shortName, spec, pricePkr);
        this.watts = watts;
        this.widthPx = widthPx;
    }

    public int watts() {
        return watts;
    }

    public int widthPx() {
        return widthPx;
    }

    @Override
    public Category category() {
        return Category.PSU;
    }

    @Override
    public PowerSupply withPrice(long pricePkr) {
        return new PowerSupply(id(), name(), shortName(), spec(), pricePkr, watts, widthPx);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of("watts", watts, "width_px", widthPx);
    }
}
