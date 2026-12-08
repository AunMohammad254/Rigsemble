package com.rigsemble.ui;

import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.Order;
import javafx.scene.layout.VBox;

/** How and where an order reaches the customer. */
final class DeliveryDetails extends VBox {

    DeliveryDetails(Order order) {
        super(6);
        getStyleClass().add("panel");
        CheckoutDetails details = order.details();
        DeliveryMethod delivery = details.delivery();
        getChildren().addAll(
                BuilderUi.wrappingLabel(delivery.needsAddress() ? "Delivery" : "Pickup", "section-title"),
                BuilderUi.wrappingLabel(delivery.label() + " · " + delivery.note()));
        if (delivery.needsAddress()) {
            getChildren().add(BuilderUi.wrappingLabel(details.address() + ", " + details.city()));
        }
        getChildren().add(BuilderUi.wrappingLabel(details.fullName() + " · " + details.phone(), "muted"));
    }
}
