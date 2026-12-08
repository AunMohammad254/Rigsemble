package com.rigsemble.catalog;

import java.util.Map;
import java.util.Set;

/** A metal tower with a fan, standing on the processor. It fits if the case is deep enough for its height. */
public final class AirCooler extends Cooler {

    private final int heightMm;

    public AirCooler(String id, String name, String shortName, String spec, long pricePkr, int coolingW, Set<Socket> sockets,
                     int heightMm) {
        super(id, name, shortName, spec, pricePkr, coolingW, sockets);
        this.heightMm = heightMm;
    }

    public int heightMm() {
        return heightMm;
    }

    @Override
    public boolean fits(Case pcCase) {
        return heightMm <= pcCase.maxCoolerMm();
    }

    @Override
    public String sizeText() {
        return heightMm + " mm tall";
    }

    @Override
    public String limitText(Case pcCase) {
        return pcCase.maxCoolerMm() + " mm";
    }

    @Override
    public AirCooler withPrice(long pricePkr) {
        return new AirCooler(id(), name(), shortName(), spec(), pricePkr, coolingW(), sockets(), heightMm);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of("cooling_w", coolingW(), "sockets", socketNames(), "height_mm", heightMm);
    }
}
