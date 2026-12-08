package com.rigsemble.ui;

import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchPaletteTest {

    private final AppState state = Builds.state();
    private Scene scene;
    private SearchPalette palette;

    @AfterEach
    void close() {
        state.close();
    }

    private static List<String> ids(String query) {
        return SearchPalette.search(Builds.CATALOG, query).stream().map(Part::id).toList();
    }

    /** Runs a test on the JavaFX thread with the whole app on show. */
    private void withApp(Callable<Void> test) throws Exception {
        FxTest.onFx(() -> {
            scene = RigsembleApp.createScene(state);
            layOut();
            palette = (SearchPalette) scene.getRoot().lookup(".search-palette");
            assertFalse(palette.isVisible());
            try {
                return test.call();
            } finally {
                // Takes the app out of the scene, which stops its animations.
                ((Pane) scene.getRoot()).getChildren().clear();
            }
        });
    }

    private void layOut() {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private void open() {
        scene.getAccelerators().get(new KeyCodeCombination(KeyCode.K, KeyCombination.CONTROL_DOWN)).run();
        layOut();
        assertTrue(palette.isVisible());
    }

    private TextField field() {
        return (TextField) palette.lookup(".text-field");
    }

    private void type(String text) {
        field().setText(text);
        layOut();
    }

    /** Presses a key wherever the focus is. */
    private void press(KeyCode code) {
        Event.fireEvent(scene.getFocusOwner(),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        layOut();
    }

    private List<Button> results() {
        return palette.lookupAll(".search-result").stream().map(Button.class::cast).toList();
    }

    private int highlighted() {
        List<Button> results = results();
        List<Integer> found = java.util.stream.IntStream.range(0, results.size())
                .filter(i -> results.get(i).getStyleClass().contains("highlighted")).boxed().toList();
        assertEquals(1, found.size());
        return found.getFirst();
    }

    @Test
    void searchesNameCategoryAndSpec() {
        assertEquals(List.of("gpu-rtx-4070s", "gpu-rtx-4090"), ids("rtx"));
        assertEquals(List.of("gpu-rtx-4070s", "gpu-rtx-4090"), ids("  RTX "));
        assertEquals(List.of("psu-750", "psu-1000"), ids("power"));
        assertEquals(List.of("case-o11"), ids("3-side glass"));
        assertEquals(List.of(), ids("zzz"));
    }

    @Test
    void showsTheFirstEightPartsWithoutText() {
        List<Part> firstEight = Builds.CATALOG.all().subList(0, 8);
        assertEquals(firstEight, SearchPalette.search(Builds.CATALOG, ""));
        assertEquals(firstEight, SearchPalette.search(Builds.CATALOG, "   "));
        assertEquals(8, ids("a").size());
    }

    @Test
    void neverFindsLaptopsOrOtherProducts() {
        for (String query : List.of("laptop", "Zephyrus", "monitor", "keychron", "mouse")) {
            assertEquals(List.of(), ids(query), query);
        }
    }

    @Test
    void choosingAPartSelectsItAndClosesThePalette() throws Exception {
        withApp(() -> {
            open();
            type("1000x");
            assertEquals(1, results().size());
            results().getFirst().fire();
            assertEquals("psu-1000", state.getBuild().psu().id());
            assertEquals(Category.PSU, state.getActiveCategory());
            assertFalse(palette.isVisible());
            assertEquals("Corsair RM1000x added to build",
                    ((Label) scene.getRoot().lookup(".toast-message")).getText());
            return null;
        });
    }

    @Test
    void arrowKeysAndEnterChoose() throws Exception {
        withApp(() -> {
            open();
            assertSame(field(), scene.getFocusOwner());
            type("rtx");
            assertEquals(0, highlighted());
            press(KeyCode.DOWN);
            assertEquals(1, highlighted());
            press(KeyCode.DOWN);
            assertEquals(0, highlighted());
            press(KeyCode.UP);
            assertEquals(1, highlighted());
            press(KeyCode.TAB);
            assertSame(field(), scene.getFocusOwner());
            press(KeyCode.ENTER);
            assertEquals("gpu-rtx-4090", state.getBuild().gpu().id());
            assertFalse(palette.isVisible());
            return null;
        });
    }

    @Test
    void escapeClosesWithoutAChangeAndReturnsTheFocus() throws Exception {
        withApp(() -> {
            Node before = scene.getRoot().lookup("#review-build");
            before.requestFocus();
            var build = state.getBuild();
            open();
            type("rtx");
            press(KeyCode.ESCAPE);
            assertFalse(palette.isVisible());
            assertSame(build, state.getBuild());
            assertSame(before, scene.getFocusOwner());

            open();
            assertEquals("", field().getText());
            assertEquals(8, results().size());
            return null;
        });
    }

    @Test
    void focusGoesToTheSearchButtonWhenTheOldOwnerIsGone() throws Exception {
        withApp(() -> {
            scene.getRoot().lookup(".option-card").requestFocus();
            open();
            type("1000x");
            press(KeyCode.ENTER);
            assertSame(scene.getRoot().lookup("#open-search"), scene.getFocusOwner());
            return null;
        });
    }

    @Test
    void noResultsShowsAMessageAndEnterDoesNothing() throws Exception {
        withApp(() -> {
            open();
            type("zzz");
            assertEquals(0, results().size());
            assertEquals("No results found.", ((Label) palette.lookup(".search-empty")).getText());
            press(KeyCode.DOWN);
            press(KeyCode.ENTER);
            assertTrue(palette.isVisible());
            return null;
        });
    }

    @Test
    void marksPartsInTheBuild() throws Exception {
        withApp(() -> {
            open();
            type("rtx");
            assertEquals("In build", ((Label) results().get(0).lookup(".in-build")).getText());
            assertNull(results().get(1).lookup(".in-build"));
            assertTrue(results().get(0).getAccessibleText().contains("In build"));
            return null;
        });
    }

    @Test
    void soldOutPartsAreShownButCannotBeChosen() throws Exception {
        withApp(() -> {
            Inventory inventory = Inventory.of(Builds.CATALOG, 5);
            inventory.item("psu-1000").setQuantity(0);
            state.refresh(inventory);
            open();
            type("1000x");
            Button result = results().getFirst();
            assertTrue(result.isDisabled());
            assertTrue(result.getAccessibleText().contains("Out of stock"));
            press(KeyCode.ENTER);
            result.fire();
            assertEquals("psu-750", state.getBuild().psu().id());
            assertTrue(palette.isVisible());
            return null;
        });
    }

    @Test
    void findsAndAddsPartsToAnEmptyBuild() throws Exception {
        state.startOver();
        withApp(() -> {
            open();
            type("1000x");
            press(KeyCode.ENTER);
            assertEquals("psu-1000", state.getBuild().psu().id());
            assertEquals(Category.CASE, state.getActiveCategory(), "on to the next missing part");
            return null;
        });
    }

    @Test
    void choosingFromAnotherScreenReturnsToTheBuilder() throws Exception {
        FxTest.onFx(() -> {
            Navigator navigator = new Navigator();
            navigator.register(Screen.BUILDER, Region::new);
            navigator.register(Screen.FINAL_BUILD, Region::new);
            navigator.show(Screen.FINAL_BUILD);
            palette = new SearchPalette(state, navigator);
            scene = new Scene(palette, 1280, 720);
            Theme.apply(scene);
            palette.open();
            layOut();
            results().getFirst().fire();
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            return null;
        });
    }
}
