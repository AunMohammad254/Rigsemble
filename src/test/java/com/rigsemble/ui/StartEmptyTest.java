package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The builder from an empty case to a finished PC, and parts that are sold out. */
class StartEmptyTest {

    private final Inventory inventory = Inventory.of(Builds.CATALOG, 5);
    private final AppState state = new AppState(inventory);
    private final Navigator navigator = new Navigator();
    private StackPane root;

    @AfterEach
    void close() {
        state.close();
    }

    private void withBuilder(Callable<Void> test) throws Exception {
        FxTest.onFx(() -> {
            navigator.register(Screen.BUILDER, () -> new BuilderScreen(state, navigator));
            navigator.register(Screen.FINAL_BUILD, Region::new);
            root = new StackPane(navigator.view());
            Toast.install(root);
            Theme.apply(new Scene(root, 1280, 620));
            navigator.show(Screen.BUILDER);
            layOut();
            try {
                return test.call();
            } finally {
                root.getChildren().clear();
            }
        });
    }

    private void soldOut(String... partIds) {
        for (String id : partIds) {
            inventory.item(id).setQuantity(0);
        }
        state.refresh(inventory);
    }

    private void layOut() {
        for (int i = 0; i < 4; i++) {
            root.applyCss();
            root.layout();
        }
    }

    private Node find(String selector) {
        layOut();
        return root.lookup(selector);
    }

    private String text(String selector) {
        return ((Label) find(selector)).getText();
    }

    private Button button(String selector) {
        return (Button) find(selector);
    }

    private OptionCard option(String partId) {
        layOut();
        return root.lookupAll(".option-card").stream().map(OptionCard.class::cast)
                .filter(card -> card.part().id().equals(partId)).findFirst().orElseThrow();
    }

    private void press(KeyCode code) {
        Node target = root.getScene().getFocusOwner();
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
        layOut();
    }

    @Test
    void opensWithNothingChosen() throws Exception {
        withBuilder(() -> {
            assertEquals("Choose your first part", text("#build-name"));
            assertEquals("PKR 0", text("#build-total"));
            assertEquals("Processor", text("#options-category"));
            assertFalse(find("#fps").isVisible());
            assertFalse(find("#remove-part").isVisible());
            assertTrue(root.lookupAll(".scroll-bar").stream().filter(bar -> bar.getParent() == find(".scroll-pane"))
                    .noneMatch(Node::isVisible), "the list of parts fits without scrolling");
            assertTrue(button("#review-build").isDisabled());
            assertEquals("Still to choose: a processor, a cooler, a graphics card, a motherboard, memory,"
                    + " a storage drive, a power supply and a case.", text("#missing-parts"));
            assertEquals("Nothing to check yet", text("#compatibility-title"));
            assertEquals(0, root.lookupAll(".check-passed").size());
            assertEquals(6, root.lookupAll(".check-waiting").size());
            for (Category category : Category.values()) {
                assertTrue(FxWait.text(find("#rail-" + category.name().toLowerCase(Locale.ROOT))).contains("Not chosen"));
            }
            return null;
        });
    }

    @Test
    void choosingPartsOneByOneFinishesThePc() throws Exception {
        withBuilder(() -> {
            Build target = Build.starter(Builds.CATALOG);
            for (Category category : Category.values()) {
                assertEquals(category, state.getActiveCategory());
                assertTrue(button("#review-build").isDisabled(), category.name());
                OptionCard card = option(target.part(category).id());
                card.requestFocus();
                card.fire();
                assertTrue(state.getBuild().has(category));
                assertTrue(root.getScene().getFocusOwner() instanceof OptionCard, "focus stays in the options");
            }
            assertEquals(target, state.getBuild());
            assertEquals(Category.CASE, state.getActiveCategory(), "nothing is missing, so it stays here");
            assertFalse(button("#review-build").isDisabled());
            assertFalse(find("#missing-parts").isVisible());
            assertEquals("All parts compatible", text("#compatibility-title"));
            assertEquals("135 fps, rough estimate", text("#fps"));
            button("#review-build").fire();
            assertEquals(Screen.FINAL_BUILD, navigator.currentProperty().get());
            return null;
        });
    }

    @Test
    void checksWaitUntilTheirPartsAreChosen() throws Exception {
        withBuilder(() -> {
            state.setBuild(Build.empty().with(Builds.CATALOG.byId("cpu-7600")).with(Builds.CATALOG.byId("mb-b650")));
            assertEquals("No problems so far", text("#compatibility-title"));
            assertEquals(1, root.lookupAll(".check-passed").size());
            assertEquals(5, root.lookupAll(".check-waiting").size());
            state.setBuild(state.getBuild().with(Builds.CATALOG.byId("cpu-14700k")));
            assertEquals("1 compatibility issue", text("#compatibility-title"));
            return null;
        });
    }

    @Test
    void aFilledGapGoesOnToTheNextOne() {
        state.setBuild(Build.starter(Builds.CATALOG).without(Category.CPU).without(Category.MEMORY));
        state.choose(Builds.CATALOG.byId("ram-32"));
        assertEquals(Category.CPU, state.getActiveCategory(), "it starts again at the top");
        state.choose(Builds.CATALOG.byId("cpu-7600"));
        assertEquals(Category.CPU, state.getActiveCategory());
        state.choose(Builds.CATALOG.byId("psu-1000"));
        assertEquals(Category.PSU, state.getActiveCategory(), "a swap stays with the part");
    }

    @Test
    void removeTakesAPartOut() throws Exception {
        withBuilder(() -> {
            state.setBuild(Build.starter(Builds.CATALOG));
            state.setActiveCategory(Category.GPU);
            Button remove = button("#remove-part");
            assertEquals("Remove GeForce RTX 4070 Super", remove.getAccessibleText());
            remove.requestFocus();
            remove.fire();
            assertFalse(state.getBuild().has(Category.GPU));
            assertEquals(Category.GPU, state.getActiveCategory());
            assertFalse(find("#remove-part").isVisible());
            assertTrue(root.lookupAll(".option-card").stream().noneMatch(card -> ((OptionCard) card).isSelected()));
            assertTrue(root.getScene().getFocusOwner() instanceof OptionCard);
            assertEquals("Still to choose: a graphics card.", text("#missing-parts"));
            return null;
        });
    }

    @Test
    void startsFromASuggestedPcThatIsInStock() throws Exception {
        withBuilder(() -> {
            button("#suggested-pc").fire();
            assertEquals(Build.starter(Builds.CATALOG), state.getBuild());
            assertFalse(find("#suggested-pc").isVisible());

            soldOut("cpu-7800x3d", "gpu-rtx-4070s");
            state.startOver();
            assertTrue(find("#suggested-pc").isVisible());
            button("#suggested-pc").fire();
            assertTrue(new Compatibility().isCompatible(state.getBuild()));
            assertTrue(state.getBuild().parts().stream().allMatch(inventory::isAvailable));

            Builds.CATALOG.parts(Category.CASE).forEach(part -> soldOut(part.id()));
            state.startOver();
            button("#suggested-pc").fire();
            assertEquals(Build.empty(), state.getBuild());
            assertTrue(text(".toast-message").contains("in stock"));
            return null;
        });
    }

    @Test
    void soldOutOptionsCannotBeChosen() throws Exception {
        withBuilder(() -> {
            soldOut("gpu-rx-7800xt");
            state.setBuild(Build.starter(Builds.CATALOG));
            state.setActiveCategory(Category.GPU);
            OptionCard card = option("gpu-rx-7800xt");
            assertTrue(card.isDisabled());
            assertEquals("Out of stock", ((Label) card.lookup(".badge")).getText());
            assertTrue(card.getAccessibleText().contains("Out of stock"));
            card.fire();
            assertEquals("gpu-rtx-4070s", state.getBuild().gpu().id());
            // The arrow keys go past it.
            option("gpu-rtx-4070s").requestFocus();
            press(KeyCode.RIGHT);
            assertEquals("gpu-rtx-4090", state.getBuild().gpu().id());
            return null;
        });
    }

    @Test
    void autoBuildUsesOnlyPartsInStock() throws Exception {
        withBuilder(() -> {
            button("#auto-build").fire();
            String best = state.getBuild().gpu().id();
            soldOut(best);
            button("#auto-build").fire();
            assertTrue(state.getBuild().parts().stream().allMatch(inventory::isAvailable));

            Builds.CATALOG.parts(Category.PSU).forEach(part -> soldOut(part.id()));
            button("#auto-build").fire();
            assertEquals("There aren't enough parts in stock for a whole PC.", text("#auto-build-message"));
            return null;
        });
    }

    /** Choosing moves on to the next kind of part, so arrow keys alone must not choose the first one they reach. */
    @Test
    void arrowKeysLookAroundBeforeTheFirstChoice() throws Exception {
        withBuilder(() -> {
            OptionCard first = (OptionCard) find(".option-card");
            first.requestFocus();
            press(KeyCode.RIGHT);
            assertEquals(Build.empty(), state.getBuild());
            OptionCard second = (OptionCard) root.getScene().getFocusOwner();
            assertEquals(Builds.CATALOG.parts(Category.CPU).get(1), second.part());
            assertTrue(BuilderUi.showsRing(second));
            press(KeyCode.SPACE);
            assertEquals(second.part(), state.getBuild().cpu());
            assertEquals(Category.COOLER, state.getActiveCategory());
            assertTrue(BuilderUi.showsRing(root.getScene().getFocusOwner()), "the ring follows to the next options");
            return null;
        });
    }

    @Test
    void aKindWithoutPartsSaysSo() throws Exception {
        AppState empty = new AppState(Inventory.of(Builds.CATALOG.where(part -> part.category() != Category.CPU), 5));
        FxTest.onFx(() -> {
            root = new StackPane(new BuilderScreen(empty, navigator));
            Theme.apply(new Scene(root, 1280, 620));
            assertEquals("There is nothing to choose from right now.", text(".no-options"));
            root.getChildren().clear();
            empty.close();
            return null;
        });
    }

    @Test
    void refreshUpdatesTheBuild() {
        state.setBuild(Build.starter(Builds.CATALOG));
        inventory.item("gpu-rtx-4070s").setPrice(150_000);
        inventory.hide("cpu-7800x3d");
        state.refresh(inventory);
        assertEquals(150_000, state.getBuild().gpu().pricePkr());
        assertFalse(state.getBuild().has(Category.CPU), "customers can't see it any more");
        assertNull(state.catalog().find("cpu-7800x3d").orElse(null));
        assertSame(inventory, state.inventory());
    }

    private static boolean isShown(Node node) {
        return node == null || node.isVisible() && isShown(node.getParent());
    }

    /** Parts with the same id are equal, so a new price doesn't count as another build. */
    @Test
    void aNewPriceShowsAtOnce() throws Exception {
        withBuilder(() -> {
            state.setBuild(Build.starter(Builds.CATALOG));
            Inventory now = Inventory.of(Builds.CATALOG, 5);
            now.item("gpu-rtx-4070s").setPrice(200_000);
            state.refresh(now);
            assertEquals("PKR 540,000", text("#build-total"));
            assertTrue(FxWait.text(find("#rail-gpu")).contains("PKR 200,000"));
            return null;
        });
    }

    @Test
    void nothingIsCutOffWhileThePcIsUnfinished() throws Exception {
        withBuilder(() -> {
            soldOut("cpu-7800x3d", "gpu-rtx-4090", "cool-ak620");
            Build build = Build.empty();
            for (Category category : Category.values()) {
                state.setBuild(build);
                state.setActiveCategory(category);
                layOut();
                for (Node node : root.lookupAll(".label")) {
                    if (node instanceof Label label && isShown(label)) {
                        String what = category + ": " + label.getText();
                        if (label.isWrapText()) {
                            assertTrue(label.getHeight() >= label.prefHeight(label.getWidth()), what);
                        } else {
                            assertTrue(label.getWidth() >= label.prefWidth(-1), what);
                        }
                    }
                }
                build = build.with(Build.starter(Builds.CATALOG).part(category));
            }
            return null;
        });
    }
}
