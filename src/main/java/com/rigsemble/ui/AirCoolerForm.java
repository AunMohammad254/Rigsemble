package com.rigsemble.ui;

import com.rigsemble.catalog.AirCooler;
import com.rigsemble.catalog.Part;

final class AirCoolerForm extends CoolerForm {

    private final NumberField height = new NumberField("HEIGHT", "Height in mm", "155", 20, 250);

    @Override
    protected NumberField size() {
        return height;
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = height.value() + " mm air · " + coolingW() + "W";
        return new AirCooler(id, name, shortName, spec, pricePkr, coolingW(), sockets(), height.value());
    }
}
