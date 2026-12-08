package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.Delivery;
import com.rigsemble.order.Order;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** The paid order, and how its confirmation email is going. */
final class ConfirmationScreen extends PurchaseScreen {

    private final PurchaseSession session;
    private final Notice settingsNotice = new Notice();
    private final Notice emailNotice = new Notice();
    private final Button resend = new Button("Resend email");

    ConfirmationScreen(AppState state, Navigator navigator, PurchaseSession session) {
        this.session = session;
        Order order = session.order();
        CheckoutDetails details = order.details();
        boolean pickup = details.delivery() == Delivery.PICKUP;

        Label title = BuilderUi.wrappingLabel("Order " + order.number() + " placed", "title");
        HBox heading = new HBox(10, Icons.CHECK_CIRCLE.node(26), title);
        heading.getStyleClass().add("confirmation-heading");
        heading.setAlignment(Pos.CENTER_LEFT);
        VBox header = new VBox(6, heading,
                BuilderUi.wrappingLabel("This was a test payment: no money was taken.", "muted"));

        resend.setId("resend");
        resend.getStyleClass().add("secondary");
        resend.setOnAction(e -> {
            // This button is about to be hidden.
            emailNotice.requestFocus();
            session.sendEmail();
        });
        VBox email = new VBox(10, BuilderUi.wrappingLabel("Confirmation email", "section-title"),
                settingsNotice, emailNotice, resend);
        email.getStyleClass().add("panel");

        VBox delivery = new VBox(6, BuilderUi.wrappingLabel(pickup ? "Pickup" : "Delivery", "section-title"),
                BuilderUi.wrappingLabel(details.delivery().label() + " · " + details.delivery().note()));
        if (!pickup) {
            delivery.getChildren().add(BuilderUi.wrappingLabel(details.address() + ", " + details.city()));
        }
        delivery.getChildren().add(BuilderUi.wrappingLabel(details.fullName() + " · " + details.phone(), "muted"));
        delivery.getStyleClass().add("panel");

        Button another = new Button("Build another PC");
        another.setId("build-another");
        another.getStyleClass().addAll("primary", "main-action");
        another.setOnAction(e -> {
            state.setBuild(Build.starter(state.catalog()));
            navigator.show(Screen.BUILDER);
        });

        VBox summary = new VBox(OrderSummary.of(order, true));
        summary.getStyleClass().add("panel");
        arrange(header, new VBox(16, email, delivery, another), summary);

        refresh();
        watch(session.emailProperty(), this::refresh);
        focusWhenShown(title);
    }

    private void refresh() {
        settingsNotice.clear();
        BuilderUi.show(resend, false);
        switch (session.emailProperty().get()) {
            case null -> emailNotice.clear();
            case NOT_SENT -> emailNotice.show(Notice.Kind.PLAIN, "Sending confirmation…");
            case SENT -> emailNotice.show(Notice.Kind.SUCCESS,
                    "Confirmation sent to " + session.order().details().email());
            case SAVED_TO_OUTBOX -> {
                showSettingsProblem();
                emailNotice.show(Notice.Kind.PLAIN, (session.emailProblem().isPresent()
                        ? "The confirmation was saved to " : "Email isn't set up, so the confirmation was saved to ")
                        + session.savedEmail());
            }
            case FAILED -> {
                showSettingsProblem();
                emailNotice.show(Notice.Kind.PROBLEM, "The email couldn't be sent. Your order is safe.");
                BuilderUi.show(resend, true);
            }
        }
    }

    private void showSettingsProblem() {
        session.emailProblem().ifPresent(setting ->
                settingsNotice.show(Notice.Kind.PROBLEM, "Email settings need fixing: " + setting));
    }
}
