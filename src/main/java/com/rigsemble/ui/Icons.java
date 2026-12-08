package com.rigsemble.ui;

import com.rigsemble.catalog.Category;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The bundled Phosphor icons. To add one, put its regular-weight SVG in {@code resources/icons} and add a constant
 * named after the file. Icons are coloured by the CSS colour {@code -icon-color}.
 */
public enum Icons {
    ARROW_LEFT,
    ARROW_RIGHT,
    BRAIN,
    CARET_DOWN,
    CARET_UP,
    CHECK,
    CHECK_CIRCLE,
    CIRCUITRY,
    CODE,
    COMPASS,
    CPU,
    CUBE,
    DESKTOP_TOWER,
    FAN,
    FILM_STRIP,
    GAME_CONTROLLER,
    GRAPHICS_CARD,
    HARD_DRIVES,
    LIGHTNING,
    MAGNIFYING_GLASS,
    MEMORY,
    MINUS,
    PLUS,
    SHIELD_CHECK,
    SHOPPING_CART_SIMPLE,
    SPARKLE,
    WARNING,
    X;

    private static final double VIEW_BOX = 256;
    private static final Pattern PATH_DATA = Pattern.compile("<path[^>]*\\sd=\"([^\"]+)\"");

    private List<String> paths;

    public static Icons of(Category category) {
        return switch (category) {
            case CPU -> CPU;
            case COOLER -> FAN;
            case GPU -> GRAPHICS_CARD;
            case MOTHERBOARD -> CIRCUITRY;
            case MEMORY -> MEMORY;
            case STORAGE -> HARD_DRIVES;
            case PSU -> LIGHTNING;
            case CASE -> DESKTOP_TOWER;
        };
    }

    /** A new node showing this icon in a square of the given size. */
    public Region node(double size) {
        Pane icon = new Pane();
        icon.getStyleClass().add("icon");
        icon.setMinSize(size, size);
        icon.setPrefSize(size, size);
        icon.setMaxSize(size, size);
        icon.setMouseTransparent(true);
        for (String data : paths()) {
            SVGPath path = new SVGPath();
            path.setContent(data);
            path.getStyleClass().add("icon-shape");
            path.getTransforms().add(new Scale(size / VIEW_BOX, size / VIEW_BOX));
            path.setManaged(false);
            icon.getChildren().add(path);
        }
        return icon;
    }

    private synchronized List<String> paths() {
        if (paths == null) {
            paths = load("/icons/" + name().toLowerCase(Locale.ROOT).replace('_', '-') + ".svg");
        }
        return paths;
    }

    private static List<String> load(String resource) {
        try (InputStream in = Icons.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing icon " + resource);
            }
            String svg = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            List<String> found = PATH_DATA.matcher(svg).results().map(m -> m.group(1)).toList();
            if (found.isEmpty()) {
                throw new IllegalStateException("No shapes in icon " + resource);
            }
            return found;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
