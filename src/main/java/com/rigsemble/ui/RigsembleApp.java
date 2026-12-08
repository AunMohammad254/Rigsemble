package com.rigsemble.ui;

import com.rigsemble.catalog.SampleCatalog;
import javafx.application.Application;
import javafx.scene.Scene;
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
        // Temporary: the builder screen replaces this.
        navigator.register(Screen.BUILDER, () -> new StackPane(new CaseView2D(state, true)));
        navigator.register(Screen.FINAL_BUILD, () -> new FinalBuildScreen(state, navigator, CaseView3D.isSupported()));

        // Search and the cart panel don't exist yet, so their buttons do nothing.
        TopBar topBar = new TopBar(state, () -> { }, () -> { });
        StackPane root = new StackPane(new BorderPane(navigator.view(), topBar, null, null, null));
        Toast.install(root);

        Scene scene = new Scene(root, WIDTH, HEIGHT);
        Theme.apply(scene);
        navigator.show(Screen.BUILDER);
        return scene;
    }
}
