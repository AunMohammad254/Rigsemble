package com.rigsemble.ui;

import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** A labelled text field with its error under it. */
final class FormField extends VBox {

    private final TextField input;
    private final Label error = BuilderUi.wrappingLabel("", "small", "conflict");

    /**
     * @param id    the field gets the id "field-" and this, its error "error-" and this
     * @param input the field itself, for example a PasswordField
     */
    FormField(String id, String name, String example, TextField input) {
        super(5);
        this.input = input;
        input.setId("field-" + id);
        input.setPromptText(example);
        error.setId("error-" + id);
        Label label = BuilderUi.label(name, "field-label");
        label.setLabelFor(input);
        getChildren().addAll(label, input, error);
        showError(null);
    }

    FormField(String id, String name, String example) {
        this(id, name, example, new TextField());
    }

    TextField input() {
        return input;
    }

    String text() {
        return input.getText().strip();
    }

    boolean hasError() {
        return error.isVisible();
    }

    /** @param message null for no error */
    void showError(String message) {
        error.setText(message == null ? "" : message);
        BuilderUi.show(error, message != null);
        BuilderUi.toggle(input, "conflict", message != null);
        input.setAccessibleHelp(message == null ? null : "Error: " + message);
    }
}
