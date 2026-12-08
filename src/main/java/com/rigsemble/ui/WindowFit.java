package com.rigsemble.ui;

/**
 * How the window fits the screen's usable area (the screen without the taskbar). A pure calculation, so it can be tested
 * without a screen.
 *
 * @param resize    whether the window's outer size and position are set. When false the window opens at its normal size.
 * @param x         outer left edge, when resize is true
 * @param y         outer top edge, when resize is true
 * @param width     outer width, when resize is true
 * @param height    outer height, when resize is true
 * @param minWidth  smallest outer width
 * @param minHeight smallest outer height
 */
record WindowFit(boolean resize, double x, double y, double width, double height, double minWidth, double minHeight) {

    /** What the window frame (borders and title bar) adds around the scene. */
    static final double FRAME_WIDTH = 20;
    static final double FRAME_HEIGHT = 50;

    static WindowFit forArea(double areaX, double areaY, double areaWidth, double areaHeight) {
        double minWidth = Math.min(RigsembleApp.MIN_WIDTH, areaWidth);
        double minHeight = Math.min(RigsembleApp.MIN_HEIGHT, areaHeight);
        double framedWidth = RigsembleApp.WIDTH + FRAME_WIDTH;
        double framedHeight = RigsembleApp.HEIGHT + FRAME_HEIGHT;
        if (areaWidth >= framedWidth && areaHeight >= framedHeight) {
            return new WindowFit(false, 0, 0, 0, 0, minWidth, minHeight);
        }
        double width = Math.min(framedWidth, areaWidth);
        double height = Math.min(framedHeight, areaHeight);
        return new WindowFit(true, areaX + (areaWidth - width) / 2, areaY + (areaHeight - height) / 2,
                width, height, minWidth, minHeight);
    }
}
