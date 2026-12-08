package com.rigsemble;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AppPathsTest {

    @Test
    void windowsUsesAppData() {
        assertEquals(Path.of("C:\\Users\\a\\AppData\\Roaming", "Rigsemble"),
                AppPaths.resolve("Windows 11", "C:\\Users\\a\\AppData\\Roaming", "C:\\Users\\a"));
    }

    @Test
    void windowsWithoutAppDataFallsBackToHomeFolder() {
        assertEquals(Path.of("home", ".rigsemble"), AppPaths.resolve("Windows 11", null, "home"));
        assertEquals(Path.of("home", ".rigsemble"), AppPaths.resolve("Windows 11", " ", "home"));
    }

    @Test
    void otherSystemsUseHomeFolder() {
        assertEquals(Path.of("home", ".rigsemble"), AppPaths.resolve("Linux", "ignored", "home"));
    }
}
