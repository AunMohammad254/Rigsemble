package com.rigsemble.ui;

import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;

/** A radio button shown as a card with a title and smaller lines under it. */
final class ChoiceCard extends RadioButton {

    ChoiceCard(ToggleGroup group, String title, String... notes) {
        getStyleClass().addAll("radio-card", "choice-card");
        Label heading = new Label(title);
        heading.getStyleClass().add("choice-title");
        VBox lines = new VBox(3, heading);
        for (String note : notes) {
            Label line = new Label(note);
            line.getStyleClass().addAll("small", "muted");
            lines.getChildren().add(line);
        }
        lines.getStyleClass().add("choice-lines");
        lines.setMouseTransparent(true);
        setGraphic(lines);
        setAccessibleText(title + ", " + String.join(", ", notes));
        setToggleGroup(group);
        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    }
}
