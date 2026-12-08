package com.rigsemble.ui;

import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutValidator;
import com.rigsemble.order.CheckoutValidator.Field;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.OrderLine;
import com.rigsemble.ui.PurchaseSession.CheckoutProblem;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Contact and delivery details. What is typed lives in the session, so leaving this screen doesn't lose it. */
final class CheckoutScreen extends PurchaseScreen {

    /** A labelled text field with its error under it. */
    private static final class Input extends VBox {

        private final TextField text = new TextField();
        private final Label error = BuilderUi.wrappingLabel("", "small", "conflict");

        Input(Field field, String name, String example, StringProperty value) {
            super(5);
            text.setId("field-" + field);
            text.setPromptText(example);
            // Bidirectional bindings hold both sides weakly, so the session doesn't keep this field in memory.
            text.textProperty().bindBidirectional(value);
            error.setId("error-" + field);
            Label label = new Label(name);
            label.getStyleClass().add("field-label");
            label.setLabelFor(text);
            getChildren().addAll(label, text, error);
            showError(null);
        }

        boolean hasError() {
            return error.isVisible();
        }

        /** @param message null for no error */
        void showError(String message) {
            error.setText(message == null ? "" : message);
            BuilderUi.show(error, message != null);
            text.getStyleClass().remove("conflict");
            if (message != null) {
                text.getStyleClass().add("conflict");
            }
            text.setAccessibleHelp(message == null ? null : "Error: " + message);
        }
    }

    private final AppState state;
    private final PurchaseSession session;
    private final Map<Field, Input> inputs = new EnumMap<>(Field.class);
    private final GridPane addressRow;
    private final VBox form;
    private final StackPane summary = new StackPane();
    private final Notice notice = new Notice();
    private final Button proceed = new Button("Continue to payment");
    private final Button back = new Button("Back to builder", Icons.ARROW_LEFT.node(14));

    /** Whether the customer was using the keyboard when saving started. */
    private boolean ring;

    CheckoutScreen(AppState state, Navigator navigator, PurchaseSession session) {
        this.state = state;
        this.session = session;

        back.setId("back-to-builder");
        back.getStyleClass().add("ghost");
        back.setOnAction(e -> navigator.show(Screen.BUILDER));

        VBox contact = new VBox(12, BuilderUi.wrappingLabel("Contact", "section-title"),
                input(Field.FULL_NAME, "Full name", "", session.fullNameProperty()),
                columns(14, input(Field.EMAIL, "Email", "name@example.com", session.emailAddressProperty()),
                        input(Field.PHONE, "Mobile number", "0300 1234567", session.phoneProperty())));
        contact.getStyleClass().add("panel");
        addressRow = columns(14, input(Field.ADDRESS, "Address", "", session.addressProperty()),
                input(Field.CITY, "City", "", session.cityProperty()));
        VBox delivery = new VBox(12, BuilderUi.wrappingLabel("Delivery", "section-title"), deliveryCards(), addressRow);
        delivery.getStyleClass().add("panel");
        form = new VBox(16, contact, delivery);

        proceed.setId("continue");
        proceed.getStyleClass().addAll("primary", "main-action");
        proceed.setMaxWidth(Double.MAX_VALUE);
        proceed.setOnAction(e -> submit());
        VBox side = new VBox(16, summary, notice, proceed,
                BuilderUi.wrappingLabel("Next is a test payment: no money is taken.", "small", "muted"));
        side.getStyleClass().add("panel");
        arrange(new VBox(6, back, BuilderUi.wrappingLabel("Checkout", "title")), form, side);

        showDelivery();
        watch(session.deliveryProperty(), () -> {
            showDelivery();
            clearCorrectedErrors();
        });
        watch(state.cartItemCountProperty(), this::showSummary);
        watch(session.savingProperty(), this::savingChanged);
        watch(session.checkoutProblemProperty(), () -> {
            if (showProblem()) {
                BuilderUi.focus(proceed, ring);
            }
        });
        focusWhenShown(showProblem() ? proceed : inputs.get(Field.FULL_NAME).text);
    }

    private Input input(Field field, String name, String example, StringProperty value) {
        Input input = new Input(field, name, example, value);
        input.text.textProperty().addListener((o, was, now) -> clearCorrectedErrors());
        input.text.setOnAction(e -> submit());
        inputs.put(field, input);
        return input;
    }

    private GridPane deliveryCards() {
        ToggleGroup group = new ToggleGroup();
        List<ChoiceCard> cards = new ArrayList<>();
        for (DeliveryMethod delivery : DeliveryMethod.all()) {
            ChoiceCard card = new ChoiceCard(group, delivery.label(), delivery.note(),
                    OrderSummary.fee(delivery.feePkr()));
            card.setId("delivery-" + delivery);
            card.setSelected(delivery == session.deliveryProperty().get());
            card.selectedProperty().addListener((o, was, selected) -> {
                if (selected) {
                    session.deliveryProperty().set(delivery);
                }
            });
            cards.add(card);
        }
        GridPane row = columns(10, cards.toArray(Node[]::new));
        BuilderUi.chooseWithArrowKeys(row, group);
        return row;
    }

    private void submit() {
        Map<Field, String> errors = CheckoutValidator.validate(session.details());
        inputs.forEach((field, input) -> input.showError(errors.get(field)));
        if (errors.isEmpty()) {
            session.submit();
        } else {
            Input first = inputs.get(errors.keySet().iterator().next());
            first.text.requestFocus();
            scrollTo(first);
        }
    }

    /** New errors wait for the next submit, so nobody is corrected while still typing. */
    private void clearCorrectedErrors() {
        if (inputs.values().stream().noneMatch(Input::hasError)) {
            return;
        }
        Map<Field, String> errors = CheckoutValidator.validate(session.details());
        inputs.forEach((field, input) -> {
            if (input.hasError()) {
                input.showError(errors.get(field));
            }
        });
    }

    private void showDelivery() {
        BuilderUi.show(addressRow, session.deliveryProperty().get().needsAddress());
        showSummary();
    }

    private void showSummary() {
        Cart cart = state.cart();
        DeliveryMethod delivery = session.deliveryProperty().get();
        summary.getChildren().setAll(new OrderSummary(cart.lines().stream().map(OrderLine::from).toList(), delivery,
                delivery.feePkr(), cart.subtotalPkr() + delivery.feePkr(), false));
    }

    private void savingChanged() {
        boolean saving = session.savingProperty().get();
        if (saving) {
            ring = BuilderUi.showsRing(getScene().getFocusOwner());
            notice.show(Notice.Kind.PLAIN, "Saving your order…");
            // Before the focused control is turned off, so that focus doesn't jump somewhere else.
            notice.requestFocus();
        } else {
            notice.clear();
        }
        form.setDisable(saving);
        proceed.setDisable(saving);
        back.setDisable(saving);
    }

    /** Returns whether there is a problem. */
    private boolean showProblem() {
        CheckoutProblem problem = session.checkoutProblemProperty().get();
        switch (problem) {
            case null -> notice.clear();
            case NOT_SAVED -> notice.show(Notice.Kind.PROBLEM,
                    "We couldn't save your order. Your details are still here, so you can try again.");
            case OUT_OF_STOCK -> notice.show(Notice.Kind.PROBLEM, String.join(", ", session.soldOutParts())
                    + (session.soldOutParts().size() == 1 ? " is" : " are")
                    + " sold out or there aren't enough. Change your cart to continue.");
            case ORDER_MISSING -> notice.show(Notice.Kind.PROBLEM,
                    "We couldn't find that order. Please submit it again.");
        }
        proceed.setAccessibleHelp(notice.getAccessibleText());
        return problem != null;
    }
}
