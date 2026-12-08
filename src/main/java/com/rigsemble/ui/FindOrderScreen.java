package com.rigsemble.ui;

import com.rigsemble.order.Order;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.Optional;

/** Where a customer looks up an order. It keeps nothing, so the next customer at this computer sees an empty form. */
final class FindOrderScreen extends PurchaseScreen {

    private static final System.Logger LOG = System.getLogger(FindOrderScreen.class.getName());

    private final AppState state;
    private final AppServices services;
    private final FormField number = new FormField("ORDER_NUMBER", "Order number", "RS-000001");
    private final FormField phone = new FormField("ORDER_PHONE", "Mobile number", "0300 1234567");
    private final Button find = new Button("Find my order", Icons.MAGNIFYING_GLASS.node(14));
    private final Notice notice = new Notice();
    private final VBox found = new VBox(16);
    private final StackPane summary = new StackPane();

    FindOrderScreen(AppState state, AppServices services) {
        this.state = state;
        this.services = services;
        find.setId("find-order");
        find.getStyleClass().addAll("primary", "main-action");
        find.setOnAction(e -> find());
        number.input().setOnAction(e -> find());
        phone.input().setOnAction(e -> find());
        VBox form = new VBox(14, columns(14, number, phone), find, notice);
        form.getStyleClass().add("panel");
        found.setId("found-order");
        summary.getStyleClass().add("panel");
        BuilderUi.show(found, false);
        BuilderUi.show(summary, false);

        arrange(new VBox(6, BuilderUi.wrappingLabel("Find my order", "title"), BuilderUi.wrappingLabel(
                "Your order number is on the confirmation page and in the email.", "muted")),
                new VBox(16, form, found), summary);
        focusWhenShown(number.input());
    }

    private void find() {
        if (find.isDisabled()) {
            return;
        }
        number.showError(number.text().isEmpty() ? "Enter your order number" : null);
        phone.showError(phone.text().isEmpty() ? "Enter the mobile number you used" : null);
        show(null);
        notice.clear();
        if (number.hasError() || phone.hasError()) {
            (number.hasError() ? number : phone).input().requestFocus();
            return;
        }
        String typedNumber = number.text();
        String typedPhone = phone.text();
        boolean buttonHadFocus = find.isFocused();
        boolean ring = BuilderUi.showsRing(find);
        find.setDisable(true);
        services.run(state, () -> services.orders().findForCustomer(typedNumber, typedPhone), order -> {
            answered(buttonHadFocus, ring);
            show(order.orElse(null));
            if (order.isEmpty()) {
                notice.show(Notice.Kind.PROBLEM, "We couldn't find an order with those details.");
            }
        }, error -> {
            Failures.log(LOG, "Finding an order", error);
            answered(buttonHadFocus, ring);
            notice.show(Notice.Kind.PROBLEM, "We couldn't search right now. Please try again.");
        });
    }

    private void answered(boolean buttonHadFocus, boolean ring) {
        find.setDisable(false);
        if (buttonHadFocus && getScene() != null && !CartPanel.isOpenAround(getScene().getFocusOwner())) {
            BuilderUi.focus(find, ring);
        }
    }

    /** @param order null to hide the last one */
    private void show(Order order) {
        Optional<Order> shown = Optional.ofNullable(order);
        found.getChildren().clear();
        summary.getChildren().clear();
        shown.ifPresent(o -> {
            found.getChildren().setAll(new OrderProgress(o), new DeliveryDetails(o));
            summary.getChildren().setAll(OrderSummary.of(o, true));
        });
        BuilderUi.show(found, shown.isPresent());
        BuilderUi.show(summary, shown.isPresent());
    }
}
