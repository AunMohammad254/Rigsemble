package com.rigsemble;

import com.rigsemble.ui.RigsembleApp;
import javafx.application.Application;

/** Entry point. Does not extend Application, so the app also starts from the plain classpath. */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(RigsembleApp.class, args);
    }
}
