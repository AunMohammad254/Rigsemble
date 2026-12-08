package com.rigsemble.ui;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Group;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.transform.Rotate;
import javafx.util.Duration;

/** A round fan centred on its own origin. */
final class Fan extends Group {

    private final Circle rim = new Circle();
    private final Timeline spin;

    /**
     * @param turn how long one turn takes
     * @param bladePercent how much of a turn each blade covers
     * @param bladeStarts where each blade starts, in percent of a turn clockwise from the top
     */
    Fan(String styleClass, Duration turn, double bladePercent, double... bladeStarts) {
        getStyleClass().add(styleClass);
        setMouseTransparent(true);
        rim.getStyleClass().add("fan-rim");
        getChildren().add(rim);
        for (double start : bladeStarts) {
            Arc blade = new Arc();
            blade.getStyleClass().add("fan-blade");
            blade.setType(ArcType.ROUND);
            blade.setStartAngle(90 - start * 3.6);
            blade.setLength(-bladePercent * 3.6);
            blade.radiusXProperty().bind(rim.radiusProperty());
            blade.radiusYProperty().bind(rim.radiusProperty());
            getChildren().add(blade);
        }
        Rotate rotation = new Rotate(0);
        getTransforms().add(rotation);
        spin = new Timeline(30,
                new KeyFrame(Duration.ZERO, new KeyValue(rotation.angleProperty(), 0)),
                new KeyFrame(turn, new KeyValue(rotation.angleProperty(), 360, Interpolator.LINEAR)));
        spin.setCycleCount(Animation.INDEFINITE);
    }

    Animation spin() {
        return spin;
    }

    void place(double centerX, double centerY, double radius) {
        rim.setRadius(radius);
        setLayoutX(centerX);
        setLayoutY(centerY);
    }
}
