package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;

/** The builds in an order, with the delivery fee and total. */
final class OrderSummary extends VBox {

    OrderSummary(List<OrderLine> lines, DeliveryMethod delivery, long deliveryFeePkr, long totalPkr, boolean showParts) {
        super(12);
        getChildren().add(BuilderUi.wrappingLabel("ORDER SUMMARY · SAMPLE PRICES", "kicker"));
        for (OrderLine line : lines) {
            VBox item = new VBox(3, row(line.name(), Money.format(line.totalPkr())));
            if (line.quantity() > 1) {
                item.getChildren().add(BuilderUi.wrappingLabel(
                        line.quantity() + " × " + Money.format(line.unitPricePkr()), "small", "muted"));
            }
            if (showParts) {
                item.getChildren().add(BuilderUi.wrappingLabel(
                        String.join(" · ", line.partNames()), "small", "muted"));
            }
            getChildren().add(item);
        }
        Region line = new Region();
        line.getStyleClass().add("summary-line");
        HBox total = row("Total", Money.format(totalPkr));
        total.getStyleClass().add("total-row");
        getChildren().addAll(line, row("Delivery · " + delivery.label(), fee(deliveryFeePkr)), total);
    }

    static OrderSummary of(Order order, boolean showParts) {
        return new OrderSummary(order.lines(), order.details().delivery(), order.deliveryFeePkr(), order.totalPkr(),
                showParts);
    }

    static String fee(long pkr) {
        return pkr == 0 ? "Free" : Money.format(pkr);
    }

    private static HBox row(String name, String price) {
        Label left = BuilderUi.wrappingLabel(name);
        left.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(left, Priority.ALWAYS);
        Label right = new Label(price);
        right.setMinWidth(Region.USE_PREF_SIZE);
        return new HBox(12, left, right);
    }
}
