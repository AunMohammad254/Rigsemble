package com.rigsemble.ui;

import com.rigsemble.build.Build;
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

    private final AppState state = new AppState(Builds.CATALOG);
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
            // The Intel CPU doesn't fit the AM5 board, and the 4090 needs more than 750W.
            state.setBuild(Builds.with("cpu-14700k", "gpu-rtx-4090", "psu-750"));
            FinalBuildScreen screen = show(true);
            Button add = button(screen, "add-to-cart");
            assertTrue(add.isDisabled());
            List<String> texts = texts(screen);
            new com.rigsemble.build.Compatibility().issues(state.getBuild())
                    .forEach(issue -> assertTrue(texts.contains(issue.message()), issue.message()));
            assertEquals(2, new com.rigsemble.build.Compatibility().issues(state.getBuild()).size());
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
                assertTrue(texts.contains(build.part(category).shortName()), category.name());
                assertTrue(texts.contains(com.rigsemble.Money.format(build.part(category).pricePkr())), category.name());
            }
            assertTrue(texts.contains(com.rigsemble.Money.format(build.totalPkr())));
            assertTrue(texts.contains("Sample prices"));
            assertTrue(texts.stream().anyMatch(t -> t.contains(new PerformanceEstimator().fps(build) + " fps")));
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
}
