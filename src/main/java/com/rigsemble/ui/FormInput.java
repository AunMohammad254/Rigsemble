package com.rigsemble.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.Optional;

/** Something to fill in, with its label above and its error under it. Each kind decides itself what is wrong. */
abstract class FormInput extends VBox {

    private final Label error = BuilderUi.wrappingLabel("", "small", "conflict", "form-error");
    private final Node control;

    FormInput(String id, String name, Node control) {
        super(5);
        this.control = control;
        getStyleClass().add("form-input");
        Label label = BuilderUi.label(name, "field-label");
        label.setLabelFor(control);
        error.setId("error-" + id);
        getChildren().addAll(label, control, error);
        BuilderUi.show(error, false);
    }

    /** What has to be corrected, or empty if nothing has. */
    protected abstract Optional<String> problem();

    abstract void focusInput();

    /** Shows or clears the error. Returns whether the input is right. */
    final boolean check() {
        Optional<String> problem = problem();
        showError(problem.orElse(null));
        return problem.isEmpty();
    }

    final boolean hasError() {
        return error.isVisible();
    }

    /** @param message null for no error */
    final void showError(String message) {
        error.setText(message == null ? "" : message);
        BuilderUi.show(error, message != null);
        BuilderUi.toggle(control, "conflict", message != null);
        control.setAccessibleHelp(message == null ? null : "Error: " + message);
    }
}
