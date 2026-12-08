package com.rigsemble.catalog;

import java.util.Map;

/** A case, with the largest parts that fit in it. */
public final class Case extends Part {

    private final int widthPx;
    private final int heightPx;
    private final boolean glass;
    private final int maxGpuMm;
    private final int maxCoolerMm;
    private final int maxRadiatorMm;

    public Case(String id, String name, String shortName, String spec, long pricePkr, int widthPx, int heightPx, boolean glass,
                int maxGpuMm, int maxCoolerMm, int maxRadiatorMm) {
        super(id, name, shortName, spec, pricePkr);
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.glass = glass;
        this.maxGpuMm = maxGpuMm;
        this.maxCoolerMm = maxCoolerMm;
        this.maxRadiatorMm = maxRadiatorMm;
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

    /** The longest graphics card that fits. */
    public int maxGpuMm() {
        return maxGpuMm;
    }

    /** The tallest air cooler that fits. */
    public int maxCoolerMm() {
        return maxCoolerMm;
    }

    /** The largest radiator that fits. */
    public int maxRadiatorMm() {
        return maxRadiatorMm;
    }

    @Override
    public Category category() {
        return Category.CASE;
    }

    @Override
    public Case withPrice(long pricePkr) {
        return new Case(id(), name(), shortName(), spec(), pricePkr, widthPx, heightPx, glass, maxGpuMm, maxCoolerMm, maxRadiatorMm);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of("width_px", widthPx, "height_px", heightPx, "glass", glass ? 1 : 0, "max_gpu_mm", maxGpuMm, "max_cooler_mm", maxCoolerMm, "max_radiator_mm", maxRadiatorMm);
    }
}
