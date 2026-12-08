package com.rigsemble.ui;

import com.rigsemble.catalog.Category;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;

/**
 * A part in the 2D PC. Its labels and glows may reach outside its box without being clickable there.
 * The style classes {@code active} and {@code conflict} say what state it is in. Each highlight is a layer faded in
 * code, because JavaFX resets CSS values when a style class changes, which breaks CSS transitions.
 */
final class PartButton extends Button {

    private static final Duration FADE_TIME = Duration.millis(400);
    /** The same curve as CSS "ease". */
    private static final Interpolator EASE = Interpolator.SPLINE(0.25, 0.1, 0.25, 1);
    private static final double RING_OFFSET = 4;

    /** Positions the part's own drawing inside a box of the given size. */
    interface Arranger {
        void arrange(double width, double height);
    }

    /** The drawing, which is the button's graphic. */
    private final Pane content = new Pane();
    /** The part itself, without its labels. It fades in when the part is chosen. */
    private final Pane art = new Pane();
    private final Timeline artFade = new Timeline();
    private final Region activeGlow;
    private final Region conflictGlow;
    private final Region activeHighlight;
    private final Region conflictHighlight;
    private final Region focusRing;
    private final List<Region> highlights;
    private final Arranger arranger;
    private final Timeline fade = new Timeline();

    private boolean active;
    private boolean conflict;

    PartButton(Category category, double cornerRadius, Arranger arranger, Node... drawing) {
        this.arranger = arranger;
        activeGlow = new GlowBox("active-glow", cornerRadius);
        conflictGlow = new GlowBox("conflict-glow", cornerRadius);
        activeHighlight = layer("active-highlight", cornerRadius);
        conflictHighlight = layer("conflict-highlight", cornerRadius);
        focusRing = layer("focus-ring", cornerRadius + RING_OFFSET);
        highlights = List.of(activeGlow, conflictGlow, activeHighlight, conflictHighlight);
        highlights.forEach(highlight -> highlight.setOpacity(0));

        getStyleClass().addAll("part", category.name().toLowerCase(Locale.ROOT));
        setStyle(corners(cornerRadius));
        content.getStyleClass().add("part-content");
        content.setMouseTransparent(true);
        content.getChildren().addAll(highlights);
        art.getStyleClass().add("part-art");
        content.getChildren().add(art);
        for (Node node : drawing) {
            (node instanceof Label ? content : art).getChildren().add(node);
            node.setManaged(false);
        }
        content.getChildren().add(focusRing);
        for (Node node : content.getChildren()) {
            node.setManaged(false);
        }
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setGraphic(content);
    }

    /** Shows the part, or only its dashed outline while none is chosen. */
    void setChosen(boolean chosen, boolean animate) {
        boolean wasChosen = !getStyleClass().contains("empty");
        if (chosen != wasChosen) {
            toggleStyleClass("empty", !chosen);
        }
        double target = chosen ? 1 : 0;
        if (!animate || getScene() == null) {
            artFade.stop();
            art.setOpacity(target);
        } else if (chosen != wasChosen) {
            artFade.stop();
            artFade.getKeyFrames().setAll(new KeyFrame(FADE_TIME, new KeyValue(art.opacityProperty(), target, EASE)));
            artFade.playFromStart();
        }
    }

    void setActive(boolean value) {
        if (active != value) {
            active = value;
            toggleStyleClass("active", value);
            fadeHighlights();
        }
    }

    void setConflict(boolean value) {
        if (conflict != value) {
            conflict = value;
            toggleStyleClass("conflict", value);
            fadeHighlights();
        }
    }

    /** Jumps to the end of a running fade. */
    void finishFade() {
        if (artFade.getStatus() == Animation.Status.RUNNING) {
            artFade.stop();
            art.setOpacity(getStyleClass().contains("empty") ? 0 : 1);
        }
        if (fade.getStatus() == Animation.Status.RUNNING) {
            fade.stop();
            showHighlights();
        }
    }

    private void fadeHighlights() {
        fade.stop();
        if (getScene() == null) {
            showHighlights();
            return;
        }
        fade.getKeyFrames().setAll(new KeyFrame(FADE_TIME, highlights.stream()
                .map(highlight -> new KeyValue(highlight.opacityProperty(), targetOpacity(highlight), EASE))
                .toArray(KeyValue[]::new)));
        fade.playFromStart();
    }

    private void showHighlights() {
        highlights.forEach(highlight -> highlight.setOpacity(targetOpacity(highlight)));
    }

    private double targetOpacity(Region highlight) {
        boolean on;
        if (highlight == activeGlow || highlight == activeHighlight) {
            on = active;
        } else if (highlight == conflictHighlight) {
            on = conflict;
        } else {
            // As in the prototype, an active part with a conflict has the conflict border and the accent glow.
            on = conflict && !active;
        }
        return on ? 1 : 0;
    }

    private void toggleStyleClass(String styleClass, boolean present) {
        if (present) {
            getStyleClass().add(styleClass);
        } else {
            getStyleClass().remove(styleClass);
        }
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        double w = getWidth();
        double h = getHeight();
        // The button's layout puts its graphic inside the border and keeps resizing it to that. The drawing should
        // cover the whole button, so it is moved with a translation, which unlike resizing it back and forth does not
        // make the next pulse lay the whole window out again.
        content.setTranslateX(-content.getLayoutX());
        content.setTranslateY(-content.getLayoutY());
        for (Region highlight : highlights) {
            highlight.resizeRelocate(0, 0, w, h);
        }
        focusRing.resizeRelocate(-RING_OFFSET, -RING_OFFSET, w + 2 * RING_OFFSET, h + 2 * RING_OFFSET);
        arranger.arrange(w, h);
    }

    private static Region layer(String styleClass, double cornerRadius) {
        Region layer = new Region();
        layer.getStyleClass().add(styleClass);
        layer.setStyle(corners(cornerRadius));
        return layer;
    }

    private static String corners(double radius) {
        return "-fx-background-radius: " + radius + "; -fx-border-radius: " + radius + ";";
    }
}
