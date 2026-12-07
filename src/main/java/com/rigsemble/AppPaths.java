package com.rigsemble;

import java.nio.file.Path;
import java.util.Locale;

/** Where Rigsemble keeps its files on this computer. */
public final class AppPaths {

    private AppPaths() {
    }

    /** {@code %APPDATA%\Rigsemble} on Windows, otherwise {@code ~/.rigsemble}. */
    public static Path defaultDir() {
        return resolve(System.getProperty("os.name", ""), System.getenv("APPDATA"), System.getProperty("user.home"));
    }

    static Path resolve(String osName, String appData, String userHome) {
        boolean windows = osName.toLowerCase(Locale.ROOT).contains("win");
        if (windows && appData != null && !appData.isBlank()) {
            return Path.of(appData, "Rigsemble");
        }
        return Path.of(userHome, ".rigsemble");
    }
}
