package com.rigsemble.ui;

import javafx.scene.control.TextField;

import java.util.Optional;

/** A text field. By itself it accepts anything. */
class FormField extends FormInput {

    private final TextField input;

    /**
     * @param id    the field gets the id "field-" and this, its error "error-" and this
     * @param input the field itself, for example a PasswordField
     */
    FormField(String id, String name, String example, TextField input) {
        super(id, name, input);
        this.input = input;
        input.setId("field-" + id);
        input.setPromptText(example);
    }

    FormField(String id, String name, String example) {
        this(id, name, example, new TextField());
    }

    final TextField input() {
        return input;
    }

    final String text() {
        return input.getText().strip();
    }

    @Override
    protected Optional<String> problem() {
        return Optional.empty();
    }

    @Override
    final void focusInput() {
        input.requestFocus();
    }
}
