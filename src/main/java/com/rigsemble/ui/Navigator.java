package com.rigsemble.ui;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/** Shows one screen at a time. Each screen is created fresh whenever it is shown. */
public final class Navigator {

    private final StackPane view = new StackPane();
    private final Map<Screen, Supplier<? extends Node>> screens = new EnumMap<>(Screen.class);
    private final ReadOnlyObjectWrapper<Screen> current = new ReadOnlyObjectWrapper<>(this, "current");

    /** Sets how a screen is created, replacing any earlier registration. */
    public void register(Screen screen, Supplier<? extends Node> factory) {
        screens.put(Objects.requireNonNull(screen, "screen"), Objects.requireNonNull(factory, "factory"));
    }

    public void show(Screen screen) {
        Supplier<? extends Node> factory = screens.get(screen);
        if (factory == null) {
            throw new IllegalStateException("No screen registered for " + screen);
        }
        view.getChildren().setAll(factory.get());
        current.set(screen);
    }

    /** The screen on show, or null before the first {@link #show}. */
    public ReadOnlyObjectProperty<Screen> currentProperty() {
        return current.getReadOnlyProperty();
    }

    /** The area that holds the current screen. */
    public Pane view() {
        return view;
    }
}
