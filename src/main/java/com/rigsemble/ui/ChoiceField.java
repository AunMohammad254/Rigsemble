package com.rigsemble.ui;

import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** A few options next to each other, of which one, or at least one, must be chosen. */
final class ChoiceField<T> extends FormInput {

    private final Map<ToggleButton, T> options = new LinkedHashMap<>();
    private final boolean several;

    private ChoiceField(String id, String name, List<T> values, Function<T, String> text, boolean several) {
        FlowPane row = new FlowPane(6, 6);
        super(id, name, row);
        this.several = several;
        ToggleGroup group = new ToggleGroup();
        for (T value : values) {
            ToggleButton option = new ToggleButton(text.apply(value));
            option.setId("choice-" + id + "-" + text.apply(value).toUpperCase(Locale.ROOT));
            option.setAccessibleText(name + ": " + text.apply(value));
            option.getStyleClass().add("filter");
            if (!several) {
                option.setToggleGroup(group);
            }
            options.put(option, value);
            row.getChildren().add(option);
        }
        if (!several) {
            BuilderUi.chooseWithArrowKeys(row, group);
        }
    }

    static <T> ChoiceField<T> one(String id, String name, List<T> values, Function<T, String> text) {
        return new ChoiceField<>(id, name, values, text, false);
    }

    static <T> ChoiceField<T> atLeastOne(String id, String name, List<T> values, Function<T, String> text) {
        return new ChoiceField<>(id, name, values, text, true);
    }

    @Override
    protected Optional<String> problem() {
        return values().isEmpty() ? Optional.of(several ? "Choose at least one" : "Choose one") : Optional.empty();
    }

    @Override
    void focusInput() {
        options.keySet().stream().findFirst().ifPresent(Node::requestFocus);
    }

    List<T> values() {
        return options.entrySet().stream().filter(option -> option.getKey().isSelected()).map(Map.Entry::getValue).toList();
    }

    /** Only after {@link #check()} said it is right. */
    T value() {
        return values().getFirst();
    }
}
