package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaseView2DTest {

    private final AppState state = new AppState(Builds.CATALOG);
    private final SimpleBooleanProperty reducedMotion = new SimpleBooleanProperty(false);

    @AfterEach
    void close() {
        state.close();
    }

    private CaseView2D view(boolean interactive) {
        return new CaseView2D(state, interactive, reducedMotion);
    }

    private static StackPane show(Node view) {
        StackPane root = new StackPane(view);
        Theme.apply(new Scene(root, 800, 600));
        layOut(root);
        return root;
    }

    private static void layOut(StackPane root) {
        root.applyCss();
        root.layout();
    }

    private static Set<Category> withClass(CaseView2D view, String styleClass) {
        Set<Category> found = EnumSet.noneOf(Category.class);
        for (Category category : Category.values()) {
            if (view.partButton(category).getStyleClass().contains(styleClass)) {
                found.add(category);
            }
        }
        return found;
    }

    private static long visibleGpuFans(CaseView2D view) {
        return view.lookupAll(".gpu-fan").stream().filter(Node::isVisible).count();
    }

    @Test
    void firingAPartMakesItsCategoryActive() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            show(view);
            for (Category category : Category.values()) {
                view.partButton(category).fire();
                assertEquals(category, state.getActiveCategory());
                assertEquals(Set.of(category), withClass(view, "active"));
            }
            view.partButton(Category.GPU).fire();
            assertEquals(Category.GPU, state.getActiveCategory());
            return null;
        });
    }

    @Test
    void intelCpuOnAm5BoardMarksBothParts() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            show(view);
            assertEquals(Set.of(), withClass(view, "conflict"));
            state.setBuild(Builds.with("cpu-14700k", "psu-1000", "cool-ak620"));
            assertEquals(Set.of(Category.CPU, Category.MOTHERBOARD), withClass(view, "conflict"));
            state.setBuild(Builds.with("cpu-14700k", "psu-1000", "mb-z790", "cool-ak620"));
            assertEquals(Set.of(), withClass(view, "conflict"));
            return null;
        });
    }

    @Test
    void the4090ShowsThreeFans() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            show(view);
            assertEquals(2, visibleGpuFans(view));
            state.setBuild(Builds.with("gpu-rtx-4090"));
            assertEquals(3, visibleGpuFans(view));
            return null;
        });
    }

    @Test
    void accessibleTextNamesThePart() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            state.setBuild(Builds.with("gpu-rtx-4090"));
            Button gpu = view.partButton(Category.GPU);
            assertEquals("Graphics: GeForce RTX 4090, change", gpu.getAccessibleText());
            assertTrue(gpu.isFocusTraversable());
            return null;
        });
    }

    @Test
    void readOnlyViewShowsConflictsButCannotBeUsed() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(false);
            show(view);
            state.setBuild(Builds.with("cpu-14700k", "psu-1000", "cool-ak620"));
            state.setActiveCategory(Category.PSU);
            assertEquals(Set.of(), withClass(view, "active"));
            assertEquals(Set.of(Category.CPU, Category.MOTHERBOARD), withClass(view, "conflict"));
            for (Category category : Category.values()) {
                Button button = view.partButton(category);
                assertFalse(button.isFocusTraversable());
                assertTrue(button.isMouseTransparent());
                button.fire();
            }
            assertEquals(Category.PSU, state.getActiveCategory());
            assertEquals("Processor: Intel Core i7-14700K", view.partButton(Category.CPU).getAccessibleText());
            return null;
        });
    }

    private static double opacity(CaseView2D view, Category category, String layer) {
        return view.partButton(category).lookup(layer).getOpacity();
    }

    @Test
    void highlightsFadeInAndOut() throws Exception {
        CaseView2D view = FxTest.onFx(() -> view(true));
        StackPane root = FxTest.onFx(() -> show(view));
        FxTest.onFx(() -> {
            assertEquals(1, opacity(view, Category.GPU, ".active-highlight"));
            state.setActiveCategory(Category.PSU);
            state.setBuild(Builds.with("cpu-14700k", "psu-1000", "cool-ak620"));
            layOut(root);
            assertTrue(opacity(view, Category.PSU, ".active-highlight") < 1, "jumped in");
            assertTrue(opacity(view, Category.GPU, ".active-highlight") > 0, "jumped out");
            assertTrue(opacity(view, Category.CPU, ".conflict-highlight") < 1, "jumped in");
            return null;
        });
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (System.nanoTime() < deadline
                && FxTest.onFx(() -> opacity(view, Category.CPU, ".conflict-highlight") < 1
                        || opacity(view, Category.GPU, ".active-highlight") > 0)) {
            Thread.sleep(20);
        }
        FxTest.onFx(() -> {
            assertEquals(1, opacity(view, Category.PSU, ".active-highlight"));
            assertEquals(0, opacity(view, Category.GPU, ".active-highlight"));
            assertEquals(1, opacity(view, Category.CPU, ".conflict-highlight"));
            // Leaving the scene jumps to the end of a fade.
            state.setActiveCategory(Category.CPU);
            root.getChildren().clear();
            assertEquals(1, opacity(view, Category.CPU, ".active-highlight"));
            assertEquals(0, opacity(view, Category.PSU, ".active-highlight"));
            return null;
        });
    }

    @Test
    void sizeChangesAnimateOnTheSameNodes() throws Exception {
        CaseView2D view = FxTest.onFx(() -> view(true));
        StackPane root = FxTest.onFx(() -> show(view));
        Button gpu = view.partButton(Category.GPU);
        FxTest.onFx(() -> {
            assertEquals(300, gpu.getWidth());
            state.setBuild(Builds.with("gpu-rtx-4090", "case-h5"));
            layOut(root);
            assertTrue(gpu.getWidth() < 372, "jumped instead of animating");
            return null;
        });
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (FxTest.onFx(view::isResizing) && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        FxTest.onFx(() -> {
            layOut(root);
            assertSame(gpu, view.partButton(Category.GPU));
            assertEquals(372, gpu.getWidth());
            assertEquals(60, gpu.getHeight());
            assertEquals(500, view.getWidth());
            assertEquals(430, view.getHeight());
            return null;
        });
    }

    /** The drawing of a part must start exactly at the corner of its button, whatever the button's size. */
    @Test
    void everyPartsDrawingStartsAtItsButtonsCorner() throws Exception {
        CaseView2D view = FxTest.onFx(() -> view(true));
        StackPane root = FxTest.onFx(() -> show(view));
        FxTest.onFx(() -> {
            for (Build build : Builds.all()) {
                state.setBuild(build);
                layOut(root);
                assertDrawingsAtCorners(view, build.toString());
            }
            return null;
        });
        // A resize: the parts change size, and the animation runs to its end.
        for (Build build : List.of(Builds.with("gpu-rtx-4090", "case-h5"), Builds.with("case-h5"))) {
            FxTest.onFx(() -> {
                state.setBuild(build);
                layOut(root);
                return null;
            });
            long deadline = System.nanoTime() + 10_000_000_000L;
            while (FxTest.onFx(view::isResizing) && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            FxTest.onFx(() -> {
                layOut(root);
                assertDrawingsAtCorners(view, "after a resize");
                root.getChildren().clear();
                return null;
            });
        }
    }

    private static void assertDrawingsAtCorners(CaseView2D view, String when) {
        for (Category category : Category.values()) {
            Node graphic = view.partButton(category).getGraphic();
            assertEquals(0, graphic.getLayoutX() + graphic.getTranslateX(), 1e-9, category + " x, " + when);
            assertEquals(0, graphic.getLayoutY() + graphic.getTranslateY(), 1e-9, category + " y, " + when);
        }
    }

    /** Fans and pulses never need 60 frames a second. */
    @Test
    void endlessAnimationsRunAtThirtyFramesASecond() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            List<javafx.animation.Animation> loops = view.loopAnimations();
            assertTrue(loops.size() >= 6, "fans and memory pulses: " + loops.size());
            for (javafx.animation.Animation loop : loops) {
                assertEquals(30, loop.getTargetFramerate(), 1e-9);
            }
            return null;
        });
    }

    @Test
    void leavingTheSceneStopsAnimationsAndFinishesTheResize() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            assertFalse(view.isAnimating());
            StackPane root = show(view);
            assertTrue(view.isAnimating());
            state.setBuild(Builds.with("case-h5"));
            assertTrue(view.isResizing());
            root.getChildren().clear();
            assertFalse(view.isAnimating());
            assertFalse(view.isResizing());
            assertEquals(500, view.prefWidth(-1));
            root.getChildren().add(view);
            assertTrue(view.isAnimating());
            root.getChildren().clear();
            return null;
        });
    }

    /**
     * A drawing that keeps changing size makes every pulse lay the window out again, so an idle window would use a
     * processor core (and a minimised one, which is not slowed down to the screen's refresh rate, even more).
     */
    @Test
    void theLayoutSettlesAndStaysStill() throws Exception {
        CaseView2D[] view = new CaseView2D[1];
        int[] changes = new int[1];
        javafx.stage.Stage[] stage = new javafx.stage.Stage[1];
        FxTest.onFx(() -> {
            javafx.application.Platform.setImplicitExit(false);
            view[0] = view(true);
            Scene scene = new Scene(new StackPane(view[0]), 800, 600);
            Theme.apply(scene);
            stage[0] = new javafx.stage.Stage();
            stage[0].setScene(scene);
            stage[0].show();
            return null;
        });
        // Lets the first layouts finish, then watches for a while.
        Thread.sleep(1000);
        FxTest.onFx(() -> {
            for (Category category : Category.values()) {
                view[0].partButton(category).getGraphic().layoutBoundsProperty().addListener(o -> changes[0]++);
            }
            return null;
        });
        Thread.sleep(1000);
        FxTest.onFx(() -> {
            stage[0].getScene().setRoot(new StackPane());
            stage[0].close();
            return null;
        });
        assertEquals(0, changes[0], "part drawings were resized again after the layout was done");
    }

    /** A minimised window shows nothing, but its animations would still use a whole processor core. */
    @Test
    void minimisingTheWindowPausesTheAnimationsAndRestoringItResumesThem() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = view(true);
            StackPane root = new StackPane(view);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            Scene scene = new Scene(root, 800, 600);
            Theme.apply(scene);
            stage.setScene(scene);
            assertTrue(view.isAnimating());
            stage.setIconified(true);
            assertFalse(view.isAnimating());
            stage.setIconified(false);
            assertTrue(view.isAnimating());

            // A view that is added later, or whose window was minimised before, follows the same rule.
            stage.setIconified(true);
            root.getChildren().clear();
            root.getChildren().add(view);
            assertFalse(view.isAnimating());
            stage.setIconified(false);
            assertTrue(view.isAnimating());
            root.getChildren().clear();
            return null;
        });
    }

    @Test
    void reducedMotionStopsTheSpinAndPulse() throws Exception {
        FxTest.onFx(() -> {
            reducedMotion.set(true);
            CaseView2D view = view(true);
            StackPane root = show(view);
            assertFalse(view.isAnimating());
            reducedMotion.set(false);
            assertTrue(view.isAnimating());
            reducedMotion.set(true);
            assertFalse(view.isAnimating());
            root.getChildren().clear();
            return null;
        });
    }

    @Test
    void appStateDoesNotKeepOldViewsInMemory() throws Exception {
        WeakReference<CaseView2D> old = FxTest.onFx(() -> {
            CaseView2D view = view(true);
            StackPane root = show(view);
            state.setBuild(Builds.with("gpu-rtx-4090"));
            root.getChildren().clear();
            return new WeakReference<>(view);
        });
        for (int i = 0; i < 100 && old.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
            FxTest.onFx(() -> null);
        }
        assertNull(old.get());
    }

    @Test
    void labelsNeverCollideOrGetCutOff() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : Builds.all()) {
                state.setBuild(build);
                CaseView2D view = view(false);
                StackPane root = show(view);
                assertLabelsClear(view, build);
                root.getChildren().clear();
            }
            return null;
        });
    }

    private static void assertLabelsClear(CaseView2D view, Build build) {
        List<Label> labels = new ArrayList<>();
        for (Node node : view.lookupAll(".part-label")) {
            labels.add((Label) node);
        }
        assertEquals(8, labels.size());
        for (Label label : labels) {
            String what = "'" + label.getText() + "' in " + build;
            Bounds bounds = inView(view, label);
            assertTrue(label.getWidth() >= label.prefWidth(-1), "cut off: " + what);
            assertTrue(view.getLayoutBounds().contains(bounds), "outside the case: " + what);
            for (Label other : labels) {
                assertTrue(other == label || !bounds.intersects(inView(view, other)),
                        what + " touches " + other.getText());
            }
            for (Category category : Category.values()) {
                Button part = view.partButton(category);
                // The board is the backdrop for the parts mounted on it.
                if (category != Category.MOTHERBOARD && !isInside(label, part)) {
                    assertFalse(bounds.intersects(inView(view, part)), what + " touches " + category);
                }
            }
            for (Node fan : view.lookupAll(".gpu-fan")) {
                assertFalse(fan.isVisible() && bounds.intersects(inView(view, fan)), what + " touches a fan");
            }
        }
    }

    private static Bounds inView(CaseView2D view, Node node) {
        return view.sceneToLocal(node.localToScene(node.getLayoutBounds()));
    }

    private static boolean isInside(Node node, Node ancestor) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == ancestor) {
                return true;
            }
        }
        return false;
    }
}
