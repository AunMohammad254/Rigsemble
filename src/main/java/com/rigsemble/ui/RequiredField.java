package com.rigsemble.ui;

import java.util.Optional;

/** A text field that must be filled in. */
final class RequiredField extends FormField {

    private static final int MAX_LENGTH = 40;

    RequiredField(String id, String name, String example) {
        super(id, name, example);
    }

    @Override
    protected Optional<String> problem() {
        if (text().isEmpty()) {
            return Optional.of("Fill this in");
        }
        return text().length() > MAX_LENGTH
                ? Optional.of("Shorten it to " + MAX_LENGTH + " characters or fewer") : Optional.empty();
    }
}
