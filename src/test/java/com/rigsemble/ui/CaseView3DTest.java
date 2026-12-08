package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import com.rigsemble.ui.CaseLayout.Box;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Shape3D;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaseView3DTest {

    private static final double EPSILON = 0.01;

    /** Every GPU, power supply and case option, with the starter build's other parts. */
    private static List<Build> options() {
        List<Build> builds = new ArrayList<>();
        for (var gpu : Builds.CATALOG.parts(Category.GPU)) {
            for (var psu : Builds.CATALOG.parts(Category.PSU)) {
                for (var pcCase : Builds.CATALOG.parts(Category.CASE)) {
                    builds.add(Builds.with(gpu.id(), psu.id(), pcCase.id()));
                }
            }
        }
        return builds;
    }

    private static CaseView3D view(Build build) {
        CaseView3D view = new CaseView3D(build);
        StackPane root = new StackPane(view);
        Theme.apply(new Scene(root, 900, 700));
        root.applyCss();
        root.layout();
        return view;
    }

    @Test
    void everyCategoryHasANode() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            for (Category category : Category.values()) {
                assertNotNull(view.partNode(category), category.name());
            }
            return null;
        });
    }

    @Test
    void gpuPsuAndCaseWidthsMatchTheLayout() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : options()) {
                CaseView3D view = view(build);
                CaseLayout layout = CaseLayout.of(build);
                String name = build.gpu().id() + " " + build.psu().id() + " " + build.pcCase().id();
                assertEquals(layout.box(Category.GPU).w(), view.partNode(Category.GPU).getBoundsInLocal().getWidth(), EPSILON, name);
                assertEquals(layout.box(Category.GPU).h(), view.partNode(Category.GPU).getBoundsInLocal().getHeight(), EPSILON, name);
                assertEquals(layout.box(Category.PSU).w(), view.partNode(Category.PSU).getBoundsInLocal().getWidth(), EPSILON, name);
                assertEquals(layout.width(), view.partNode(Category.CASE).getBoundsInLocal().getWidth(), EPSILON, name);
                assertEquals(layout.height(), view.partNode(Category.CASE).getBoundsInLocal().getHeight(), EPSILON, name);
            }
            return null;
        });
    }

    @Test
    void partsSitAtTheLayoutPositionsAndTheDepthsOfTheBrief() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : options()) {
                CaseView3D view = view(build);
                CaseLayout layout = CaseLayout.of(build);
                double[] depths = {6, 50, 70, 8, 30, 4, 140};
                Category[] categories = {Category.MOTHERBOARD, Category.GPU, Category.COOLER, Category.CPU, Category.MEMORY,
                        Category.STORAGE, Category.PSU};
                for (int i = 0; i < categories.length; i++) {
                    Bounds bounds = view.partNode(categories[i]).getBoundsInLocal();
                    Box box = layout.box(categories[i]);
                    String name = categories[i] + " in " + build.pcCase().id();
                    assertEquals(depths[i], bounds.getDepth(), EPSILON, name);
                    assertEquals(box.x(), bounds.getMinX(), EPSILON, name);
                    assertEquals(box.y(), bounds.getMinY(), EPSILON, name);
                    assertEquals(box.h(), bounds.getHeight(), EPSILON, name);
                }
                assertEquals(220, view.partNode(Category.CASE).getBoundsInLocal().getDepth(), EPSILON);
                Bounds fans = view.frontFans().getBoundsInLocal();
                assertEquals(25, fans.getDepth(), EPSILON);
                Box intake = layout.intake();
                assertTrue(fans.getMinX() >= intake.x() - EPSILON && fans.getMaxX() <= intake.x() + intake.w() + EPSILON);
                assertTrue(fans.getMinY() >= intake.y() - EPSILON && fans.getMaxY() <= intake.y() + intake.h() + EPSILON);
            }
            return null;
        });
    }

    @Test
    void theBoardIsAtTheBackAndOtherPartsStandInFrontOfIt() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            double board = view.partNode(Category.MOTHERBOARD).getBoundsInLocal().getMinZ();
            for (Category category : List.of(Category.CPU, Category.MEMORY, Category.STORAGE, Category.GPU)) {
                assertTrue(view.partNode(category).getBoundsInLocal().getMaxZ() <= board + EPSILON, category.name());
            }
            return null;
        });
    }

    @Test
    void partsDoNotIntersect() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : options()) {
                CaseView3D view = view(build);
                List<Node> parts = new ArrayList<>();
                for (Category category : Category.values()) {
                    if (category != Category.CASE) {
                        parts.add(view.partNode(category));
                    }
                }
                parts.add(view.frontFans());
                for (int a = 0; a < parts.size(); a++) {
                    for (int b = a + 1; b < parts.size(); b++) {
                        assertFalse(overlap(parts.get(a).getBoundsInLocal(), parts.get(b).getBoundsInLocal()),
                                a + " and " + b + " in " + build.pcCase().id() + " with " + build.gpu().id());
                    }
                }
            }
            return null;
        });
    }

    @Test
    void partsStayInsideTheCase() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : options()) {
                CaseView3D view = view(build);
                Bounds inside = view.partNode(Category.CASE).getBoundsInLocal();
                for (Category category : Category.values()) {
                    if (category != Category.CASE) {
                        Bounds b = view.partNode(category).getBoundsInLocal();
                        assertTrue(inside.contains(b.getMinX(), b.getMinY(), b.getMinZ())
                                && inside.contains(b.getMaxX(), b.getMaxY(), b.getMaxZ()), category + " in " + build.pcCase().id());
                    }
                }
            }
            return null;
        });
    }

    private static boolean overlap(Bounds a, Bounds b) {
        return a.getMaxX() > b.getMinX() + EPSILON && b.getMaxX() > a.getMinX() + EPSILON
                && a.getMaxY() > b.getMinY() + EPSILON && b.getMaxY() > a.getMinY() + EPSILON
                && a.getMaxZ() > b.getMinZ() + EPSILON && b.getMaxZ() > a.getMinZ() + EPSILON;
    }

    @Test
    void resetViewRestoresTheStartingAngleAndZoom() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            double yaw = view.yaw();
            double pitch = view.pitch();
            assertEquals(1, view.zoom());
            view.rotateBy(70, -33);
            view.zoomBy(1.7);
            assertNotEquals(yaw, view.yaw());
            assertNotEquals(pitch, view.pitch());
            assertNotEquals(1, view.zoom());
            view.resetView();
            assertEquals(yaw, view.yaw());
            assertEquals(pitch, view.pitch());
            assertEquals(1, view.zoom());
            return null;
        });
    }

    @Test
    void tiltIsLimitedToSixtyDegreesAndZoomToTheRange() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            view.rotateBy(0, 500);
            assertEquals(60, view.pitch());
            view.rotateBy(0, -500);
            assertEquals(-60, view.pitch());
            view.zoomBy(100);
            assertEquals(2, view.zoom());
            view.zoomBy(0.001);
            assertEquals(0.6, view.zoom());
            return null;
        });
    }

    @Test
    void keysRotateZoomAndReset() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            double yaw = view.yaw();
            double pitch = view.pitch();
            press(view, KeyCode.LEFT);
            assertNotEquals(yaw, view.yaw());
            press(view, KeyCode.UP);
            assertNotEquals(pitch, view.pitch());
            press(view, KeyCode.PLUS);
            assertTrue(view.zoom() > 1);
            press(view, KeyCode.MINUS);
            press(view, KeyCode.MINUS);
            assertTrue(view.zoom() < 1);
            press(view, KeyCode.DIGIT0);
            assertEquals(yaw, view.yaw());
            assertEquals(pitch, view.pitch());
            assertEquals(1, view.zoom());
            return null;
        });
    }

    private static void press(Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    @Test
    void conflictingPartsAreTintedWithTheConflictColour() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D fine = view(Builds.with("gpu-rtx-4070s", "psu-1000"));
            // The 4090 needs more than the 750W unit, and the Intel CPU does not fit the AM5 board.
            CaseView3D conflicting = view(Builds.with("gpu-rtx-4090", "psu-750", "cpu-14700k"));
            for (Category category : List.of(Category.PSU, Category.CPU, Category.MOTHERBOARD)) {
                assertNotEquals(firstColour(fine.partNode(category)), firstColour(conflicting.partNode(category)), category.name());
                assertTrue(redness(firstColour(conflicting.partNode(category))) > redness(firstColour(fine.partNode(category))),
                        category.name());
            }
            assertEquals(firstColour(fine.partNode(Category.MEMORY)), firstColour(conflicting.partNode(Category.MEMORY)));
            assertEquals(firstColour(fine.partNode(Category.GPU)), firstColour(conflicting.partNode(Category.GPU)));
            return null;
        });
    }

    private static double redness(Color c) {
        return c.getRed() - c.getBlue();
    }

    private static Color firstColour(Node node) {
        if (node instanceof Shape3D shape && shape.getMaterial() instanceof PhongMaterial material) {
            return material.getDiffuseColor();
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Color found = firstColour(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    void transparentWallsAreDrawnLastAndFarthestFirstAtEveryAngle() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            for (double pitch : new double[] {-60, -20, 0, 20, 60}) {
                for (double yaw = -180; yaw <= 180; yaw += 15) {
                    view.rotateBy(yaw - view.yaw(), pitch - view.pitch());
                    List<Node> order = view.wallsInDrawingOrder();
                    assertFalse(order.isEmpty());
                    double last = Double.POSITIVE_INFINITY;
                    for (Node wall : order) {
                        // A larger z is farther from the camera.
                        double depth = wall.getLocalToSceneTransform().transform(0, 0, 0).getZ();
                        assertTrue(depth <= last + EPSILON, "yaw " + yaw + " pitch " + pitch);
                        last = depth;
                    }
                    // Everything solid comes before the first wall.
                    List<Node> all = view.partNode(Category.CASE) instanceof Parent p ? p.getChildrenUnmodifiable() : List.of();
                    assertEquals(order, all.subList(all.size() - order.size(), all.size()));
                }
            }
            return null;
        });
    }

    @Test
    void theSnapshotShowsTheDrawingAtBothTiltLimits() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with("gpu-rtx-4090"));
            Scene scene = view.getScene();
            for (double pitch : new double[] {60, -60}) {
                view.rotateBy(0, pitch - view.pitch());
                ((Parent) scene.getRoot()).layout();
                WritableImage image = scene.snapshot(null);
                int lit = 0;
                for (int x = 0; x < image.getWidth(); x += 3) {
                    for (int y = 0; y < image.getHeight(); y += 3) {
                        Color c = image.getPixelReader().getColor(x, y);
                        if (c.getBrightness() > 0.15) {
                            lit++;
                        }
                    }
                }
                assertTrue(lit > 500, "pixels lit at tilt " + pitch + ": " + lit);
            }
            return null;
        });
    }

    @Test
    void theToolkitSupports3D() throws Exception {
        assertTrue(FxTest.onFx(CaseView3D::isSupported));
    }
    // What the shapes are made of

    private static int count(Node node, String id) {
        int found = id.equals(node.getId()) ? 1 : 0;
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                found += count(child, id);
            }
        }
        return found;
    }

    @Test
    void theGraphicsCardHasTheFansOfItsModel() throws Exception {
        FxTest.onFx(() -> {
            for (var gpu : Builds.CATALOG.parts(Category.GPU)) {
                CaseView3D view = view(Builds.with(gpu.id()));
                assertEquals(((com.rigsemble.catalog.Gpu) gpu).fans(), count(view.partNode(Category.GPU), "fan"), gpu.id());
            }
            assertEquals(3, count(view(Builds.with("gpu-rtx-4090")).partNode(Category.GPU), "fan"));
            assertEquals(2, count(view(Builds.with("gpu-rtx-4070s")).partNode(Category.GPU), "fan"));
            return null;
        });
    }

    @Test
    void thereAreThreeFrontFansEachWithARingAndBlades() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            assertEquals(3, count(view.frontFans(), "fan"));
            assertEquals(3 * PcShapes.RING_SEGMENTS, count(view.frontFans(), "ring"));
            assertEquals(3 * 7, count(view.frontFans(), "blade"));
            return null;
        });
    }

    @Test
    void memoryHasTwoFilledAndTwoEmptySlots() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : options()) {
                CaseView3D view = view(build);
                assertEquals(2, count(view.partNode(Category.MEMORY), "stick"));
                assertEquals(2, count(view.partNode(Category.MEMORY), "empty-slot"));
            }
            return null;
        });
    }

    @Test
    void theCoolerIsRoundWithBlades() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            Node cooler = view.partNode(Category.COOLER);
            assertEquals(7, count(cooler, "blade"));
            assertEquals(1, count(cooler, "fan"));
            Bounds bounds = cooler.getBoundsInLocal();
            assertEquals(bounds.getWidth(), bounds.getHeight(), EPSILON);
            assertEquals(82, bounds.getWidth(), EPSILON);
            return null;
        });
    }

    @Test
    void partsStayInsideTheInnerWalls() throws Exception {
        FxTest.onFx(() -> {
            for (Build build : options()) {
                CaseView3D view = view(build);
                CaseLayout layout = CaseLayout.of(build);
                double wall = CaseView3D.WALL;
                List<Node> parts = new ArrayList<>(List.of(view.frontFans()));
                for (Category category : Category.values()) {
                    if (category != Category.CASE) {
                        parts.add(view.partNode(category));
                    }
                }
                for (Node part : parts) {
                    Bounds b = part.getBoundsInLocal();
                    String name = part + " in " + build.pcCase().id();
                    assertTrue(b.getMinX() >= wall - EPSILON && b.getMaxX() <= layout.width() - wall + EPSILON, name);
                    assertTrue(b.getMinY() >= wall - EPSILON && b.getMaxY() <= layout.height() - wall + EPSILON, name);
                    assertTrue(b.getMinZ() >= wall - EPSILON && b.getMaxZ() <= CaseView3D.BACK_Z + EPSILON, name);
                }
            }
            return null;
        });
    }

    @Test
    void theViewStartsAboveAndInFrontOfThePc() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            // A positive tilt brings the top of the case towards the camera.
            assertTrue(view.pitch() > 0 && view.pitch() < 40);
            double top = view.partNode(Category.CASE).localToScene(0, 0, 110).getZ();
            double bottom = view.partNode(Category.CASE).localToScene(0, 460, 110).getZ();
            assertTrue(top < bottom, "the top is nearer to the camera than the bottom");
            return null;
        });
    }

    @Test
    void thePcFillsAboutEightyPercentOfTheAreaAndIsCentred() throws Exception {
        FxTest.onFx(() -> {
            double[][] sizes = {{912, 720}, {832, 540}};
            for (String caseId : new String[] {"case-o11", "case-h5"}) {
                for (double[] size : sizes) {
                    CaseView3D view = new CaseView3D(Builds.with("gpu-rtx-4090", "psu-1000", caseId));
                    StackPane root = new StackPane(view);
                    Scene scene = new Scene(root, size[0], size[1]);
                    Theme.apply(scene);
                    root.applyCss();
                    root.layout();
                    WritableImage image = scene.snapshot(null);
                    int minX = Integer.MAX_VALUE;
                    int maxX = -1;
                    int minY = Integer.MAX_VALUE;
                    int maxY = -1;
                    for (int x = 8; x < image.getWidth() - 8; x++) {
                        for (int y = 8; y < image.getHeight() - 8; y++) {
                            if (image.getPixelReader().getColor(x, y).getBrightness() > 0.4) {
                                minX = Math.min(minX, x);
                                maxX = Math.max(maxX, x);
                                minY = Math.min(minY, y);
                                maxY = Math.max(maxY, y);
                            }
                        }
                    }
                    double widthShare = (maxX - minX) / size[0];
                    double heightShare = (maxY - minY) / size[1];
                    String name = caseId + " " + size[0] + "x" + size[1] + ": " + widthShare + ", " + heightShare;
                    double larger = Math.max(widthShare, heightShare);
                    assertTrue(larger > 0.72 && larger < 0.88, name);
                    assertEquals(0.5, (minX + maxX) / 2.0 / size[0], 0.04, name);
                    assertEquals(0.5, (minY + maxY) / 2.0 / size[1], 0.04, name);
                }
            }
            return null;
        });
    }

    @Test
    void moreKeysZoomAndReset() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = view(Builds.with());
            press(view, KeyCode.EQUALS);
            assertTrue(view.zoom() > 1);
            view.resetView();
            press(view, KeyCode.ADD);
            assertTrue(view.zoom() > 1);
            press(view, KeyCode.SUBTRACT);
            press(view, KeyCode.SUBTRACT);
            assertTrue(view.zoom() < 1);
            view.rotateBy(50, 20);
            press(view, KeyCode.NUMPAD0);
            assertEquals(CaseView3D.START_YAW, view.yaw());
            assertEquals(CaseView3D.START_PITCH, view.pitch());
            assertEquals(1, view.zoom());
            return null;
        });
    }

    @Test
    void tabLeavesTheView() throws Exception {
        FxTest.onFx(() -> {
            CaseView3D view = new CaseView3D(Builds.with());
            javafx.scene.control.Button next = new javafx.scene.control.Button("Next");
            javafx.scene.layout.HBox root = new javafx.scene.layout.HBox(view, next);
            Scene scene = new Scene(root, 800, 600);
            // Hiding the last window would otherwise shut the toolkit down for the other tests.
            javafx.application.Platform.setImplicitExit(false);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(scene);
            stage.show();
            view.requestFocus();
            assertSame(view, scene.getFocusOwner());
            KeyEvent tab = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false);
            view.fireEvent(tab);
            assertFalse(tab.isConsumed());
            assertSame(next, scene.getFocusOwner());
            stage.hide();
            return null;
        });
    }
}
