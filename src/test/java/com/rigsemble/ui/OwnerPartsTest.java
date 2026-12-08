package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.Cart;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(90)
class OwnerPartsTest {

    @TempDir
    Path dir;

    private ShopWindow shop;

    @BeforeEach
    void open() throws Exception {
        shop = new ShopWindow(dir);
    }

    @AfterEach
    void close() throws Exception {
        shop.close();
    }

    private void openParts() throws Exception {
        shop.signIn();
        shop.waitFor("#tab-parts");
        shop.click("#tab-parts");
        FxWait.untilTrue(() -> list() != null && !list().getItems().isEmpty());
    }

    @SuppressWarnings("unchecked")
    private ListView<PartRow> list() {
        return (ListView<PartRow>) shop.find("#owner-parts");
    }

    private void select(String id) throws Exception {
        FxTest.onFx(() -> {
            list().getSelectionModel().clearSelection();
            list().getSelectionModel().select(
                    list().getItems().stream().filter(row -> row.id().equals(id)).findFirst().orElseThrow());
            return null;
        });
    }

    /** Sizes settle after a few layouts, as they do in a few frames of a real window. */
    private void settle() {
        for (int i = 0; i < 6; i++) {
            shop.text();
        }
    }

    @Test
    void filtersByType() throws Exception {
        openParts();
        FxTest.onFx(() -> {
            assertEquals(Builds.CATALOG.all().size(), list().getItems().size());
            ((ToggleButton) shop.find("#filter-PSU")).fire();
            assertEquals(List.of("psu-750", "psu-1000"), list().getItems().stream().map(PartRow::id).toList());
            return null;
        });
    }

    @Test
    void mistakesAreShownBesideTheField() throws Exception {
        openParts();
        select("gpu-rtx-4070s");
        shop.type("#field-PRICE", "235,000");
        shop.type("#field-STOCK", "-1");
        shop.click("#save-part");
        shop.waitForText("Enter a whole number above 0, with digits only");
        shop.waitForText("Enter a whole number, 0 or more");
        assertEquals(189_000, shop.orders.inventory().item("gpu-rtx-4070s").part().pricePkr());
    }

    @Test
    void aNewPriceIsForTheNextCustomer() throws Exception {
        Order old = shop.order(DeliveryMethod.STANDARD);
        FxTest.onFx(() -> {
            shop.state.setBuild(Build.starter(shop.state.catalog()));
            shop.state.cart().add("Vanguard Pro", shop.state.getBuild());
            shop.state.cartChanged();
            return null;
        });
        openParts();
        select("gpu-rtx-4070s");
        shop.type("#field-PRICE", "200000");
        shop.type("#field-STOCK", "0");
        shop.click("#save-part");
        shop.waitForText("GeForce RTX 4070 Super is saved.");
        FxTest.onFx(() -> {
            assertEquals(200_000, shop.state.getBuild().gpu().pricePkr(), "the builder");
            assertEquals(529_000, shop.state.cart().subtotalPkr(), "the cart keeps its price");
            assertFalse(shop.state.inventory().isAvailable(shop.state.getBuild().gpu()));
            assertEquals("gpu-rtx-4070s", list().getSelectionModel().getSelectedItem().id(), "it stays open");
            shop.button("#nav-builder").fire();
            assertTrue(shop.text().contains("PKR 540,000"), shop.text());
            return null;
        });
        assertEquals(old.totalPkr(), shop.orders.allOrders().getFirst().totalPkr());
    }

    @Test
    void aHiddenPartDisappearsForCustomersUntilItIsShownAgain() throws Exception {
        openParts();
        select("gpu-rtx-4090");
        shop.click("#hide-part");
        shop.waitForText("GeForce RTX 4090 is hidden from customers.");
        FxTest.onFx(() -> {
            assertTrue(shop.state.catalog().find("gpu-rtx-4090").isEmpty(), "options and search use this");
            assertTrue(shop.state.available().find("gpu-rtx-4090").isEmpty(), "Auto-build uses this");
            assertEquals(List.of(), SearchPalette.search(shop.state.catalog(), "4090"));
            return null;
        });
        shop.click("#show-part");
        shop.waitForText("Customers can see GeForce RTX 4090 now.");
        FxTest.onFx(() -> {
            assertTrue(shop.state.catalog().find("gpu-rtx-4090").isPresent());
            return null;
        });
    }

    @Test
    void theLastVisiblePartOfATypeStays() throws Exception {
        openParts();
        select("psu-750");
        shop.click("#hide-part");
        shop.waitForText("Corsair RM750e is hidden from customers.");
        select("psu-1000");
        shop.click("#hide-part");
        shop.waitForText("This is the only power option customers can see");
        assertFalse(shop.orders.inventory().item("psu-1000").hidden());
    }

    /** Adds a part with the form, builds a PC with it, draws it both ways and buys it. */
    @ParameterizedTest
    @EnumSource(PartKind.class)
    void everyKindCanBeAddedChosenDrawnAndBought(PartKind kind) throws Exception {
        openParts();
        shop.click("#add-part");
        FxTest.onFx(() -> {
            ((ToggleButton) shop.find("#kind-" + kind)).fire();
            PartForm form = (PartForm) shop.find(".part-form");
            PartFormTest.fill(form);
            shop.button("#save-new-part").fire();
            return null;
        });
        shop.waitForText("New part is added. Customers can see it now.");
        Part added = shop.orders.inventory().items().getLast().part();
        assertEquals("New part", added.name());
        assertEquals(4, shop.orders.inventory().item(added.id()).quantity());
        Build build = FxTest.onFx(() -> {
            assertEquals(added.id(), list().getSelectionModel().getSelectedItem().id());
            settle();
            Node selected = list().lookupAll(".list-cell").stream().filter(cell -> ((ListCell<?>) cell).isSelected())
                    .findFirst().orElseThrow();
            Bounds row = selected.localToScene(selected.getLayoutBounds());
            Bounds area = list().localToScene(list().getLayoutBounds());
            assertTrue(row.getMinY() >= area.getMinY() - 1 && row.getMaxY() <= area.getMaxY() + 1, row + " in " + area);
            Part seen = shop.state.catalog().byId(added.id());
            assertEquals(added.details(), seen.details());
            shop.button("#nav-builder").fire();
            shop.state.setBuild(Builds.with("psu-1000", "cool-ak620"));
            shop.state.setActiveCategory(added.category());
            shop.text();
            OptionCard card = shop.scene.getRoot().lookupAll(".option-card").stream().map(OptionCard.class::cast)
                    .filter(option -> option.part().equals(added)).findFirst().orElseThrow();
            card.fire();
            assertEquals(added, shop.state.getBuild().part(added.category()));
            settle();
            Bounds shown = card.localToScene(card.getLayoutBounds());
            Bounds options = shop.find(".options-scroll").localToScene(shop.find(".options-scroll").getLayoutBounds());
            assertTrue(shown.getMinY() >= options.getMinY() - 1 && shown.getMaxY() <= options.getMaxY() + 1, "the chosen option");
            CaseView3D solid = new CaseView3D(shop.state.getBuild());
            assertNotNull(solid.partNode(added.category()));
            CaseLayout layout = CaseLayout.of(shop.state.getBuild());
            for (Category category : Category.values()) {
                CaseLayout.Box box = layout.box(category);
                assertTrue(box.x() >= 0 && box.x() + box.w() <= layout.width() && box.y() + box.h() <= layout.height(),
                        category.name());
            }
            return shop.state.getBuild();
        });
        Cart cart = new Cart();
        cart.add("Vanguard", build);
        Order order = shop.orders.submit(OptionalLong.empty(), cart, new CheckoutDetails("Test Customer", "name@example.com",
                "03001234567", DeliveryMethod.PICKUP, "", ""));
        assertEquals(OrderStatus.PAID, shop.orders.pay(order.id()).status());
        assertEquals(3, shop.orders.inventory().item(added.id()).quantity());
    }

    @Test
    void aPartFromVersion1CanBeCompletedAndShown() throws Exception {
        shop.close();
        Files.delete(dir.resolve("rigsemble.db"));
        try (InputStream in = getClass().getResourceAsStream("/version1.db")) {
            Files.copy(in, dir.resolve("rigsemble.db"));
        }
        shop = new ShopWindow(dir);
        var incomplete = shop.orders.inventory().incomplete().getFirst();
        openParts();
        select(incomplete.id());
        shop.waitForText("This part needs its measurements before customers can see it.");
        FxTest.onFx(() -> {
            assertEquals(incomplete.name(), shop.field("#field-NAME").getText());
            assertEquals(String.valueOf(incomplete.pricePkr()), shop.field("#field-PRICE").getText());
            PartFormTest.fill((PartForm) shop.find(".part-form"));
            shop.button("#save-new-part").fire();
            return null;
        });
        shop.waitForText("New part is complete. Show it when customers may see it.");
        shop.click("#show-part");
        shop.waitForText("Customers can see New part now.");
        FxTest.onFx(() -> {
            assertTrue(shop.state.catalog().find(incomplete.id()).isPresent());
            return null;
        });
    }
}
