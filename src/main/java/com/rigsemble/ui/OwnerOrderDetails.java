package com.rigsemble.ui;

import com.rigsemble.order.Order;
import javafx.scene.control.Button;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Locale;

/** One order as the owner sees it, with the next step and Cancel. The order itself decides which of them it allows. */
final class OwnerOrderDetails extends VBox {

    private final VBox actions = new VBox(10);
    private final Order order;
    private final Runnable onNext;
    private final Runnable onCancel;

    OwnerOrderDetails(Order order, Runnable onNext, Runnable onCancel) {
        super(14);
        this.order = order;
        this.onNext = onNext;
        this.onCancel = onCancel;
        VBox email = new VBox(6, BuilderUi.wrappingLabel("Email", "section-title"),
                BuilderUi.wrappingLabel(order.details().email()));
        email.getStyleClass().add("panel");
        VBox summary = new VBox(OrderSummary.of(order, true));
        summary.getStyleClass().add("panel");
        getChildren().addAll(new OrderProgress(order), actions, new DeliveryDetails(order), email, summary);
        // The second click of a double click could land on the button for the step after, which can't be undone.
        actions.addEventFilter(MouseEvent.ANY, e -> {
            if (e.getClickCount() > 1) {
                e.consume();
            }
        });
        showActions();
    }

    private void showActions() {
        HBox row = new HBox(10);
        order.status().next().ifPresent(next -> {
            String step = order.details().delivery().statusLabel(next).toLowerCase(Locale.ROOT);
            row.getChildren().add(button("next-step", "Mark as " + step, "primary", onNext));
        });
        if (order.status().canCancel()) {
            row.getChildren().add(button("cancel-order", "Cancel order", "secondary", this::askToCancel));
        }
        actions.getChildren().setAll(row);
        BuilderUi.show(actions, !row.getChildren().isEmpty());
    }

    private void askToCancel() {
        Notice question = new Notice();
        question.show(Notice.Kind.PROBLEM, "Cancel order " + order.number() + "? This can't be undone.");
        Button keep = button("keep-order", "Keep it", "secondary", () -> {
            showActions();
            actions.lookup("#cancel-order").requestFocus();
        });
        actions.getChildren().setAll(question,
                new HBox(10, keep, button("confirm-cancel", "Cancel the order", "danger", onCancel)));
        keep.requestFocus();
    }

    private static Button button(String id, String text, String styleClass, Runnable action) {
        Button button = new Button(text);
        button.setId(id);
        button.getStyleClass().add(styleClass);
        button.setOnAction(e -> action.run());
        return button;
    }
}
