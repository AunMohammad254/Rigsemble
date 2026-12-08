package com.rigsemble.ui;

import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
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
}
