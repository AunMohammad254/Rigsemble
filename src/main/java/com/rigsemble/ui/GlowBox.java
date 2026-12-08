package com.rigsemble.ui;

import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.VLineTo;

/**
 * Light around a rounded box, like a CSS box-shadow: nothing is drawn inside the box, so see-through parts stay
 * see-through. The stylesheet puts a drop shadow on the child {@code glow-source}.
 */
final class GlowBox extends Region {

    /** Further than any drop shadow can reach. */
    private static final double REACH = 130;

    private final double radius;
    private final Rectangle source = new Rectangle();
    private final Path outside = new Path();

    GlowBox(String styleClass, double radius) {
        this.radius = radius;
        getStyleClass().add(styleClass);
        source.getStyleClass().add("glow-source");
        source.setManaged(false);
        outside.setFillRule(FillRule.EVEN_ODD);
        outside.setStroke(null);
        outside.setFill(Color.BLACK);
        getChildren().add(source);
        setClip(outside);
        setMouseTransparent(true);
        // The glow rarely changes, but the fans beside it redraw all the time.
        setCache(true);
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        if (source.getWidth() == w && source.getHeight() == h) {
            return;
        }
        double r = Math.min(radius, Math.min(w, h) / 2);
        source.setWidth(w);
        source.setHeight(h);
        source.setArcWidth(2 * r);
        source.setArcHeight(2 * r);
        outside.getElements().setAll(
                new MoveTo(-REACH, -REACH), new HLineTo(w + REACH), new VLineTo(h + REACH), new HLineTo(-REACH),
                new ClosePath(),
                new MoveTo(r, 0), new HLineTo(w - r), new ArcTo(r, r, 0, w, r, false, true),
                new VLineTo(h - r), new ArcTo(r, r, 0, w - r, h, false, true),
                new HLineTo(r), new ArcTo(r, r, 0, 0, h - r, false, true),
                new VLineTo(r), new ArcTo(r, r, 0, r, 0, false, true),
                new ClosePath());
    }
}
