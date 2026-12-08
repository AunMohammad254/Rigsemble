package com.rigsemble.ui;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FxTestTest {

    private static Scene sceneWithStylesheet(String url) {
        Scene scene = new Scene(new StackPane(), 100, 100);
        scene.getStylesheets().add(url);
        scene.getRoot().applyCss();
        return scene;
    }

    @Test
    void cleanTaskPasses() throws Exception {
        assertEquals("ok", FxTest.onFx(() -> {
            new Scene(new StackPane(), 100, 100).getRoot().applyCss();
            return "ok";
        }));
    }

    @Test
    void missingStylesheetFails(@TempDir Path dir) {
        Path missing = dir.resolve("missing-sheet.css");
        AssertionError error = assertThrows(AssertionError.class,
                () -> FxTest.onFx(() -> sceneWithStylesheet(missing.toUri().toString())));
        assertTrue(error.getMessage().contains("missing-sheet.css"), error.getMessage());
    }

    @Test
    void brokenStylesheetFails(@TempDir Path dir) throws Exception {
        Path broken = dir.resolve("broken-sheet.css");
        Files.writeString(broken, ".root { -fx-background-color: ; ");
        AssertionError error = assertThrows(AssertionError.class,
                () -> FxTest.onFx(() -> sceneWithStylesheet(broken.toUri().toString())));
        assertTrue(error.getMessage().contains("broken-sheet.css"), error.getMessage());
    }

    @Test
    void taskFailureWinsOverLoggedWarnings(@TempDir Path dir) {
        Path missing = dir.resolve("missing-sheet.css");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> FxTest.onFx(() -> {
                    sceneWithStylesheet(missing.toUri().toString());
                    throw new IllegalStateException("task failed");
                }));
        assertEquals("task failed", thrown.getMessage());
    }
}
