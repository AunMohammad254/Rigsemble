package com.rigsemble.ui;

import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/** A message on a screen. It can be given focus, so that a screen reader reads it out. Hidden while it has no text. */
final class Notice extends HBox {

    enum Kind { PLAIN, SUCCESS, PROBLEM }

    private final Label text = PurchaseScreen.label("");

    Notice() {
        getStyleClass().add("notice");
        setAccessibleRole(AccessibleRole.TEXT);
        HBox.setHgrow(text, Priority.ALWAYS);
        clear();
    }

    void show(Kind kind, String message) {
        getChildren().clear();
        getStyleClass().removeAll("problem", "success");
        switch (kind) {
            case PLAIN -> { }
            case SUCCESS -> {
                getStyleClass().add("success");
                getChildren().add(Icons.CHECK_CIRCLE.node(18));
            }
            case PROBLEM -> {
                getStyleClass().add("problem");
                getChildren().add(Icons.WARNING.node(18));
            }
        }
        getChildren().add(text);
        text.setText(message);
        setAccessibleText(message);
        PurchaseScreen.show(this, true);
    }

    void clear() {
        text.setText("");
        setAccessibleText(null);
        PurchaseScreen.show(this, false);
    }
}
