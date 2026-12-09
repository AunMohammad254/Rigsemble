package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.build.Advisor;
import com.rigsemble.build.Build;
import com.rigsemble.build.Compatibility;
import com.rigsemble.build.PurposeProfile;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuilderScreenTest {

    private static final Compatibility COMPATIBILITY = new Compatibility();

    private final AppState state = Builds.state();
    private final Navigator navigator = new Navigator();
    private StackPane root;

    @AfterEach
    void close() {
        state.close();
    }

    /** Runs a test on the JavaFX thread with the builder on show. */
    private void withBuilder(Callable<Void> test) throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            navigator.register(Screen.FINAL_BUILD, Region::new);
            root = new StackPane(navigator.view());
            Toast.install(root);
            Theme.apply(new Scene(root, 1280, 660));
            navigator.show(Screen.BUILDER);
            layOut();
            try {
                return test.call();
            } finally {
                clear();
            }
        });
    }

    @Test
    void theCentreColumnScrollsSidewaysOnlyWhenItMust() throws Exception {
        withBuilder(() -> {
            ScrollPane center = (ScrollPane) root.lookupAll(".scroll-pane").stream().skip(1).findFirst().orElseThrow();
            assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, center.getHbarPolicy());
            assertFalse(barShows(center, Orientation.HORIZONTAL), "no bar at 1280 wide");
            return null;
        });
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            StackPane narrow = new StackPane(navigator.view());
            Theme.apply(new Scene(narrow, 900, 660));
            navigator.show(Screen.BUILDER);
            for (int i = 0; i < 3; i++) {
                narrow.applyCss();
                narrow.layout();
            }
            ScrollPane center = (ScrollPane) narrow.lookupAll(".scroll-pane").stream().skip(1).findFirst().orElseThrow();
            assertTrue(barShows(center, Orientation.HORIZONTAL), "a bar when the column is too narrow");
            narrow.getChildren().clear();
            return null;
        });
    }

    @Test
    void theWholeCentreColumnFitsWithoutScrollingUpAndDown() throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            root = new StackPane(navigator.view());
            Scene scene = new Scene(root, 1280, 620);
            Theme.apply(scene);
            navigator.show(Screen.BUILDER);
            double smallest = 0;
            // 620 is what is left of the smallest window, 1280 x 720, under its title bar and the top bar.
            for (double height : new double[] {620, 700, 840, 1000}) {
                root.resize(1280, height);
                for (Category category : Category.values()) {
                    state.setActiveCategory(category);
                    settle(root);
                    ScrollPane center = centre(root);
                    String when = category + " at " + height;
                    assertFalse(barShows(center, Orientation.VERTICAL), when);
                    Bounds view = center.localToScene(center.getLayoutBounds());
                    Bounds pc = find(".fit-pc").localToScene(find(".fit-pc").getLayoutBounds());
                    Bounds options = find(".options-panel").localToScene(find(".options-panel").getLayoutBounds());
                    assertTrue(options.getMaxY() <= view.getMaxY(), when + ": options cut off");
                    assertTrue(pc.getMaxY() <= options.getMinY(), when + ": PC over the options");
                    Node picture = picture(root);
                    Bounds drawn = picture.localToScene(picture.getLayoutBounds());
                    assertTrue(drawn.getMinY() >= pc.getMinY() - 1 && drawn.getMaxY() <= pc.getMaxY() + 1, when + ": PC cut off");
                }
                double scale = scaleOf(picture(root));
                assertTrue(scale > smallest || height == 1000, "the PC grows with the window, at " + height);
                smallest = scale;
            }
            root.getChildren().clear();
            return null;
        });
    }

    /**
     * If the scroll bar changed how tall the side columns are, some heights would make it come and go forever, and the
     * text would lose its colour meanwhile.
     */
    @Test
    void theSideColumnsAreEquallyTallWithAndWithoutAScrollBar() throws Exception {
        FxTest.onFx(() -> {
            root = new StackPane(new BuilderScreen(state, navigator));
            Theme.apply(new Scene(root, 1520, 825));
            for (String cooler : List.of("cool-ak400", "cool-le720")) {
                state.setBuild(Builds.with(cooler));
                for (String content : List.of(".setup-panel", ".summary-content")) {
                    root.resize(1520, 1400);
                    settle(root);
                    Region column = (Region) find(content);
                    List<String> styles = List.copyOf(column.getStyleClass());
                    double width = column.getWidth();
                    double height = column.prefHeight(width);
                    for (double windowHeight = 500; windowHeight <= 900; windowHeight += 7) {
                        root.resize(1520, windowHeight);
                        settle(root);
                        String when = content + " with " + cooler + " at " + windowHeight;
                        assertEquals(styles, column.getStyleClass(), when);
                        assertEquals(width, column.getWidth(), 0.01, when);
                        assertEquals(height, column.prefHeight(width), 0.01, when);
                    }
                }
            }
            clear();
            return null;
        });
    }

    @Test
    void theSideColumnsDoNotMoveSideways() throws Exception {
        FxTest.onFx(() -> {
            root = new StackPane(new BuilderScreen(state, navigator));
            Theme.apply(new Scene(root, 1280, 500));
            settle(root);
            for (String content : List.of(".setup-panel", ".summary-content")) {
                Node node = find(content);
                while (!(node instanceof ScrollPane)) {
                    node = node.getParent();
                }
                ScrollPane pane = (ScrollPane) node;
                assertTrue(barShows(pane, Orientation.VERTICAL), content);
                assertFalse(barShows(pane, Orientation.HORIZONTAL), content);
                pane.setHvalue(1);
                assertEquals(0, pane.getHvalue(), content);
            }
            clear();
            return null;
        });
    }

    @Test
    void aVeryLowWindowStillScrollsInsteadOfShrinkingThePcTooFar() throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            root = new StackPane(navigator.view());
            Theme.apply(new Scene(root, 1280, 420));
            navigator.show(Screen.BUILDER);
            settle(root);
            assertTrue(barShows(centre(root), Orientation.VERTICAL));
            assertEquals(FitPc.MIN_SCALE, scaleOf(picture(root)), 0.01);
            root.getChildren().clear();
            return null;
        });
    }

    @Test
    void aSmallerCaseStillLooksSmaller() throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            root = new StackPane(navigator.view());
            Theme.apply(new Scene(root, 1280, 700));
            navigator.show(Screen.BUILDER);
            settle(root);
            double before = scaleOf(picture(root));
            state.setBuild(Builds.with("case-h5"));
            settle(root);
            assertEquals(before, scaleOf(picture(root)), 0.0001);
            root.getChildren().clear();
            return null;
        });
    }

    @Test
    void optionPricesAreNeverCutOff() throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            root = new StackPane(navigator.view());
            Theme.apply(new Scene(root, 1264, 620));
            navigator.show(Screen.BUILDER);
            state.setActiveCategory(Category.GPU);
            // Choosing the most expensive card gives the longest price differences.
            state.setBuild(Builds.with("gpu-rtx-4090"));
            for (double width : new double[] {1264, 1280, 1290, 1300, 1320, 1364}) {
                root.resize(width, 620);
                settle(root);
                for (String selector : List.of(".option-price", ".delta")) {
                    for (Node node : find(".options-panel").lookupAll(selector)) {
                        Label label = (Label) node;
                        assertTrue(label.getWidth() >= label.prefWidth(-1) - 0.5, label.getText() + " cut off at " + width);
                    }
                }
            }
            root.getChildren().clear();
            return null;
        });
    }

    private static void settle(StackPane pane) {
        for (int i = 0; i < 8; i++) {
            pane.applyCss();
            pane.layout();
        }
    }

    private static ScrollPane centre(StackPane pane) {
        return (ScrollPane) pane.lookupAll(".scroll-pane").stream().skip(1).findFirst().orElseThrow();
    }

    private static Node picture(StackPane pane) {
        return pane.lookupAll("*").stream().filter(CaseView2D.class::isInstance).findFirst().orElseThrow();
    }

    /** How large the PC is drawn, where 1 is the design's size. */
    private static double scaleOf(Node picture) {
        return picture.getLocalToSceneTransform().getMxx();
    }

    private static boolean barShows(ScrollPane pane, Orientation orientation) {
        return pane.lookupAll(".scroll-bar").stream().map(ScrollBar.class::cast)
                // Not the bars of a scroll pane inside this one.
                .anyMatch(bar -> bar.getParent() == pane && bar.getOrientation() == orientation && bar.isVisible());
    }

    /** Takes the screen out of the scene, which stops its animations. */
    private void clear() {
        root.getChildren().clear();
    }

    private void layOut() {
        root.applyCss();
        root.layout();
    }

    private Node find(String selector) {
        Node node = root.lookup(selector);
        assertNotNull(node, selector);
        return node;
    }

    private String text(String selector) {
        return ((Label) find(selector)).getText();
    }

    private void fire(String selector) {
        ((Button) find(selector)).fire();
        layOut();
    }

    private OptionCard option(String partId) {
        layOut();
        return root.lookupAll(".option-card").stream().map(OptionCard.class::cast)
                .filter(card -> card.part().id().equals(partId)).findFirst().orElseThrow();
    }

    private String badge(String partId) {
        return ((Label) option(partId).lookup(".badge")).getText();
    }

    private boolean hasWarningIcon(String partId) {
        return ((Label) option(partId).lookup(".badge")).getGraphic() != null;
    }

    private static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    }

    @Test
    void showsTheStarterBuild() throws Exception {
        withBuilder(() -> {
            assertEquals("Vanguard Pro", text("#build-name"));
            assertEquals("PKR 529,000", text("#build-total"));
            assertEquals("PKR 121,000 under budget", text("#budget-note"));
            assertEquals("All parts compatible", text("#compatibility-title"));
            assertEquals("135 fps, rough estimate", text("#fps"));
            assertTrue(option("gpu-rtx-4070s").isSelected());
            assertEquals("+ PKR 396,000", ((Label) option("gpu-rtx-4090").lookup(".delta")).getText());
            assertEquals("− PKR 27,000", ((Label) option("gpu-rx-7800xt").lookup(".delta")).getText());
            return null;
        });
    }

    @Test
    void choosingThe4090UpdatesTheSummary() throws Exception {
        withBuilder(() -> {
            option("gpu-rtx-4090").fire();
            layOut();
            assertEquals(Builds.with("gpu-rtx-4090"), state.getBuild());
            assertEquals("PKR 925,000", text("#build-total"));
            assertEquals("PKR 275,000 over budget", text("#budget-note"));
            assertEquals("1 compatibility issue", text("#compatibility-title"));
            assertEquals("Vanguard Ultra", text("#build-name"));
            assertEquals("Selected", ((Label) option("gpu-rtx-4090").lookup(".delta")).getText());
            return null;
        });
    }

    @Test
    void countsSeveralIssues() throws Exception {
        withBuilder(() -> {
            state.setBuild(Builds.with("cpu-14700k"));
            assertEquals("3 compatibility issues", text("#compatibility-title"));
            return null;
        });
    }

    @Test
    void autoBuildKeepsTheBuildWhenNothingFits() throws Exception {
        withBuilder(() -> {
            Build before = state.getBuild();
            state.setBudgetPkr(390_000);
            assertFalse(find("#auto-build-message").isVisible());
            fire("#auto-build");
            assertSame(before, state.getBuild());
            assertTrue(find("#auto-build-message").isVisible());
            assertEquals("No compatible build fits PKR 390,000. Try PKR 400,000 or more.",
                    text("#auto-build-message"));
            assertFalse(find(".toast").isVisible());

            state.setPurpose(PurposeProfile.EDITING);
            assertFalse(find("#auto-build-message").isVisible(), "old message stays after a purpose change");
            fire("#auto-build");
            assertTrue(find("#auto-build-message").isVisible());

            state.setBudgetPkr(400_000);
            assertFalse(find("#auto-build-message").isVisible(), "old message stays after a budget change");
            fire("#auto-build");
            assertEquals(399_000, state.getBuild().totalPkr());
            assertTrue(COMPATIBILITY.isCompatible(state.getBuild()));
            assertEquals("PKR 399,000", text("#build-total"));
            assertFalse(find("#auto-build-message").isVisible());
            assertTrue(find(".toast").isVisible());
            assertTrue(text(".toast-message").contains("PKR 399,000"));
            return null;
        });
    }

    @Test
    void reviewBuildOpensTheFinalBuildEvenWithConflicts() throws Exception {
        withBuilder(() -> {
            state.setBuild(Builds.with("cpu-14700k"));
            fire("#review-build");
            assertEquals(Screen.FINAL_BUILD, navigator.currentProperty().get());
            return null;
        });
    }

    @Test
    void sliderAndBudgetFollowEachOtherInWholeSteps() throws Exception {
        withBuilder(() -> {
            Slider slider = (Slider) find("#budget");
            assertEquals(150_000, slider.getMin());
            assertEquals(1_200_000, slider.getMax());
            assertEquals(650_000, slider.getValue());
            slider.setValue(503_900);
            assertEquals(500_000, state.getBudgetPkr());
            assertEquals("PKR 500,000", text("#budget-value"));
            state.setBudgetPkr(700_000);
            assertEquals(700_000, slider.getValue());
            press(slider, KeyCode.RIGHT);
            assertEquals(710_000, state.getBudgetPkr());
            return null;
        });
    }

    @Test
    void purposeRenamesTheBuildAndCannotBeSwitchedOff() throws Exception {
        withBuilder(() -> {
            ToggleButton editing = (ToggleButton) find("#purpose-editing");
            editing.fire();
            assertEquals(PurposeProfile.EDITING, state.getPurpose());
            assertEquals("Prism Pro", text("#build-name"));
            editing.fire();
            assertTrue(editing.isSelected());
            state.setPurpose(PurposeProfile.AI_ML);
            assertTrue(((ToggleButton) find("#purpose-ai_ml")).isSelected());
            return null;
        });
    }

    @Test
    void railRowsOpenTheirCategoryAndMarkConflicts() throws Exception {
        withBuilder(() -> {
            for (Category category : Category.values()) {
                fire("#rail-" + category.name().toLowerCase());
                assertEquals(category, state.getActiveCategory());
                assertEquals(category.label(), text("#options-category"));
                assertEquals(Builds.CATALOG.parts(category).size(), root.lookupAll(".option-card").size());
                assertTrue(option(state.getBuild().part(category).id()).isSelected());
            }
            state.setBuild(Builds.with("cpu-14700k", "psu-1000", "cool-ak620"));
            for (Category category : Category.values()) {
                boolean expected = category == Category.CPU || category == Category.MOTHERBOARD;
                Node row = find("#rail-" + category.name().toLowerCase());
                assertEquals(expected, row.lookup(".rail-warning").isVisible(), category.name());
                assertEquals(expected, row.getAccessibleHelp() != null, category.name());
            }
            return null;
        });
    }

    @Test
    void badgesSayWhetherAnOptionFits() throws Exception {
        withBuilder(() -> {
            assertEquals("220W", badge("gpu-rtx-4070s"));
            assertFalse(hasWarningIcon("gpu-rtx-4070s"));
            assertEquals("450W", badge("gpu-rtx-4090"));
            assertTrue(hasWarningIcon("gpu-rtx-4090"));
            assertTrue(option("gpu-rtx-4090").getAccessibleText().contains("PSU under-spec"));

            state.setActiveCategory(Category.CPU);
            assertEquals("Fits AM5", badge("cpu-7600"));
            assertEquals("Socket clash", badge("cpu-14700k"));
            state.setActiveCategory(Category.MOTHERBOARD);
            assertEquals("Fits AM5", badge("mb-b650"));
            assertEquals("Socket clash", badge("mb-z790"));

            state.setActiveCategory(Category.PSU);
            assertEquals("Compatible", badge("psu-750"));
            state.setBuild(Builds.with("gpu-rtx-4090"));
            assertEquals("Too weak", badge("psu-750"));
            assertEquals("Compatible", badge("psu-1000"));

            // The memory has nothing to do with the weak power supply.
            state.setActiveCategory(Category.MEMORY);
            assertEquals("Compatible", badge("ram-64"));

            // It fits the socket, but needs more power than the 750W unit gives.
            state.setBuild(Builds.with("mb-z790"));
            state.setActiveCategory(Category.CPU);
            assertEquals("Fits LGA1700", badge("cpu-14700k"));
            assertTrue(hasWarningIcon("cpu-14700k"));
            return null;
        });
    }

    @Test
    void badgesKnowTheNewChecks() throws Exception {
        withBuilder(() -> {
            state.setActiveCategory(Category.COOLER);
            assertEquals("Compatible", badge("cool-ak400"));
            assertEquals("Too weak", badge("cool-basic"));
            state.setActiveCategory(Category.MEMORY);
            assertEquals("Needs DDR4", badge("ram-32-d4"));
            state.setBuild(Builds.with("gpu-rtx-4090", "psu-1000"));
            state.setActiveCategory(Category.CASE);
            assertEquals("Too small", badge("case-compact"));
            return null;
        });
    }

    @Test
    void manyOptionsScrollInsideTheirPanel() throws Exception {
        withBuilder(() -> {
            state.setActiveCategory(Category.GPU);
            settle(root);
            double oneRow = ((Region) find(".options-panel")).getHeight();
            state.setActiveCategory(Category.COOLER);
            settle(root);
            assertEquals(oneRow, ((Region) find(".options-panel")).getHeight(), 1, "the PC keeps its size");
            ScrollPane options = (ScrollPane) find(".options-scroll");
            assertTrue(barShows(options, Orientation.VERTICAL));
            assertEquals(0, options.getVvalue());
            // The last cooler is in the second row. Choosing it by any means scrolls it into view.
            state.setBuild(Builds.with("cool-basic"));
            settle(root);
            assertTrue(options.getVvalue() > 0.8, "vvalue " + options.getVvalue());
            return null;
        });
    }

    @Test
    void theChosenOptionIsAlwaysWhollyVisible() throws Exception {
        for (double[] size : new double[][] {{1264, 620}, {1360, 840}}) {
            FxTest.onFx(() -> {
                for (Part part : Builds.CATALOG.all()) {
                    // A new screen each time, because sizes only settle after a few layouts.
                    root = new StackPane(new BuilderScreen(state, navigator));
                    Theme.apply(new Scene(root, size[0], size[1]));
                    state.setActiveCategory(part.category());
                    layOut();
                    option(part.id()).fire();
                    settle(root);
                    Node card = option(part.id());
                    Node view = find(".options-scroll");
                    Bounds shown = card.localToScene(card.getLayoutBounds());
                    Bounds area = view.localToScene(view.getLayoutBounds());
                    assertTrue(shown.getMinY() >= area.getMinY() - 1 && shown.getMaxY() <= area.getMaxY() + 1,
                            part + " at " + size[0] + ": " + shown + " in " + area);
                    clear();
                }
                return null;
            });
        }
    }

    @Test
    void noOptionThatWouldAddAConflictLooksFine() throws Exception {
        withBuilder(() -> {
            for (Build build : Builds.all()) {
                for (Part part : Builds.CATALOG.all()) {
                    long before = COMPATIBILITY.issues(build).size();
                    long after = COMPATIBILITY.issues(build.with(part)).size();
                    if (after > before) {
                        OptionBadge badge = OptionBadge.of(build, part, COMPATIBILITY);
                        assertTrue(badge.hasProblem(), build + " with " + part);
                        assertFalse(badge.text().equals("Compatible"), build + " with " + part);
                    }
                }
            }
            return null;
        });
    }

    private static boolean hasFocusRing(Node node) {
        return node.getPseudoClassStates().contains(PseudoClass.getPseudoClass("focus-visible"));
    }

    @Test
    void arrowKeysSwapThePartAndKeepTheFocus() throws Exception {
        withBuilder(() -> {
            OptionCard first = option("gpu-rtx-4070s");
            first.requestFocus();
            press(first, KeyCode.RIGHT);
            layOut();
            OptionCard second = option("gpu-rx-7800xt");
            assertEquals("gpu-rx-7800xt", state.getBuild().gpu().id());
            assertSame(second, root.getScene().getFocusOwner());
            assertTrue(hasFocusRing(second), "no focus ring after an arrow key");
            press(second, KeyCode.LEFT);
            assertSame(first, root.getScene().getFocusOwner());
            assertFalse(hasFocusRing(second));

            OptionCard third = option("gpu-rtx-4090");
            third.requestFocus();
            press(third, KeyCode.SPACE);
            layOut();
            assertEquals("gpu-rtx-4090", state.getBuild().gpu().id());
            assertSame(third, option("gpu-rtx-4090"));
            assertSame(third, root.getScene().getFocusOwner());
            return null;
        });
    }

    @Test
    void advisorOpensOneItemAtATime() throws Exception {
        withBuilder(() -> {
            assertEquals(List.of(0), openAdvice());
            assertEquals(new Advisor().advise(state.getBuild()).getFirst().text(), text("#advice-text-0"));
            fire("#advice-2");
            assertEquals(List.of(2), openAdvice());
            state.setBuild(Builds.with("psu-1000"));
            assertEquals(List.of(2), openAdvice());
            assertEquals("Power ready", ((Button) find("#advice-2")).getText());
            fire("#advice-2");
            assertEquals(List.of(), openAdvice());
            return null;
        });
    }

    private List<Integer> openAdvice() {
        return List.of(0, 1, 2).stream().filter(i -> find("#advice-text-" + i).isVisible()).toList();
    }

    @Test
    void quickChangesEndOnTheLastBuild() throws Exception {
        Build last = Builds.with("gpu-rx-7800xt", "psu-1000");
        CaseView2D view = FxTest.onFx(() -> {
            root = new StackPane(new BuilderScreen(state, navigator));
            Theme.apply(new Scene(root, 1280, 660));
            layOut();
            return (CaseView2D) find(".fit-pc").lookupAll("*").stream()
                    .filter(CaseView2D.class::isInstance).findFirst().orElseThrow();
        });
        try {
            for (Build build : List.of(Builds.with("gpu-rtx-4090", "case-h5"), Builds.with("cpu-14700k"), last)) {
                FxTest.onFx(() -> {
                    state.setBuild(build);
                    layOut();
                    assertTrue(view.isResizing());
                    return null;
                });
            }
            long deadline = System.nanoTime() + 10_000_000_000L;
            while (FxTest.onFx(view::isResizing) && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            FxTest.onFx(() -> {
                layOut();
                assertFalse(view.isResizing());
                assertEquals(last.pcCase().widthPx(), view.getWidth());
                assertEquals(last.gpu().lengthPx(), view.partButton(Category.GPU).getWidth());
                assertEquals(last.psu().widthPx(), view.partButton(Category.PSU).getWidth());
                assertTrue(view.partButton(Category.GPU).getAccessibleText().contains(last.gpu().name()));
                assertEquals(Money.format(last.totalPkr()), text("#build-total"));
                assertEquals("All parts compatible", text("#compatibility-title"));
                assertTrue(option(last.gpu().id()).isSelected());
                return null;
            });
        } finally {
            FxTest.onFx(() -> {
                clear();
                return null;
            });
        }
    }

    @Test
    void nothingIsCutOffAtTheSmallestSize() throws Exception {
        withBuilder(() -> {
            for (Category category : Category.values()) {
                for (Part part : Builds.CATALOG.parts(category)) {
                    state.setBuild(Builds.with("gpu-rtx-4090", "cpu-14700k", part.id()));
                    state.setActiveCategory(category);
                    // The scroll bars and the smaller card text settle in the second and third pass.
                    layOut();
                    layOut();
                    layOut();
                    for (Node node : root.lookupAll(".label")) {
                        if (node instanceof Label label && label.isVisible() && label.isManaged()) {
                            String what = category + ": " + label.getText();
                            if (label.isWrapText()) {
                                assertTrue(label.getHeight() >= label.prefHeight(label.getWidth()), what);
                            } else {
                                assertTrue(label.getWidth() >= label.prefWidth(-1), what);
                            }
                        }
                    }
                    for (Node card : root.lookupAll(".option-card")) {
                        OptionCard option = (OptionCard) card;
                        assertTrue(option.getHeight() >= option.prefHeight(option.getWidth()), category.name());
                    }
                }
            }
            return null;
        });
    }

    @Test
    void everyControlHasAName() throws Exception {
        withBuilder(() -> {
            assertNamed(root);
            return null;
        });
    }

    private static void assertNamed(Parent parent) {
        for (Node node : parent.getChildrenUnmodifiable()) {
            if (node.isFocusTraversable()) {
                String text = node instanceof javafx.scene.control.Labeled labeled ? labeled.getText() : null;
                assertTrue(node.getAccessibleText() != null || text != null && !text.isBlank(), node.toString());
            }
            if (node instanceof Parent child) {
                assertNamed(child);
            }
        }
    }

    @Test
    void stateDoesNotKeepAnOldScreen() throws Exception {
        WeakReference<Node> old = FxTest.onFx(() -> {
            BuilderScreen screen = new BuilderScreen(state, navigator);
            StackPane host = new StackPane(screen);
            Theme.apply(new Scene(host, 1280, 660));
            host.applyCss();
            host.layout();
            state.setBuild(Builds.with("gpu-rtx-4090"));
            host.getChildren().clear();
            return new WeakReference<>(screen);
        });
        for (int i = 0; i < 50 && old.get() != null; i++) {
            System.gc();
            FxTest.onFx(() -> null);
        }
        assertNull(old.get());
    }
}
