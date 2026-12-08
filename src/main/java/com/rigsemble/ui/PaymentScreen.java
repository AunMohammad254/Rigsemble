package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.ui.PurchaseSession.Payment;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Pays the saved order. It knows nothing about the gateway, so a real one only replaces {@code paymentOptions}. */
final class PaymentScreen extends PurchaseScreen {

    private final PurchaseSession session;
    private final Node paymentOptions;
    private final Notice notice = new Notice();
    private final Button pay = new Button();
    private final Button back = new Button("Back to checkout", Icons.ARROW_LEFT.node(14));

    /** Whether the customer was using the keyboard when paying started. */
    private boolean ring;

    /** @param paymentOptions what the customer chooses before paying; off while a payment is processing */
    PaymentScreen(Navigator navigator, PurchaseSession session, Node paymentOptions) {
        this.session = session;
        this.paymentOptions = paymentOptions;

        back.setId("back-to-checkout");
        back.getStyleClass().add("ghost");
        back.setOnAction(e -> navigator.show(Screen.CHECKOUT));
        pay.setId("pay");
        pay.getStyleClass().addAll("primary", "main-action");
        pay.setOnAction(e -> session.pay());

        Label title = BuilderUi.wrappingLabel("Payment", "title");
        Label test = new Label("Test payment: no money is taken");
        test.getStyleClass().addAll("badge", "accent");
        HBox heading = new HBox(12, title, test);
        heading.setAlignment(Pos.CENTER_LEFT);

        VBox main = new VBox(16,
                BuilderUi.wrappingLabel("Order " + session.order().number() + " is saved.", "muted"),
                paymentOptions, notice, pay);
        main.getStyleClass().add("panel");
        VBox summary = new VBox(OrderSummary.of(session.order(), false));
        summary.getStyleClass().add("panel");
        arrange(new VBox(6, back, heading), main, summary);

        refresh();
        watch(session.paymentProperty(), this::paymentChanged);
        focusWhenShown(title);
    }

    private void paymentChanged() {
        boolean processing = session.paymentProperty().get() == Payment.PROCESSING;
        if (processing) {
            ring = BuilderUi.showsRing(getScene().getFocusOwner());
        }
        refresh();
        // The focused control was just turned off, or there is an answer to read out.
        BuilderUi.focus(processing ? notice : pay, ring);
    }

    private void refresh() {
        Payment payment = session.paymentProperty().get();
        switch (payment) {
            case READY -> notice.clear();
            case PROCESSING -> notice.show(Notice.Kind.PLAIN, "Processing payment…");
            case DECLINED -> notice.show(Notice.Kind.PROBLEM,
                    "Payment was declined. No money was taken. You can try again.");
            case UNAVAILABLE -> notice.show(Notice.Kind.PROBLEM,
                    "Couldn't reach the payment service. Your order is saved, so you can try again.");
            case UNSAVED -> notice.show(Notice.Kind.PROBLEM, "We couldn't save the payment result. "
                    + "Choose Try again to check it. You won't be charged twice.");
            case UNCONFIRMED -> notice.show(Notice.Kind.PROBLEM,
                    "We still can't confirm your payment. Try again in a moment. You won't be charged twice.");
        }
        boolean processing = payment == Payment.PROCESSING;
        paymentOptions.setDisable(processing);
        pay.setDisable(processing);
        pay.setText(payment == Payment.READY || processing
                ? "Pay " + Money.format(session.order().totalPkr()) : "Try again");
        pay.setAccessibleHelp(notice.getAccessibleText());
        back.setDisable(processing);
        BuilderUi.show(back, !session.mayBeCharged());
    }
}
