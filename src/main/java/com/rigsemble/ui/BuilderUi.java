package com.rigsemble.ui;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.List;
import java.util.Objects;

/** Small helpers shared by the screens, the part search and the cart. */
final class BuilderUi {

    private static final PseudoClass FOCUS_VISIBLE = PseudoClass.getPseudoClass("focus-visible");

    private BuilderUi() {
    }

    static void addStylesheet(Parent parent) {
        parent.getStylesheets().add(
                Objects.requireNonNull(BuilderUi.class.getResource("/builder.css")).toExternalForm());
    }

    static Label label(String text, String... styleClasses) {
        Label label = new Label(text);
        label.getStyleClass().addAll(styleClasses);
        return label;
    }

    /** A label that wraps and never cuts its text short. */
    static Label wrappingLabel(String text, String... styleClasses) {
        Label label = label(text, styleClasses);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /**
     * A column that scrolls by itself. Its content is always as wide as the column, and the scroll bar lies over the empty
     * space at its right edge. So the bar never changes the content's height, which could make it come and go forever.
     */
    static ScrollPane column(Region content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        content.minWidthProperty().bind(scroll.widthProperty());
        content.maxWidthProperty().bind(scroll.widthProperty());
        // The space under the bar must not be scrolled into view.
        scroll.hvalueProperty().addListener((o, old, value) -> {
            if (value.doubleValue() != 0) {
                scroll.setHvalue(0);
            }
        });
        return scroll;
    }

    static void toggle(Node node, String styleClass, boolean present) {
        if (!present) {
            node.getStyleClass().remove(styleClass);
        } else if (!node.getStyleClass().contains(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
    }

    /**
     * Lets the arrow keys choose within a group, as JavaFX does, but keeps the focus ring visible and goes past options
     * that are turned off. While nothing is chosen they only move the focus, and Space chooses.
     */
    static void chooseWithArrowKeys(Pane box, ToggleGroup group) {
        box.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            int step = switch (event.getCode()) {
                case RIGHT, DOWN -> 1;
                case LEFT, UP -> -1;
                default -> 0;
            };
            List<Toggle> toggles = group.getToggles().stream().filter(toggle -> !((Node) toggle).isDisabled()).toList();
            int focused = toggles.indexOf(box.getScene().getFocusOwner());
            if (step == 0 || focused < 0) {
                return;
            }
            Toggle next = toggles.get(Math.floorMod(focused + step, toggles.size()));
            if (group.getSelectedToggle() != null) {
                ((ToggleButton) next).fire();
            }
            focusWithRing((Node) next);
            event.consume();
        });
    }

    /** Scrolls just far enough to show the whole node. */
    static void scrollTo(ScrollPane scroll, Node node) {
        Node page = scroll.getContent();
        Bounds target = page.sceneToLocal(node.localToScene(node.getLayoutBounds()));
        double viewHeight = scroll.getViewportBounds().getHeight();
        double hidden = page.getLayoutBounds().getHeight() - viewHeight;
        if (hidden <= 0) {
            return;
        }
        double top = scroll.getVvalue() * hidden;
        double wanted = Math.min(target.getMinY(), Math.max(top, target.getMaxY() - viewHeight));
        scroll.setVvalue(wanted / hidden);
    }

    /**
     * Moves the focus after a key press and shows the focus ring. A plain {@code requestFocus()} hides the ring, as it
     * does after a mouse click.
     */
    static void focusWithRing(Node node) {
        node.requestFocus();
        ReadOnlyObjectProperty<Node> owner = node.getScene().focusOwnerProperty();
        if (owner.get() != node) {
            return;
        }
        node.pseudoClassStateChanged(FOCUS_VISIBLE, true);
        owner.addListener(new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Node> o, Node old, Node now) {
                node.pseudoClassStateChanged(FOCUS_VISIBLE, node.isFocusVisible());
                owner.removeListener(this);
            }
        });
    }

    /** Whether the node has the focus ring, which means the customer is using the keyboard. */
    static boolean showsRing(Node node) {
        return node != null && node.getPseudoClassStates().contains(FOCUS_VISIBLE);
    }

    /** Focuses the node, with the focus ring for customers who are using the keyboard. */
    static void focus(Node node, boolean ring) {
        if (ring) {
            focusWithRing(node);
        } else {
            node.requestFocus();
        }
    }

    /** Shows a node, or hides it without leaving a gap. */
    static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
