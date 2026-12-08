package com.rigsemble.ui;

import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.payment.PaymentResult;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;

/** Lets the tester choose how the mock gateway answers. Remove it together with the mock. */
final class TestPaymentChoices extends VBox {

    TestPaymentChoices(MockPaymentGateway gateway) {
        super(10);
        ToggleGroup group = new ToggleGroup();
        ChoiceCard approve = card(gateway, group, PaymentResult.APPROVED, "Approve", "The payment goes through");
        getChildren().addAll(
                PurchaseScreen.label("Choose a test result", "section-title"),
                PurchaseScreen.columns(10, approve,
                        card(gateway, group, PaymentResult.DECLINED, "Decline", "The payment is refused"),
                        card(gateway, group, PaymentResult.UNAVAILABLE, "Connection problem", "There is no answer")));
        PurchaseScreen.chooseWithArrowKeys(this, group);
        approve.setSelected(true);
    }

    private static ChoiceCard card(MockPaymentGateway gateway, ToggleGroup group, PaymentResult result,
                                   String title, String note) {
        ChoiceCard card = new ChoiceCard(group, title, note);
        card.selectedProperty().addListener((o, was, selected) -> {
            if (selected) {
                gateway.setNextResult(result);
            }
        });
        return card;
    }
}
