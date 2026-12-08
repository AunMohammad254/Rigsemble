package com.rigsemble.ui;

import com.rigsemble.AppPaths;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.storage.Database;
import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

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
        stage.getIcons().addAll(windowIcons());
        Rectangle2D area = javafx.stage.Screen.getPrimary().getVisualBounds();
        WindowFit fit = WindowFit.forArea(area.getMinX(), area.getMinY(), area.getWidth(), area.getHeight());
        stage.setMinWidth(fit.minWidth());
        stage.setMinHeight(fit.minHeight());
        stage.setScene(scene);
        if (fit.resize()) {
            // The usable area is too small for the normal window, so the outer window is set to fit inside it.
            stage.setX(fit.x());
            stage.setY(fit.y());
            stage.setWidth(fit.width());
            stage.setHeight(fit.height());
        }
        stage.show();
        startup.open();
    }

    /** The logo at 32 and 256 pixels, the same pictures as in packaging/rigsemble.ico. Windows picks the one it needs. */
    static List<Image> windowIcons() {
        return List.of(icon("/icon-32.png"), icon("/icon-256.png"));
    }

    private static Image icon(String resource) {
        return new Image(Objects.requireNonNull(RigsembleApp.class.getResource(resource)).toExternalForm());
    }

    @Override
    public void stop() {
        if (startup != null) {
            startup.close();
        }
    }

    /** The app's scene with its own state and the sample catalog, without checkout. */
    public static Scene createScene() {
        return createScene(new AppState(Inventory.of(SampleCatalog.create(), 10)));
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
    static void fill(Scene scene, AppState state, AppServices services) {
        Navigator navigator = new Navigator();
        navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
        navigator.register(Screen.FINAL_BUILD,
            () -> new FinalBuildScreen(state, navigator, CaseView3D.isSupported()));

        CartPanel cart = new CartPanel(state, () -> navigator.show(Screen.CHECKOUT));
        SearchPalette search = new SearchPalette(state, navigator);
        // Only one of the two is open at a time.
        Runnable openSearch = () -> {
            if (!navigator.lockedProperty().get()) {
                cart.close();
                search.open();
            }
        };
        Runnable openCart = () -> {
            search.close();
            cart.open();
        };
        TopBar topBar = new TopBar(state, openSearch, openCart);
        topBar.disableProperty().bind(navigator.lockedProperty());
        topBar.addLink("Builder", navigator, Screen.BUILDER, Screen.FINAL_BUILD);
        if (services != null) {
            PurchaseSession.install(state, navigator, services);
            navigator.register(Screen.FIND_ORDER, () -> new FindOrderScreen(state, services));
            topBar.addLink("Find my order", navigator, Screen.FIND_ORDER);
            navigator.register(Screen.OWNER_SIGN_IN, () -> new OwnerSignInScreen(state, navigator, services));
            navigator.register(Screen.OWNER_ORDERS, () -> new OwnerOrdersScreen(state, navigator, services));
            navigator.register(Screen.OWNER_PARTS, () -> new OwnerPartsScreen(state, navigator, services));
            topBar.addLink("Owner", navigator, Screen.OWNER_ORDERS, Screen.OWNER_PARTS, Screen.OWNER_SIGN_IN);
            OwnerWatch.install(scene.getRoot(), navigator, services.owner());
        }

        StackPane root = (StackPane) scene.getRoot();
        root.getChildren().setAll(new BorderPane(navigator.view(), topBar, null, null, null));
        Toast.install(root);
        root.getChildren().addAll(cart, search);
        navigator.show(Screen.BUILDER);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.K, KeyCombination.CONTROL_DOWN), openSearch);
    }
}
