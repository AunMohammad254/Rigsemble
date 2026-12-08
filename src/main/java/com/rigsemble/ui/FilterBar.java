package com.rigsemble.ui;

import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;

import java.util.function.Consumer;

/** Buttons of which exactly one is on. Clicking the one that is on keeps it on. */
final class FilterBar<T> extends FlowPane {

    private final ToggleGroup group = new ToggleGroup();
    private final String idPrefix;
    private final Consumer<T> onChange;

    FilterBar(String idPrefix, Consumer<T> onChange) {
        super(6, 6);
        this.idPrefix = idPrefix;
        this.onChange = onChange;
        BuilderUi.chooseWithArrowKeys(this, group);
    }

    /** Adds a button. The first one starts on, without calling back. */
    void add(String id, String text, T value) {
        ToggleButton button = new ToggleButton(text) {
            @Override
            public void fire() {
                if (!isSelected()) {
                    super.fire();
                }
            }
        };
        button.setId(idPrefix + id);
        button.getStyleClass().add("filter");
        button.setToggleGroup(group);
        button.setSelected(getChildren().isEmpty());
        button.setOnAction(e -> onChange.accept(value));
        getChildren().add(button);
    }

    boolean isFirstOn() {
        return group.getToggles().getFirst().isSelected();
    }
}
