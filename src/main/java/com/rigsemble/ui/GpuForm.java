package com.rigsemble.ui;

import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.Part;

import java.util.List;

final class GpuForm extends PartForm {

    /** The sample cards are drawn at this many pixels for each millimetre. */
    private static final double PX_PER_MM = 1.22;
    private static final int SHORTEST_PX = 240;
    private static final int LONGEST_PX = 380;
    private static final int HEIGHT_PX = 46;

    private final NumberField watts = new NumberField("WATTS", "Power in watts", "220", 1, 1000);
    private final NumberField length = new NumberField("LENGTH", "Length in mm", "267", 100, 500);
    private final ChoiceField<Integer> fans = ChoiceField.one("FANS", "Fans", List.of(1, 2, 3), String::valueOf);
    private final NumberField score = new NumberField("SCORE", "Speed from 1 to 100 (RTX 4090 is 100)", "72", 1, 100);

    @Override
    protected List<FormInput> ownFields() {
        return List.of(watts, length, fans, score);
    }

    @Override
    protected Part createPart(String id, String name, String shortName, long pricePkr) {
        String spec = length.value() + " mm · " + watts.value() + "W";
        int lengthPx = (int) Math.clamp(Math.round(PX_PER_MM * length.value()), SHORTEST_PX, LONGEST_PX);
        return new Gpu(id, name, shortName, spec, pricePkr, watts.value(), score.value(), length.value(), lengthPx,
                HEIGHT_PX, fans.value());
    }
}
