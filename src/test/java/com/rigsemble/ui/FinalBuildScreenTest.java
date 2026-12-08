package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.build.PerformanceEstimator;
import com.rigsemble.catalog.Category;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinalBuildScreenTest {

    private final AppState state = Builds.state();
    private final Navigator navigator = new Navigator();

    @AfterEach
    void close() {
        state.close();
    }

    private FinalBuildScreen show(boolean supports3D) {
        navigator.register(Screen.BUILDER, StackPane::new);
        FinalBuildScreen screen = new FinalBuildScreen(state, navigator, supports3D);
        StackPane root = new StackPane(screen);
        Toast.install(root);
        Theme.apply(new Scene(root, 1360, 840));
        root.applyCss();
        root.layout();
        return screen;
    }

    private static void layOut(Node screen) {
        screen.getScene().getRoot().applyCss();
        screen.getScene().getRoot().layout();
    }

    private static Button button(Node screen, String id) {
        return (Button) screen.lookup("#" + id);
    }

    private static List<String> texts(Node node) {
        List<String> found = new ArrayList<>();
        if (node instanceof Labeled labeled && node.isVisible() && labeled.getText() != null) {
            found.add(labeled.getText());
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> found.addAll(texts(child)));
        }
        return found;
    }

    @Test
    void opensIn2DWithBothViewsAvailable() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            ToggleButton two = (ToggleButton) screen.lookup("#view-2d");
            ToggleButton three = (ToggleButton) screen.lookup("#view-3d");
            assertTrue(two.isSelected());
            assertFalse(three.isSelected());
            assertFalse(three.isDisabled());
            assertTrue(screen.isShowing2D());
            return null;
        });
    }

    @Test
    void oneViewIsAlwaysSelected() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            ToggleButton two = (ToggleButton) screen.lookup("#view-2d");
            ToggleButton three = (ToggleButton) screen.lookup("#view-3d");
            two.fire();
            assertTrue(two.isSelected());
            three.fire();
            assertTrue(three.isSelected());
            assertFalse(two.isSelected());
            assertFalse(screen.isShowing2D());
            three.fire();
            assertTrue(three.isSelected());
            two.fire();
            assertTrue(screen.isShowing2D());
            return null;
        });
    }

    @Test
    void without3DSupportTheThreeDButtonIsDisabledAnd2DShows() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(false);
            assertTrue(screen.lookup("#view-3d").isDisabled());
            assertTrue(((ToggleButton) screen.lookup("#view-2d")).isSelected());
            assertTrue(screen.isShowing2D());
            return null;
        });
    }

    @Test
    void aConflictDisablesAddToCartAndShowsEveryRuleMessage() throws Exception {
        FxTest.onFx(() -> {
            // The Intel CPU doesn't fit the AM5 board, the 4090 needs more than 750W, and the cooler is too weak.
            state.setBuild(Builds.with("cpu-14700k", "gpu-rtx-4090", "psu-750"));
            FinalBuildScreen screen = show(true);
            Button add = button(screen, "add-to-cart");
            assertTrue(add.isDisabled());
            List<String> texts = texts(screen);
            new com.rigsemble.build.Compatibility().issues(state.getBuild())
                    .forEach(issue -> assertTrue(texts.contains(issue.message()), issue.message()));
            assertEquals(3, new com.rigsemble.build.Compatibility().issues(state.getBuild()).size());
            return null;
        });
    }

    @Test
    void aValidBuildAddsOneLineAndShowsAToast() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            Build build = state.getBuild();
            Button add = button(screen, "add-to-cart");
            assertFalse(add.isDisabled());
            add.fire();
            assertEquals(1, state.cart().lines().size());
            String name = new PerformanceEstimator().buildName(build, state.getPurpose());
            assertEquals(name, state.cart().lines().getFirst().name());
            assertEquals(build, state.cart().lines().getFirst().build());
            assertEquals(1, state.cartItemCountProperty().get());
            assertTrue(add.isDisabled());
            assertEquals("Added", add.getText());
            assertTrue(texts(screen.getScene().getRoot()).contains(name + " added to cart"));
            return null;
        });
    }

    @Test
    void theButtonComesBackAndAClickAddsAnotherLine() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            Button add = button(screen, "add-to-cart");
            add.fire();
            add.fire();
            assertEquals(1, state.cart().lines().size());
            screen.finishAddedPause();
            assertFalse(add.isDisabled());
            assertEquals("Add to cart", add.getText());
            add.fire();
            assertEquals(2, state.cart().lines().size());
            return null;
        });
    }

    @Test
    void theLastOneCanOnlyBeAddedOnce() throws Exception {
        FxTest.onFx(() -> {
            Inventory few = Inventory.of(Builds.CATALOG, 5);
            few.item("gpu-rtx-4070s").setQuantity(1);
            state.refresh(few);
            FinalBuildScreen screen = show(true);
            button(screen, "add-to-cart").fire();
            screen.finishAddedPause();
            layOut(screen);
            assertTrue(button(screen, "add-to-cart").isDisabled());
            assertTrue(texts(screen).contains("Not enough in stock, counting what is in your cart: "
                    + state.getBuild().gpu().name()), texts(screen).toString());
            assertEquals(1, state.cart().lines().size());
            return null;
        });
    }

    /** A screen that was left stays in memory for a while and still hears about changes. */
    @Test
    void anUnfinishedBuildLeadsBackToTheBuilder() throws Exception {
        FxTest.onFx(() -> {
            show(true);
            state.setBuild(state.getBuild().without(com.rigsemble.catalog.Category.GPU));
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            state.setBuild(Build.empty());
            return null;
        });
    }

    @Test
    void theTotalAndAddToCartNeedNoScrollingInTheSmallestWindow() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            for (Build build : List.of(Builds.with(), Builds.with("cpu-14700k", "gpu-rtx-4090", "ram-32-d4", "cool-basic"))) {
                state.setBuild(build);
                ((StackPane) screen.getScene().getRoot()).resize(1264, 620);
                layOut(screen);
                layOut(screen);
                for (String selector : List.of("#add-to-cart", ".total")) {
                    Node node = screen.lookup(selector);
                    double bottom = node.localToScene(node.getLayoutBounds()).getMaxY();
                    assertTrue(bottom <= 620, selector + " ends at " + bottom);
                    Node list = screen.lookup(".summary .scroll-pane");
                    assertTrue(node.localToScene(node.getLayoutBounds()).getMinY()
                            >= list.localToScene(list.getLayoutBounds()).getMaxY(), selector + " could be scrolled away");
                }
            }
            return null;
        });
    }

    @Test
    void aNewPriceShowsWhileTheScreenIsOpen() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            Inventory now = Inventory.of(Builds.CATALOG, 5);
            now.item("gpu-rtx-4070s").setPrice(200_000);
            state.refresh(now);
            layOut(screen);
            assertTrue(texts(screen).contains("PKR 540,000"), texts(screen).toString());
            return null;
        });
    }

    @Test
    void editBuildGoesBackToTheBuilder() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            Button back = button(screen, "edit-build");
            assertEquals("Edit build", back.getText());
            back.fire();
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            return null;
        });
    }

    @Test
    void listsAllSevenPartsWithPricesTotalAndFps() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            List<String> texts = texts(screen);
            Build build = state.getBuild();
            for (Category category : Category.values()) {
                assertTrue(texts.contains(build.part(category).name()), category.name());
                assertTrue(texts.contains(com.rigsemble.Money.format(build.part(category).pricePkr())), category.name());
            }
            assertTrue(texts.contains(com.rigsemble.Money.format(build.totalPkr())));
            assertTrue(texts.contains("Sample prices"));
            assertTrue(texts.stream().anyMatch(t -> t.contains(new PerformanceEstimator().fps(build).orElseThrow() + " fps")));
            return null;
        });
    }

    @Test
    void usesTheSameWordingAndFullNamesAsTheBuilderScreen() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            assertTrue(texts(screen).contains("All parts compatible"));
            assertFalse(texts(screen).contains("All parts work together"));

            state.setBuild(Builds.all().stream()
                    .filter(build -> new com.rigsemble.build.Compatibility().issues(build).size() == 1).findFirst().orElseThrow());
            layOut(screen);
            assertTrue(texts(screen).contains("1 compatibility issue"), texts(screen).toString());

            Build conflicting = Builds.with("cpu-14700k", "gpu-rtx-4090", "psu-750");
            state.setBuild(conflicting);
            layOut(screen);
            int count = new com.rigsemble.build.Compatibility().issues(conflicting).size();
            assertTrue(count > 1, "needs several issues for this check");
            assertTrue(texts(screen).contains(count + " compatibility issues"), texts(screen).toString());
            return null;
        });
    }

    @Test
    void theLongestPartNameFitsAt1280Wide() throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, StackPane::new);
            FinalBuildScreen screen = new FinalBuildScreen(state, navigator, false);
            StackPane root = new StackPane(screen);
            Theme.apply(new Scene(root, 1280, 720));
            for (Category category : Category.values()) {
                for (com.rigsemble.catalog.Part part : Builds.CATALOG.parts(category)) {
                    state.setBuild(state.getBuild().with(part));
                    layOut(screen);
                    javafx.scene.control.Label name = screen.lookupAll(".part-name").stream().map(javafx.scene.control.Label.class::cast)
                            .filter(label -> label.getText().equals(part.name())).findFirst().orElseThrow();
                    assertTrue(name.getWidth() >= name.prefWidth(-1) - 0.5,
                            part.name() + " is cut short: " + name.getWidth() + " < " + name.prefWidth(-1));
                }
            }
            return null;
        });
    }

    @Test
    void theThreeDViewIsOnlyBuiltWhenAsked() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            assertEquals(null, screen.lookup(".case-view-3d"));
            ((ToggleButton) screen.lookup("#view-3d")).fire();
            layOut(screen);
            assertTrue(screen.lookup(".case-view-3d") != null);
            assertTrue(screen.lookup("#reset-view").isVisible());
            return null;
        });
    }
    // Changes while the screen is open

    private static <T extends Node> T find(Node node, Class<T> type) {
        if (type.isInstance(node)) {
            return type.cast(node);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                T found = find(child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean conflictShownIn2D(FinalBuildScreen screen) {
        CaseView2D view = find(screen, CaseView2D.class);
        for (Category category : Category.values()) {
            if (view.partButton(category).getStyleClass().contains("conflict")) {
                return true;
            }
        }
        return false;
    }

    @Test
    void aChangeOfBuildWhileOpenUpdatesEverythingAndTheCartGetsExactlyWhatIsShown() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            ((ToggleButton) screen.lookup("#view-3d")).fire();
            layOut(screen);
            screen.view3D().rotateBy(40, 10);
            screen.view3D().zoomBy(1.5);
            double yaw = screen.view3D().yaw();
            double pitch = screen.view3D().pitch();
            double zoom = screen.view3D().zoom();

            Build conflicting = Builds.with("cpu-14700k", "gpu-rtx-4090", "psu-750");
            state.setBuild(conflicting);
            layOut(screen);
            assertTrue(button(screen, "add-to-cart").isDisabled());
            List<String> texts = texts(screen);
            assertTrue(texts.contains(com.rigsemble.Money.format(conflicting.totalPkr())));
            new com.rigsemble.build.Compatibility().issues(conflicting)
                    .forEach(issue -> assertTrue(texts.contains(issue.message()), issue.message()));
            assertTrue(texts.contains(conflicting.cpu().name()));
            assertTrue(texts.stream().anyMatch(t -> t.contains(new PerformanceEstimator().fps(conflicting).orElseThrow() + " fps")));
            assertTrue(conflictShownIn2D(screen));
            assertEquals(conflicting, screen.view3D().build());
            // The 3D view stays where the customer left it.
            assertFalse(screen.isShowing2D());
            assertEquals(yaw, screen.view3D().yaw());
            assertEquals(pitch, screen.view3D().pitch());
            assertEquals(zoom, screen.view3D().zoom());

            Build valid = Builds.with("gpu-rx-7800xt", "psu-1000", "case-h5");
            state.setBuild(valid);
            layOut(screen);
            Button add = button(screen, "add-to-cart");
            assertFalse(add.isDisabled());
            List<String> validTexts = texts(screen);
            assertTrue(validTexts.contains(com.rigsemble.Money.format(valid.totalPkr())));
            assertFalse(validTexts.stream().anyMatch(t -> t.contains("Socket mismatch") || t.contains("PSU under-spec")));
            assertFalse(conflictShownIn2D(screen));
            assertEquals(valid, screen.view3D().build());
            assertEquals(yaw, screen.view3D().yaw());
            add.fire();
            assertEquals(1, state.cart().lines().size());
            assertEquals(valid, state.cart().lines().getFirst().build());
            return null;
        });
    }

    @Test
    void aChangeDuringTheAddedPauseEndsThePause() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            button(screen, "add-to-cart").fire();
            assertTrue(button(screen, "add-to-cart").isDisabled());
            state.setBuild(Builds.with("psu-1000"));
            layOut(screen);
            Button add = button(screen, "add-to-cart");
            assertFalse(add.isDisabled());
            assertEquals("Add to cart", add.getText());
            add.fire();
            assertEquals(2, state.cart().lines().size());
            assertEquals(state.getBuild(), state.cart().lines().getLast().build());
            return null;
        });
    }

    @Test
    void aChangeOfPurposeChangesTheName() throws Exception {
        FxTest.onFx(() -> {
            FinalBuildScreen screen = show(true);
            assertTrue(texts(screen).contains("Vanguard Pro"));
            state.setPurpose(com.rigsemble.build.PurposeProfile.EDITING);
            layOut(screen);
            String name = new PerformanceEstimator().buildName(state.getBuild(), state.getPurpose());
            assertTrue(texts(screen).contains(name));
            assertFalse(texts(screen).contains("Vanguard Pro"));
            button(screen, "add-to-cart").fire();
            assertEquals(name, state.cart().lines().getFirst().name());
            assertTrue(texts(screen.getScene().getRoot()).contains(name + " added to cart"));
            return null;
        });
    }

    private java.lang.ref.WeakReference<FinalBuildScreen> showInWindowAndReplace(javafx.stage.Stage stage) {
        Navigator nav = new Navigator();
        nav.register(Screen.BUILDER, StackPane::new);
        nav.register(Screen.FINAL_BUILD, () -> new FinalBuildScreen(state, nav, true));
        StackPane root = new StackPane(nav.view());
        Theme.apply(new Scene(root, 1360, 840));
        stage.setScene(root.getScene());
        stage.show();
        nav.show(Screen.FINAL_BUILD);
        FinalBuildScreen screen = (FinalBuildScreen) nav.view().getChildren().getFirst();
        ((ToggleButton) screen.lookup("#view-3d")).fire();
        root.applyCss();
        root.layout();
        java.lang.ref.WeakReference<FinalBuildScreen> reference = new java.lang.ref.WeakReference<>(screen);
        nav.show(Screen.BUILDER);
        return reference;
    }

    @Test
    void aReplacedScreenIsNotKeptInMemoryByTheState() throws Exception {
        // Hiding the last window would otherwise shut the toolkit down for the other tests.
        FxTest.onFx(() -> {
            javafx.application.Platform.setImplicitExit(false);
            return null;
        });
        javafx.stage.Stage stage = FxTest.onFx(javafx.stage.Stage::new);
        java.lang.ref.WeakReference<FinalBuildScreen> reference = FxTest.onFx(() -> {
            java.lang.ref.WeakReference<FinalBuildScreen> weak = showInWindowAndReplace(stage);
            state.setBuild(Builds.with("psu-1000"));
            state.setPurpose(com.rigsemble.build.PurposeProfile.AI_ML);
            return weak;
        });
        // The toolkit lets go of a replaced node on a later pulse, so the JavaFX thread must be free between tries.
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (reference.get() != null && System.nanoTime() < deadline) {
            System.gc();
            FxTest.onFx(() -> null);
        }
        FxTest.onFx(() -> {
            stage.hide();
            return null;
        });
        assertEquals(null, reference.get(), "the old screen is still referenced");
    }
}
