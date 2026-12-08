package com.rigsemble.ui;

import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;

import java.util.List;

final class PowerSupplyForm extends PartForm {

    /** How wide it is drawn, as for the smaller sample one. */
    private static final int WIDTH_PX = 150;

    private final NumberField watts = new NumberField("SUPPLY", "Power in watts", "750", 100, 3000);

    @Override
    protected List<FormInput> ownFields() {
        return List.of(watts);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        return new PowerSupply(id, name, shortName, watts.value() + "W", pricePkr, watts.value(), WIDTH_PX);
    }
}
