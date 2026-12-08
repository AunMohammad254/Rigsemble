package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;

import java.util.EnumMap;
import java.util.Map;

/**
 * Where each part sits in the case, in pixels from the case's top left corner.
 * Shared by the 2D and 3D views, so it has no JavaFX in it.
 */
public final class CaseLayout {

    /** Space kept between a long graphics card and the front fans. */
    private static final double INTAKE_GAP = 8;

    public record Box(double x, double y, double w, double h) {
    }

    private final double width;
    private final double height;
    private final Map<Category, Box> boxes;
    private final Box intake;
    private final int gpuFans;

    private CaseLayout(double width, double height, Map<Category, Box> boxes, Box intake, int gpuFans) {
        this.width = width;
        this.height = height;
        this.boxes = boxes;
        this.intake = intake;
        this.gpuFans = gpuFans;
    }

    public static CaseLayout of(Build build) {
        double w = build.pcCase().widthPx();
        double h = build.pcCase().heightPx();
        Box gpu = new Box(0.07 * w, 0.51 * h, build.gpu().lengthPx(), build.gpu().heightPx());

        Map<Category, Box> boxes = new EnumMap<>(Category.class);
        boxes.put(Category.MOTHERBOARD, new Box(0.05 * w, 0.06 * h, 0.62 * w, 0.62 * h));
        // The cooler really sits on top of the processor. They are side by side so that both can be seen and clicked.
        boxes.put(Category.COOLER, new Box(0.20 * w, 0.13 * h, 82, 82));
        boxes.put(Category.CPU, new Box(0.57 * w, 0.34 * h, 46, 46));
        boxes.put(Category.MEMORY, new Box(0.44 * w, 0.10 * h, 59, 116));
        boxes.put(Category.STORAGE, new Box(0.12 * w, 0.44 * h, 84, 14));
        boxes.put(Category.GPU, gpu);
        boxes.put(Category.PSU, new Box(0.05 * w, 0.77 * h, build.psu().widthPx(), 0.18 * h));
        boxes.put(Category.CASE, new Box(0.96 * w - 62, 0.95 * h - 26, 62, 26));

        double intakeLeft = Math.max(0.74 * w, gpu.x() + gpu.w() + INTAKE_GAP);
        Box intake = new Box(intakeLeft, 0.06 * h, 0.96 * w - intakeLeft, 0.62 * h);
        return new CaseLayout(w, h, boxes, intake, build.gpu().fans());
    }

    /** The layout part of the way from this one to another, for animating a change. */
    CaseLayout towards(CaseLayout to, double fraction) {
        Map<Category, Box> between = new EnumMap<>(Category.class);
        boxes.forEach((category, box) -> between.put(category, mix(box, to.box(category), fraction)));
        return new CaseLayout(mix(width, to.width, fraction), mix(height, to.height, fraction),
                between, mix(intake, to.intake, fraction), to.gpuFans);
    }

    private static Box mix(Box a, Box b, double fraction) {
        return new Box(mix(a.x, b.x, fraction), mix(a.y, b.y, fraction),
                mix(a.w, b.w, fraction), mix(a.h, b.h, fraction));
    }

    private static double mix(double a, double b, double fraction) {
        return fraction == 1 ? b : a + (b - a) * fraction;
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }

    /** The part's box. For {@link Category#CASE} this is the clickable "Case" chip, not the case itself. */
    public Box box(Category category) {
        return boxes.get(category);
    }

    /** The front fans. They are decoration, not a part the customer chooses. */
    public Box intake() {
        return intake;
    }

    public int gpuFans() {
        return gpuFans;
    }
}
