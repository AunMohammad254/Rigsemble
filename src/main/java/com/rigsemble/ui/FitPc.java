package com.rigsemble.ui;

import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;

/**
 * Draws the PC as large as its space allows, so the builder's middle column fits the window without scrolling up and
 * down. The scale is worked out from the largest case, so a smaller case still looks smaller.
 */
final class FitPc extends Region {

    /** Below this the labels in the PC are too small to read, so the column scrolls instead. */
    static final double MIN_SCALE = 0.6;
    private static final double MAX_SCALE = 1.25;

    /** The largest case, with 10 above and below for its glow. */
    private static final double FULL_WIDTH = 600;
    private static final double FULL_HEIGHT = 480;

    private final CaseView2D picture;
    private final Scale scale = new Scale(1, 1);

    FitPc(CaseView2D picture) {
        this.picture = picture;
        getStyleClass().add("fit-pc");
        picture.getTransforms().add(scale);
        getChildren().add(picture);
    }

    @Override
    protected double computeMinWidth(double height) {
        return FULL_WIDTH;
    }

    @Override
    protected double computePrefWidth(double height) {
        return FULL_WIDTH;
    }

    @Override
    protected double computeMinHeight(double width) {
        return FULL_HEIGHT * MIN_SCALE;
    }

    @Override
    protected double computePrefHeight(double width) {
        return FULL_HEIGHT * MIN_SCALE;
    }

    @Override
    protected double computeMaxHeight(double width) {
        return FULL_HEIGHT * MAX_SCALE;
    }

    @Override
    protected void layoutChildren() {
        double fit = Math.min(getWidth() / FULL_WIDTH, getHeight() / FULL_HEIGHT);
        double size = Math.clamp(fit, MIN_SCALE, MAX_SCALE);
        scale.setX(size);
        scale.setY(size);
        double width = picture.prefWidth(-1);
        double height = picture.prefHeight(-1);
        picture.resizeRelocate(snapPositionX((getWidth() - width * size) / 2),
                snapPositionY((getHeight() - height * size) / 2), width, height);
    }
}
