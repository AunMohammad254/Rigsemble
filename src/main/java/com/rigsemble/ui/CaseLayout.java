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
    /** The radius of a front fan, as a part of the width of the space for the fans. */
    static final double FRONT_FAN_RADIUS = 0.29;
    private static final double LONGEST_RADIATOR_MM = 360;

    // Used while the case, graphics card or power supply isn't chosen yet.
    private static final double EMPTY_WIDTH = 600;
    private static final double EMPTY_HEIGHT = 460;
    private static final double EMPTY_GPU_LENGTH = 300;
    private static final double EMPTY_GPU_HEIGHT = 40;
    private static final double EMPTY_PSU_WIDTH = 150;

    public record Box(double x, double y, double w, double h) {
    }

    private final double width;
    private final double height;
    private final Map<Category, Box> boxes;
    private final Box intake;
    private final Box radiator;
    private final int gpuFans;

    private CaseLayout(double width, double height, Map<Category, Box> boxes, Box intake, Box radiator, int gpuFans) {
        this.width = width;
        this.height = height;
        this.boxes = boxes;
        this.intake = intake;
        this.radiator = radiator;
        this.gpuFans = gpuFans;
    }

    public static CaseLayout of(Build build) {
        boolean hasCase = build.has(Category.CASE);
        double w = hasCase ? build.pcCase().widthPx() : EMPTY_WIDTH;
        double h = hasCase ? build.pcCase().heightPx() : EMPTY_HEIGHT;
        boolean hasGpu = build.has(Category.GPU);
        Box gpu = new Box(0.07 * w, 0.51 * h, hasGpu ? build.gpu().lengthPx() : EMPTY_GPU_LENGTH,
                hasGpu ? build.gpu().heightPx() : EMPTY_GPU_HEIGHT);
        double psuWidth = build.has(Category.PSU) ? build.psu().widthPx() : EMPTY_PSU_WIDTH;

        Map<Category, Box> boxes = new EnumMap<>(Category.class);
        boxes.put(Category.MOTHERBOARD, new Box(0.05 * w, 0.06 * h, 0.62 * w, 0.62 * h));
        // The cooler really sits on top of the processor. They are side by side so that both can be seen and clicked.
        boxes.put(Category.COOLER, new Box(0.20 * w, 0.13 * h, 82, 82));
        boxes.put(Category.CPU, new Box(0.57 * w, 0.34 * h, 46, 46));
        boxes.put(Category.MEMORY, new Box(0.44 * w, 0.10 * h, 59, 116));
        boxes.put(Category.STORAGE, new Box(0.12 * w, 0.44 * h, 84, 14));
        boxes.put(Category.GPU, gpu);
        boxes.put(Category.PSU, new Box(0.05 * w, 0.77 * h, psuWidth, 0.18 * h));
        boxes.put(Category.CASE, new Box(0.96 * w - 62, 0.95 * h - 26, 62, 26));

        double intakeLeft = Math.max(0.74 * w, gpu.x() + gpu.w() + INTAKE_GAP);
        Box intake = new Box(intakeLeft, 0.06 * h, 0.96 * w - intakeLeft, 0.62 * h);
        // Beside the front fans, so that it doesn't cover them.
        double radiatorMm = build.has(Category.COOLER) ? build.cooler().radiatorMm() : 0;
        Box radiator = new Box(intake.x() + 1, intake.y() + 2, 8,
                (intake.h() - 4) * Math.min(1, radiatorMm / LONGEST_RADIATOR_MM));
        return new CaseLayout(w, h, boxes, intake, radiator, hasGpu ? build.gpu().fans() : 0);
    }

    /** The layout part of the way from this one to another, for animating a change. */
    CaseLayout towards(CaseLayout to, double fraction) {
        Map<Category, Box> between = new EnumMap<>(Category.class);
        boxes.forEach((category, box) -> between.put(category, mix(box, to.box(category), fraction)));
        return new CaseLayout(mix(width, to.width, fraction), mix(height, to.height, fraction),
                between, mix(intake, to.intake, fraction), mix(radiator, to.radiator, fraction), to.gpuFans);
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

    /** The radiator of a liquid cooler. Its height is 0 if there is none. */
    public Box radiator() {
        return radiator;
    }

    public int gpuFans() {
        return gpuFans;
    }
}
