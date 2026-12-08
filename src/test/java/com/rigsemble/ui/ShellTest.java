package com.rigsemble.ui;

import com.rigsemble.catalog.Category;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The navigator, top bar, toast, icons and fonts. */
class ShellTest {

    @Test
    void navigatorCreatesAFreshScreenEachTime() throws Exception {
        FxTest.onFx(() -> {
            Navigator navigator = new Navigator();
            List<Node> created = new ArrayList<>();
            navigator.register(Screen.BUILDER, () -> {
                created.add(new Region());
                return created.getLast();
            });
            assertNull(navigator.currentProperty().get());
            navigator.show(Screen.BUILDER);
            navigator.show(Screen.BUILDER);
            assertEquals(2, created.size());
            assertNotSame(created.get(0), created.get(1));
            assertEquals(List.of(created.get(1)), navigator.view().getChildren());
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            return null;
        });
    }

    @Test
    void unknownScreenKeepsTheCurrentOne() throws Exception {
        FxTest.onFx(() -> {
            Navigator navigator = new Navigator();
            navigator.register(Screen.BUILDER, Region::new);
            navigator.show(Screen.BUILDER);
            assertThrows(IllegalStateException.class, () -> navigator.show(Screen.PAYMENT));
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            assertEquals(1, navigator.view().getChildren().size());
            return null;
        });
    }

    @Test
    void topBarShowsTheCartCountAndCallsBack() throws Exception {
        FxTest.onFx(() -> {
            AppState state = new AppState(Builds.CATALOG);
            AtomicInteger searches = new AtomicInteger();
            AtomicInteger carts = new AtomicInteger();
            TopBar bar = new TopBar(state, searches::incrementAndGet, carts::incrementAndGet);
            Theme.apply(new Scene(bar, 1280, 60));
            bar.applyCss();
            bar.layout();
            Button cart = (Button) bar.lookup("#open-cart");
            Button search = (Button) bar.lookup("#open-search");
            assertEquals("Cart · 0", cart.getText());
            state.cart().add("Vanguard", state.getBuild());
            state.cartChanged();
            assertEquals("Cart · 1", cart.getText());
            cart.fire();
            search.fire();
            assertEquals(1, carts.get());
            assertEquals(1, searches.get());
            assertTrue(bar.lookupAll(".label").stream()
                    .anyMatch(n -> n instanceof Label l && "Ctrl K".equals(l.getText())));
            state.close();
            return null;
        });
    }

    @Test
    void toastShowsTheLatestMessageInTheInstalledHost() throws Exception {
        FxTest.onFx(() -> {
            StackPane host = new StackPane();
            Theme.apply(new Scene(host, 400, 300));
            Toast.install(host);
            Node toast = host.lookup(".toast");
            assertFalse(toast.isVisible());
            Toast.show("First");
            Toast.show("Second");
            host.applyCss();
            host.layout();
            assertTrue(toast.isVisible());
            assertTrue(toast.isMouseTransparent());
            assertEquals("Second", ((Label) toast.lookup(".toast-message")).getText());
            return null;
        });
    }

    @Test
    void toastIsBelowTheTopBarInTheMiddleAndLetsClicksThrough() throws Exception {
        FxTest.onFx(() -> {
            StackPane host = new StackPane();
            Theme.apply(new Scene(host, 1000, 500));
            Toast.install(host);
            Node toast = host.lookup(".toast");
            Toast.show("Added to cart");
            host.applyCss();
            host.layout();
            assertEquals(72, toast.getLayoutY(), 0.5);
            assertEquals(500, toast.getLayoutX() + toast.getLayoutBounds().getWidth() / 2, 0.5);
            assertTrue(toast.isMouseTransparent());
            return null;
        });
    }

    @Test
    void everyIconAndCategoryHasAShape() throws Exception {
        FxTest.onFx(() -> {
            for (Icons icon : Icons.values()) {
                Region node = icon.node(20);
                assertEquals(20, node.prefWidth(-1), icon.name());
                assertEquals(20, node.prefHeight(-1), icon.name());
                assertFalse(node.getChildrenUnmodifiable().isEmpty(), icon.name());
            }
            assertSame(Icons.CPU, Icons.of(Category.CPU));
            assertSame(Icons.DESKTOP_TOWER, Icons.of(Category.CASE));
            for (Category category : Category.values()) {
                Icons.of(category);
            }
            return null;
        });
    }

    @Test
    void themeUsesTheBundledFonts() throws Exception {
        FxTest.onFx(() -> {
            Label body = new Label("Body");
            Label title = new Label("Title");
            title.getStyleClass().add("title");
            StackPane root = new StackPane(body, title);
            Theme.apply(new Scene(root, 100, 100));
            root.applyCss();
            assertEquals("Inter Regular", body.getFont().getName());
            assertEquals("Inter Medium", title.getFont().getName());
            assertTrue(Font.getFamilies().contains("Inter"));
            return null;
        });
    }
}
