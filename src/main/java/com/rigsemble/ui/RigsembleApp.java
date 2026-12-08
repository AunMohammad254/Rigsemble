package com.rigsemble.ui;

import com.rigsemble.AppPaths;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.storage.Database;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.time.Duration;

public class RigsembleApp extends Application {

    static final double WIDTH = 1360;
    static final double HEIGHT = 900;
    static final double MIN_WIDTH = 1280;
    static final double MIN_HEIGHT = 720;

    private static final Duration TEST_PAYMENT_TIME = Duration.ofMillis(1200);

    private AppStartup startup;

    @Override
    public void start(Stage stage) {
        Scene scene = emptyScene();
        startup = new AppStartup(AppPaths.defaultDir(), new MockPaymentGateway(TEST_PAYMENT_TIME),
                (StackPane) scene.getRoot(), Database::open, (state, services) -> fill(scene, state, services));
        stage.setTitle("Rigsemble");
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setScene(scene);
        stage.show();
        startup.open();
    }

    @Override
    public void stop() {
        if (startup != null) {
            startup.close();
        }
    }

    /** The app's scene with its own state and the sample catalog, without checkout. */
    public static Scene createScene() {
        return createScene(new AppState(SampleCatalog.create()));
    }

    /** The app's scene without checkout, which needs a data folder. */
    static Scene createScene(AppState state) {
        Scene scene = emptyScene();
        fill(scene, state, null);
        return scene;
    }

    /** The window's only scene. Its root is a StackPane that stays the same while its content changes. */
    static Scene emptyScene() {
        Scene scene = new Scene(new StackPane(), WIDTH, HEIGHT);
        Theme.apply(scene);
        return scene;
    }

    /** Puts the app in the scene. Without services there are no purchase screens. */
    static void fill(Scene scene, AppState state, PurchaseServices services) {
        Navigator navigator = new Navigator();
        // Temporary: the builder screen replaces this.
        navigator.register(Screen.BUILDER, () -> new StackPane(new CaseView2D(state, true)));

        CartPanel cart = new CartPanel(state, () -> navigator.show(Screen.CHECKOUT));
        // Search doesn't exist yet, so its button does nothing.
        TopBar topBar = new TopBar(state, () -> { }, cart::open);
        if (services != null) {
            PurchaseSession.install(state, navigator, services, topBar);
        }
        StackPane root = (StackPane) scene.getRoot();
        root.getChildren().setAll(new BorderPane(navigator.view(), topBar, null, null, null));
        Toast.install(root);
        root.getChildren().add(cart);
        navigator.show(Screen.BUILDER);
    }
}
