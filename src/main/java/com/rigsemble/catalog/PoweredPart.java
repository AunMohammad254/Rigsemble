package com.rigsemble.catalog;

/** A part that uses a lot of power. It holds the watts once, for both processors and graphics cards. */
public abstract class PoweredPart extends Part {

    private final int tdpW;

    protected PoweredPart(String id, String name, String shortName, String spec, long pricePkr, int tdpW) {
        super(id, name, shortName, spec, pricePkr);
        this.tdpW = tdpW;
    }

    /** The maker's power rating in watts. */
    public final int tdpW() {
        return tdpW;
    }

    @Override
    public final int powerDrawW() {
        return tdpW;
    }
}
