package com.rigsemble.ui;

import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Where an order is, with the steps it has passed and those still to come. */
final class OrderProgress extends VBox {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    OrderProgress(Order order) {
        super(12);
        getStyleClass().add("panel");
        Label status = BuilderUi.label(order.statusLabel(), "badge", order.status().isPaid() ? "accent" : "conflict");
        status.setId("order-status");
        HBox title = new HBox(10, BuilderUi.label("Order " + order.number(), "section-title"), status);
        title.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(title, BuilderUi.wrappingLabel("Placed on " + date(order), "small", "muted"));
        if (order.status().isPaid()) {
            getChildren().add(steps(order));
        }
    }

    static String date(Order order) {
        return DATE.format(order.createdAt().atZone(ZoneId.systemDefault()));
    }

    private static HBox steps(Order order) {
        HBox steps = new HBox(18);
        for (OrderStatus step : OrderStatus.steps()) {
            boolean done = step.compareTo(order.status()) <= 0;
            Label label = BuilderUi.label(order.details().delivery().statusLabel(step), done ? "success" : "muted");
            label.setGraphic((done ? Icons.CHECK_CIRCLE : Icons.MINUS).node(16));
            label.getGraphic().getStyleClass().add(done ? "success" : "muted");
            label.setAccessibleText(label.getText() + (done ? ", done" : ", still to come"));
            steps.getChildren().add(label);
        }
        return steps;
    }
}
