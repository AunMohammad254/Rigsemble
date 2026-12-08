package com.rigsemble.ui;

import com.rigsemble.catalog.SampleCatalog;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class RigsembleApp extends Application {

    static final double WIDTH = 1360;
    static final double HEIGHT = 900;
    static final double MIN_WIDTH = 1280;
    static final double MIN_HEIGHT = 720;

    private AppState state;

    @Override
    public void start(Stage stage) {
        state = new AppState(SampleCatalog.create());
        stage.setTitle("Rigsemble");
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setScene(createScene(state));
        stage.show();
    }

    @Override
    public void stop() {
        if (state != null) {
            state.close();
        }
    }

    /** The app's scene with its own state and the sample catalog. */
    public static Scene createScene() {
        return createScene(new AppState(SampleCatalog.create()));
    }

    static Scene createScene(AppState state) {
        Navigator navigator = new Navigator();
        navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));

        SearchPalette search = new SearchPalette(state, navigator);
        // The cart panel doesn't exist yet, so its button does nothing.
        TopBar topBar = new TopBar(state, search::open, () -> { });
        StackPane root = new StackPane(new BorderPane(navigator.view(), topBar, null, null, null), search);
        Toast.install(root);

        Scene scene = new Scene(root, WIDTH, HEIGHT);
        Theme.apply(scene);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.K, KeyCombination.CONTROL_DOWN), search::open);
        navigator.show(Screen.BUILDER);
        return scene;
    }
}
