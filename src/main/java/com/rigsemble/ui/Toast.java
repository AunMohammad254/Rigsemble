package com.rigsemble.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.lang.ref.WeakReference;

/** A short message at the top centre, below the top bar, that goes away by itself. A new message replaces the old one. */
public final class Toast extends HBox {

    /** The toast of the app's window. Weak, so a closed window isn't kept in memory. */
    private static WeakReference<Toast> installed = new WeakReference<>(null);

    /** Distance from the top of the window: clear of the top bar and its "Review build" button. */
    private static final double TOP_OFFSET = 72;

    private final Label message = new Label();
    private final SequentialTransition life;

    private Toast() {
        getStyleClass().add("toast");
        message.getStyleClass().add("toast-message");
        getChildren().addAll(Icons.CHECK_CIRCLE.node(18), message);
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        setMouseTransparent(true);
        setVisible(false);

        FadeTransition in = new FadeTransition(Duration.millis(150));
        in.setFromValue(0);
        in.setToValue(1);
        FadeTransition out = new FadeTransition(Duration.millis(250));
        out.setFromValue(1);
        out.setToValue(0);
        life = new SequentialTransition(this, in, new PauseTransition(Duration.millis(2800)), out);
        life.setOnFinished(e -> setVisible(false));
    }

    /** Adds the toast on top of the window's content. */
    static void install(StackPane host) {
        Toast toast = new Toast();
        StackPane.setAlignment(toast, Pos.TOP_CENTER);
        StackPane.setMargin(toast, new Insets(TOP_OFFSET, 0, 0, 0));
        host.getChildren().add(toast);
        installed = new WeakReference<>(toast);
    }

    /** Shows a message. Call it on the JavaFX thread. Does nothing if no window has a toast. */
    public static void show(String message) {
        Toast toast = installed.get();
        if (toast != null) {
            toast.message.setText(message);
            toast.setVisible(true);
            toast.life.playFromStart();
        }
    }
}
