package com.rigsemble.ui;

import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Part;

import java.util.List;

final class CaseForm extends PartForm {

    private static final String GLASS = "Glass";
    private static final int WIDTH_PX = 560;
    private static final int HEIGHT_PX = 450;

    private final ChoiceField<String> side = ChoiceField.one("SIDE", "Side panel", List.of(GLASS, "Closed"), text -> text);
    private final NumberField maxCard = new NumberField("MAX_CARD", "Longest graphics card in mm", "410", 100, 600);
    private final NumberField maxCooler = new NumberField("MAX_COOLER", "Tallest air cooler in mm", "170", 20, 300);
    private final NumberField maxRadiator = new NumberField("MAX_RADIATOR", "Largest radiator in mm, or 0", "360", 0, 480);

    @Override
    protected List<FormInput> ownFields() {
        return List.of(side, maxCard, maxCooler, maxRadiator);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = side.value() + " side · cards to " + maxCard.value() + " mm";
        return new Case(id, name, shortName, spec, pricePkr, WIDTH_PX, HEIGHT_PX, side.value().equals(GLASS),
                maxCard.value(), maxCooler.value(), maxRadiator.value());
    }
}
