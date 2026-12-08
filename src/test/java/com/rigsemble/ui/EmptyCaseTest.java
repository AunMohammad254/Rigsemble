package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.ui.CaseLayout.Box;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The PC pictures while parts are still missing, and the two kinds of cooler. */
class EmptyCaseTest {

    private final AppState state = new AppState(Builds.CATALOG);

    @AfterEach
    void close() {
        state.close();
    }

    private CaseView2D show(Build build, boolean reducedMotion) {
        state.setBuild(build);
        CaseView2D view = new CaseView2D(state, true, new SimpleBooleanProperty(reducedMotion));
        StackPane root = new StackPane(view);
        Theme.apply(new Scene(root, 800, 600));
        root.applyCss();
        root.layout();
        return view;
    }

    private static void clear(Node view) {
        ((StackPane) view.getParent()).getChildren().clear();
    }

    private static double art(CaseView2D view, Category category) {
        return view.partButton(category).lookup(".part-art").getOpacity();
    }

    @Test
    void anEmptyCaseShowsOutlinesThatCanBeClicked() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = show(Build.empty(), true);
            assertEquals(600, view.getWidth());
            assertEquals(460, view.getHeight());
            for (Category category : Category.values()) {
                assertTrue(view.partButton(category).getStyleClass().contains("empty"), category.name());
                assertEquals(0, art(view, category), category.name());
                assertEquals(category.label() + ": not chosen, choose one", view.partButton(category).getAccessibleText());
                view.partButton(category).fire();
                assertEquals(category, state.getActiveCategory());
            }
            clear(view);
            return null;
        });
    }

    @Test
    void onlyWhatIsChosenLooksSolid() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = show(Build.empty(), true);
            for (Category category : Category.values()) {
                assertTrue(isDashed(view, category), category.name());
                assertTrue(view.partButton(category).getBackground().getFills().stream()
                        .allMatch(fill -> Color.TRANSPARENT.equals(fill.getFill())), category + " looks filled");
            }
            assertTrue(view.lookupAll(".intake-fan").stream().noneMatch(Node::isVisible), "the fans belong to the case");
            assertNull(new CaseView3D(Build.empty()).frontFans());
            clear(view);

            CaseView2D full = show(Builds.with(), true);
            for (Category category : Category.values()) {
                assertFalse(isDashed(full, category), category.name());
            }
            assertTrue(full.lookupAll(".intake-fan").stream().allMatch(Node::isVisible));
            clear(full);
            return null;
        });
    }

    private static boolean isDashed(CaseView2D view, Category category) {
        return view.partButton(category).getBorder().getStrokes().stream()
                .anyMatch(stroke -> !stroke.getTopStyle().getDashArray().isEmpty());
    }

    @Test
    void aChosenPartFadesIn() throws Exception {
        CaseView2D view = FxTest.onFx(() -> {
            CaseView2D v = show(Build.empty(), false);
            state.setBuild(Build.empty().with(Builds.CATALOG.byId("cpu-7600")));
            assertFalse(v.partButton(Category.CPU).getStyleClass().contains("empty"));
            assertTrue(art(v, Category.CPU) < 1, "it starts to fade in");
            assertTrue(v.partButton(Category.GPU).getStyleClass().contains("empty"));
            return v;
        });
        FxWait.untilTrue(() -> art(view, Category.CPU) == 1);
        FxTest.onFx(() -> {
            clear(view);
            return null;
        });
    }

    @Test
    void withReducedMotionItAppearsAtOnce() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D view = show(Build.empty(), true);
            state.setBuild(Build.empty().with(Builds.CATALOG.byId("cpu-7600")));
            assertEquals(1, art(view, Category.CPU));
            state.setBuild(Build.empty());
            assertEquals(0, art(view, Category.CPU));
            clear(view);
            return null;
        });
    }

    @Test
    void everySinglePartFitsInTheCase() {
        List<Build> builds = new ArrayList<>(List.of(Build.empty()));
        for (Part part : Builds.CATALOG.all()) {
            builds.add(Build.empty().with(part));
        }
        for (Build build : builds) {
            CaseLayout layout = CaseLayout.of(build);
            for (Category category : Category.values()) {
                Box box = layout.box(category);
                assertTrue(box.x() >= 0 && box.y() >= 0 && box.x() + box.w() <= layout.width()
                        && box.y() + box.h() <= layout.height(), category + " in " + build);
            }
        }
    }

    @Test
    void aRadiatorIsAsLongAsItsCooler() {
        double air = CaseLayout.of(Builds.with("cool-ak400")).radiator().h();
        double small = CaseLayout.of(Builds.with("cool-le520")).radiator().h();
        double large = CaseLayout.of(Builds.with("cool-le720")).radiator().h();
        assertEquals(0, air);
        assertEquals(1.5, large / small, 0.001);
        for (Build build : Builds.all()) {
            CaseLayout layout = CaseLayout.of(build.with(Builds.CATALOG.byId("cool-le720")));
            Box radiator = layout.radiator();
            Box front = layout.intake();
            double fanLeft = front.x() + front.w() / 2 - CaseLayout.FRONT_FAN_RADIUS * front.w();
            assertTrue(radiator.x() >= front.x() && radiator.x() + radiator.w() <= fanLeft, "fans touch it in " + build);
            assertTrue(radiator.y() + radiator.h() <= front.y() + front.h());
        }
    }

    @Test
    void airAndLiquidCoolersLookDifferentIn2D() throws Exception {
        FxTest.onFx(() -> {
            CaseView2D air = show(Builds.with("cool-ak400"), true);
            assertTrue(air.lookup(".cooler-fan").isVisible());
            assertFalse(air.lookup(".pump").isVisible());
            assertFalse(air.lookup(".radiator").isVisible());
            clear(air);
            CaseView2D liquid = show(Builds.with("cool-le720"), true);
            assertFalse(liquid.lookup(".cooler-fan").isVisible());
            assertTrue(liquid.lookup(".pump").isVisible());
            assertTrue(liquid.lookup(".radiator").isVisible());
            clear(liquid);
            return null;
        });
    }

    @Test
    void the3DViewShowsOnlyWhatIsChosen() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = new CaseView3D(Build.empty().with(Builds.CATALOG.byId("gpu-rtx-4090")));
            assertNotNull(view.partNode(Category.GPU));
            assertNull(view.partNode(Category.CPU));
            assertNotNull(view.partNode(Category.CASE), "the outline of the case is always there");
            return null;
        });
    }

    @Test
    void airAndLiquidCoolersLookDifferentIn3D() throws Exception {
        FxTest.onFx(() -> {
            assertNull(new CaseView3D(Builds.with("cool-ak400")).lookupPart(Category.COOLER, "radiator"));
            Node small = new CaseView3D(Builds.with("cool-le520")).lookupPart(Category.COOLER, "radiator");
            Node large = new CaseView3D(Builds.with("cool-le720")).lookupPart(Category.COOLER, "radiator");
            assertEquals(1.5, large.getBoundsInLocal().getHeight() / small.getBoundsInLocal().getHeight(), 0.001);
            return null;
        });
    }
}
