package com.rigsemble.ui;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.beans.value.WeakChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** What checkout, payment and confirmation share: a header over a wide and a narrow column, in one scrolling page. */
abstract class PurchaseScreen extends StackPane {

    private static final PseudoClass FOCUS_VISIBLE = PseudoClass.getPseudoClass("focus-visible");
    private static final double MAX_WIDTH = 1080;
    private static final double SIDE_WIDTH = 360;

    /** Kept here because the session and app state only hold them weakly. */
    private final List<ChangeListener<?>> listeners = new ArrayList<>();

    private final ScrollPane scroll = new ScrollPane();

    PurchaseScreen() {
        addStylesheet(this);
    }

    final void arrange(Node header, Node main, Node side) {
        VBox sideColumn = new VBox(side);
        sideColumn.setMinWidth(SIDE_WIDTH);
        sideColumn.setMaxWidth(SIDE_WIDTH);
        VBox mainColumn = new VBox(main);
        HBox.setHgrow(mainColumn, Priority.ALWAYS);
        VBox page = new VBox(20, header, new HBox(20, mainColumn, sideColumn));
        page.setMaxWidth(MAX_WIDTH);
        StackPane centred = new StackPane(page);
        centred.getStyleClass().add("purchase-page");
        centred.setAlignment(Pos.TOP_CENTER);
        scroll.setContent(centred);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        getChildren().setAll(scroll);
    }

    /** Calls back on every change while this screen is showing, without keeping the screen in memory. */
    final <T> void watch(ObservableValue<T> value, Runnable onChange) {
        ChangeListener<T> listener = (o, was, now) -> {
            if (getScene() != null) {
                onChange.run();
            }
        };
        listeners.add(listener);
        value.addListener(new WeakChangeListener<>(listener));
    }

    /**
     * Focuses the node when this screen appears, unless the customer is in the cart on top of it. It listens to the
     * node itself, because a scroll pane adds its content to the scene later than the screen.
     */
    final void focusWhenShown(Node target) {
        target.sceneProperty().addListener((o, was, scene) -> {
            if (scene != null && !CartPanel.isOpenAround(scene.getFocusOwner())) {
                target.requestFocus();
            }
        });
    }

    /** Scrolls just far enough to show the whole node. */
    final void scrollTo(Node node) {
        // Its size may just have changed.
        applyCss();
        layout();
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

    static void addStylesheet(Parent parent) {
        parent.getStylesheets().add(
                Objects.requireNonNull(PurchaseScreen.class.getResource("/purchase.css")).toExternalForm());
    }

    /** A label that wraps instead of being cut off. */
    static Label label(String text, String... styleClasses) {
        Label label = new Label(text);
        label.getStyleClass().addAll(styleClasses);
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        return label;
    }

    /** Nodes side by side with equal widths. */
    static GridPane columns(double gap, Node... nodes) {
        GridPane grid = new GridPane();
        grid.setHgap(gap);
        for (int i = 0; i < nodes.length; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / nodes.length);
            grid.getColumnConstraints().add(column);
            grid.add(nodes[i], i, 0);
        }
        return grid;
    }

    /** Lets the arrow keys choose within a group, as JavaFX does, but keeps the focus ring visible. */
    static void chooseWithArrowKeys(Node box, ToggleGroup group) {
        box.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            int step = switch (event.getCode()) {
                case RIGHT, DOWN -> 1;
                case LEFT, UP -> -1;
                default -> 0;
            };
            List<Toggle> toggles = group.getToggles();
            int focused = toggles.indexOf(box.getScene().getFocusOwner());
            if (step != 0 && focused >= 0) {
                Toggle next = toggles.get(Math.floorMod(focused + step, toggles.size()));
                group.selectToggle(next);
                focus((Node) next, true);
                event.consume();
            }
        });
    }

    static boolean showsRing(Node node) {
        return node != null && node.getPseudoClassStates().contains(FOCUS_VISIBLE);
    }

    /**
     * Focuses a node.
     *
     * @param ring whether to show the focus ring, for customers who use the keyboard. {@code requestFocus()} alone
     *             hides it, as after a mouse click.
     */
    static void focus(Node node, boolean ring) {
        node.requestFocus();
        if (!ring || node.getScene() == null || node.getScene().getFocusOwner() != node) {
            return;
        }
        ReadOnlyObjectProperty<Node> owner = node.getScene().focusOwnerProperty();
        node.pseudoClassStateChanged(FOCUS_VISIBLE, true);
        owner.addListener(new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Node> o, Node was, Node now) {
                node.pseudoClassStateChanged(FOCUS_VISIBLE, node.isFocusVisible());
                owner.removeListener(this);
            }
        });
    }

    /** Hidden nodes take no space. */
    static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
