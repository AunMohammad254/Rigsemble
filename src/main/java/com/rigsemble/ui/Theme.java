package com.rigsemble.ui;

import javafx.scene.Scene;
import javafx.scene.text.Font;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;

/** Gives a scene the app's look: the bundled Inter fonts and {@code theme.css}. */
final class Theme {

    static {
        loadFont("/fonts/Inter-Regular.ttf");
        loadFont("/fonts/Inter-Medium.ttf");
    }

    private Theme() {
    }

    static void apply(Scene scene) {
        scene.getStylesheets().add(Objects.requireNonNull(Theme.class.getResource("/theme.css")).toExternalForm());
    }

    private static void loadFont(String resource) {
        try (InputStream in = Theme.class.getResourceAsStream(resource)) {
            if (in == null || Font.loadFont(in, 14) == null) {
                throw new IllegalStateException("Can't load font " + resource);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
