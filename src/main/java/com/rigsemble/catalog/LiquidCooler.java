package com.rigsemble.catalog;

import java.util.Map;
import java.util.Set;

/** Pumps liquid from the processor to a radiator. It fits if the case has room for the radiator. */
public final class LiquidCooler extends Cooler {

    private final int radiatorMm;

    public LiquidCooler(String id, String name, String shortName, String spec, long pricePkr, int coolingW, Set<Socket> sockets,
                        int radiatorMm) {
        super(id, name, shortName, spec, pricePkr, coolingW, sockets);
        this.radiatorMm = radiatorMm;
    }

    @Override
    public int radiatorMm() {
        return radiatorMm;
    }

    @Override
    public boolean fits(Case pcCase) {
        return radiatorMm <= pcCase.maxRadiatorMm();
    }

    @Override
    public String sizeText() {
        return radiatorMm + " mm radiator";
    }

    @Override
    public String limitText(Case pcCase) {
        return "a " + pcCase.maxRadiatorMm() + " mm radiator";
    }

    @Override
    public LiquidCooler withPrice(long pricePkr) {
        return new LiquidCooler(id(), name(), shortName(), spec(), pricePkr, coolingW(), sockets(), radiatorMm);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of("cooling_w", coolingW(), "sockets", socketNames(), "radiator_mm", radiatorMm);
    }
}
