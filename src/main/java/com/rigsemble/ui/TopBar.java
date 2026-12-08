package com.rigsemble.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** The bar across the top: logo, "Builder", search and cart. Lives as long as the window. */
public final class TopBar extends VBox {

    public TopBar(AppState state, Runnable onSearch, Runnable onCart) {
        getStyleClass().add("top-bar");

        StackPane mark = new StackPane(Icons.CUBE.node(15));
        mark.getStyleClass().add("logo-mark");
        Label wordmark = new Label("Rigsemble");
        wordmark.getStyleClass().add("wordmark");
        HBox logo = new HBox(10, mark, wordmark);
        logo.setAlignment(Pos.CENTER_LEFT);

        Label builder = new Label("Builder");
        builder.getStyleClass().add("nav-item");

        Button cart = new Button("", Icons.SHOPPING_CART_SIMPLE.node(16));
        cart.setId("open-cart");
        cart.getStyleClass().add("primary");
        cart.textProperty().bind(state.cartItemCountProperty().map(count -> "Cart · " + count));
        cart.setOnAction(e -> onCart.run());

        HBox row = new HBox(22, logo, builder, spacer(), searchButton(onSearch), cart);
        row.getStyleClass().add("top-bar-row");
        getChildren().addAll(row, hairline());
    }

    private static Button searchButton(Runnable onSearch) {
        Label shortcut = new Label("Ctrl K");
        shortcut.getStyleClass().add("shortcut");
        HBox content = new HBox(8, Icons.MAGNIFYING_GLASS.node(13), new Label("Search parts"), spacer(), shortcut);
        content.setAlignment(Pos.CENTER_LEFT);
        Button search = new Button();
        search.setId("open-search");
        search.getStyleClass().add("search-trigger");
        search.setAccessibleText("Search parts");
        search.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        search.setGraphic(content);
        search.setOnAction(e -> onSearch.run());
        return search;
    }

    /** A line that fades out over 48px at each end. CSS gradients here can't mix pixels and percentages. */
    private static HBox hairline() {
        Region start = new Region();
        start.getStyleClass().add("hairline-start");
        Region middle = new Region();
        middle.getStyleClass().add("hairline");
        HBox.setHgrow(middle, Priority.ALWAYS);
        Region end = new Region();
        end.getStyleClass().add("hairline-end");
        return new HBox(start, middle, end);
    }

    private static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }
}
