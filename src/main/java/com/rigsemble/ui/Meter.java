package com.rigsemble.ui;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.ProgressBar;
import javafx.util.Duration;

/** A thin bar that slides to a new value, or jumps when it isn't on show or the system asks for less motion. */
final class Meter extends ProgressBar {

    private static final Duration SLIDE_TIME = Duration.millis(500);

    private final Timeline slide = new Timeline();
    private double target;

    Meter(String styleClass) {
        super(0);
        getStyleClass().addAll("meter", styleClass);
        setMaxWidth(Double.MAX_VALUE);
        sceneProperty().addListener((o, old, scene) -> {
            if (scene == null && slide.getStatus() == Animation.Status.RUNNING) {
                slide.stop();
                setProgress(target);
            }
        });
    }

    /** Shows a fraction from 0 to 1. */
    void showValue(double fraction) {
        target = fraction;
        slide.stop();
        if (getScene() == null || Platform.getPreferences().isReducedMotion()) {
            setProgress(fraction);
            return;
        }
        slide.getKeyFrames().setAll(new KeyFrame(SLIDE_TIME,
                new KeyValue(progressProperty(), fraction, Interpolator.SPLINE(0.2, 0.8, 0.2, 1))));
        slide.playFromStart();
    }
}
