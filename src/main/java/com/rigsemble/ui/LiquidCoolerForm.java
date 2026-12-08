package com.rigsemble.ui;

import com.rigsemble.catalog.LiquidCooler;
import com.rigsemble.catalog.Part;

final class LiquidCoolerForm extends CoolerForm {

    private final NumberField radiator = new NumberField("RADIATOR", "Radiator size in mm", "240", 120, 480);

    @Override
    protected NumberField size() {
        return radiator;
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = radiator.value() + " mm liquid · " + coolingW() + "W";
        return new LiquidCooler(id, name, shortName, spec, pricePkr, coolingW(), sockets(), radiator.value());
    }
}
