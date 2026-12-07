package com.rigsemble.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class RigsembleApp extends Application {

    static final double WIDTH = 1360;
    static final double HEIGHT = 900;
    static final double MIN_WIDTH = 1280;
    static final double MIN_HEIGHT = 720;

    @Override
    public void start(Stage stage) {
        stage.setTitle("Rigsemble");
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setScene(createScene());
        stage.show();
    }

    public static Scene createScene() {
        return new Scene(new StackPane(), WIDTH, HEIGHT);
    }
}
