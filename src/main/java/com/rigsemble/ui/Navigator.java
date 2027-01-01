package com.rigsemble.ui;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Shows one screen at a time. Each screen is created fresh whenever it is shown. */
public final class Navigator {

    private final StackPane view = new StackPane();
    private final Map<Screen, Supplier<? extends Node>> screens = new EnumMap<>(Screen.class);
    private final ReadOnlyObjectWrapper<Screen> current = new ReadOnlyObjectWrapper<>(this, "current");
    private final ReadOnlyBooleanWrapper locked = new ReadOnlyBooleanWrapper(this, "locked");

    private BooleanSupplier ownerSignedIn = () -> false;

    /** Sets how a screen is created, replacing any earlier registration. */
    public void register(Screen screen, Supplier<? extends Node> factory) {
        screens.put(Objects.requireNonNull(screen, "screen"), Objects.requireNonNull(factory, "factory"));
    }

    /** Sets how to find out whether the owner is signed in. Until then nobody is. */
    void setOwnerCheck(BooleanSupplier check) {
        ownerSignedIn = Objects.requireNonNull(check, "check");
    }

    /**
     * Shows a screen. Does nothing while {@link #lockedProperty() locked}. Instead of a screen that is only for the owner,
     * anyone else gets the sign-in screen.
     */
    public void show(Screen wanted) {
        Screen screen = wanted.ownerOnly() && !ownerSignedIn.getAsBoolean() ? Screen.OWNER_SIGN_IN : wanted;
        if (locked.get()) {
            return;
        }
        Supplier<? extends Node> factory = screens.get(screen);
        if (factory == null) {
            throw new IllegalStateException("No screen registered for " + screen);
        }
        Node node = factory.get();
        // First, because replacing the old screen can send a mouse event, and OwnerWatch must not take it for use of that screen.
        current.set(screen);
        view.getChildren().setAll(node);
    }

    /** The screen on show, or null before the first {@link #show}. */
    public ReadOnlyObjectProperty<Screen> currentProperty() {
        return current.getReadOnlyProperty();
    }

    /**
     * True while the customer must stay on the current screen: an order is being saved, a payment is processing, or
     * its result is unknown.
     * Anything that leads to another screen should be off meanwhile.
     */
    public ReadOnlyBooleanProperty lockedProperty() {
        return locked.getReadOnlyProperty();
    }

    void setLocked(boolean value) {
        locked.set(value);
    }

    /** The area that holds the current screen. */
    public Pane view() {
        return view;
    }
}
