package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CartLine;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.Delivery;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * The purchase in progress: what was typed, the order, and how its payment and email are going. It outlives the
 * screens, which are created fresh and only show it, so a result is never lost when a screen goes away.
 * Use it on the JavaFX thread only, and listen to it through weak listeners.
 */
final class PurchaseSession {

    /** UNSAVED means the payment may have been approved, but its result couldn't be saved. */
    enum Payment { READY, PROCESSING, DECLINED, UNAVAILABLE, UNSAVED }

    private final AppState state;
    private final Navigator navigator;
    private final PurchaseServices services;

    private final StringProperty fullName = new SimpleStringProperty(this, "fullName", "");
    private final StringProperty email = new SimpleStringProperty(this, "email", "");
    private final StringProperty phone = new SimpleStringProperty(this, "phone", "");
    private final StringProperty address = new SimpleStringProperty(this, "address", "");
    private final StringProperty city = new SimpleStringProperty(this, "city", "");
    private final ObjectProperty<Delivery> delivery = new SimpleObjectProperty<>(this, "delivery", Delivery.STANDARD);

    private final ReadOnlyBooleanWrapper saving = new ReadOnlyBooleanWrapper(this, "saving");
    private final ReadOnlyBooleanWrapper saveFailed = new ReadOnlyBooleanWrapper(this, "saveFailed");
    private final ReadOnlyObjectWrapper<Payment> payment =
            new ReadOnlyObjectWrapper<>(this, "payment", Payment.READY);
    private final ReadOnlyObjectWrapper<EmailStatus> emailStatus = new ReadOnlyObjectWrapper<>(this, "emailStatus");

    /** The order on the payment or confirmation screen. */
    private Order order;
    /** True from an UNSAVED result until the gateway gives a clear answer that is saved. */
    private boolean mayBeCharged;

    private PurchaseSession(AppState state, Navigator navigator, PurchaseServices services) {
        this.state = state;
        this.navigator = navigator;
        this.services = services;
    }

    /** Adds the purchase screens to the app. The top bar is off while an order is being saved or paid. */
    static PurchaseSession install(AppState state, Navigator navigator, PurchaseServices services, Node topBar) {
        PurchaseSession session = new PurchaseSession(state, navigator, services);
        navigator.register(Screen.CHECKOUT, () -> new CheckoutScreen(state, navigator, session));
        navigator.register(Screen.PAYMENT, () ->
                new PaymentScreen(navigator, session, new TestPaymentChoices(services.testGateway())));
        navigator.register(Screen.CONFIRMATION, () -> new ConfirmationScreen(state, navigator, session));
        state.cartItemCountProperty().addListener((o, was, now) -> session.cartChanged());
        topBar.disableProperty().bind(session.saving.or(navigator.lockedProperty()));
        return session;
    }

    // What was typed at checkout

    StringProperty fullNameProperty() {
        return fullName;
    }

    StringProperty emailAddressProperty() {
        return email;
    }

    StringProperty phoneProperty() {
        return phone;
    }

    StringProperty addressProperty() {
        return address;
    }

    StringProperty cityProperty() {
        return city;
    }

    ObjectProperty<Delivery> deliveryProperty() {
        return delivery;
    }

    CheckoutDetails details() {
        return new CheckoutDetails(fullName.get(), email.get(), phone.get(), delivery.get(), address.get(), city.get());
    }

    // The order

    Order order() {
        return order;
    }

    ReadOnlyBooleanProperty savingProperty() {
        return saving.getReadOnlyProperty();
    }

    /** True after the last attempt to save the order failed. */
    ReadOnlyBooleanProperty saveFailedProperty() {
        return saveFailed.getReadOnlyProperty();
    }

    void forgetSaveFailure() {
        saveFailed.set(false);
    }

    /** Saves the cart and the typed details, which must be valid, as the current unpaid order. Then shows payment. */
    void submit() {
        if (saving.get() || navigator.lockedProperty().get()) {
            return;
        }
        saveFailed.set(false);
        saving.set(true);
        OptionalLong existing = state.currentOrderId();
        Cart cart = copy(state.cart());
        CheckoutDetails details = details();
        run(() -> orders().submit(existing, cart, details), saved -> {
            order = saved;
            state.setCurrentOrderId(saved.id());
            showPayment(Payment.READY);
            saving.set(false);
            if (navigator.currentProperty().get() == Screen.CHECKOUT && orderMatchesCart()) {
                navigator.show(Screen.PAYMENT);
            }
        }, error -> {
            saving.set(false);
            saveFailed.set(true);
        });
    }

    // Payment

    ReadOnlyObjectProperty<Payment> paymentProperty() {
        return payment.getReadOnlyProperty();
    }

    /** While true the order must not be changed: the customer may have paid for it as it is. */
    boolean mayBeCharged() {
        return mayBeCharged;
    }

    /** Pays the current order, unless that is already happening. */
    void pay() {
        OptionalLong id = state.currentOrderId();
        if (id.isEmpty() || saving.get() || payment.get() == Payment.PROCESSING) {
            return;
        }
        showPayment(Payment.PROCESSING);
        run(() -> orders().pay(id.getAsLong()), this::paymentAnswered, error -> {
            mayBeCharged = true;
            showPayment(Payment.UNSAVED);
        });
    }

    private void paymentAnswered(Order answered) {
        switch (answered.status()) {
            case PAID -> {
                mayBeCharged = false;
                order = answered;
                showPayment(Payment.READY);
                emailStatus.set(null);
                sendEmail();
                // Leave the payment screen first: an empty cart there means "go back to the builder".
                navigator.show(Screen.CONFIRMATION);
                state.clearCurrentOrderId();
                state.cart().clear();
                state.cartChanged();
            }
            case PAYMENT_FAILED -> {
                mayBeCharged = false;
                showPayment(Payment.DECLINED);
            }
            // No answer doesn't settle whether an earlier, unsaved attempt was charged.
            case AWAITING_PAYMENT -> showPayment(mayBeCharged ? Payment.UNSAVED : Payment.UNAVAILABLE);
        }
    }

    /** The only place that changes the payment, so the lock always follows it. */
    private void showPayment(Payment now) {
        navigator.setLocked(now == Payment.PROCESSING || now == Payment.UNSAVED);
        payment.set(now);
    }

    // Email

    /** NOT_SENT while the confirmation is being sent. */
    ReadOnlyObjectProperty<EmailStatus> emailProperty() {
        return emailStatus.getReadOnlyProperty();
    }

    /** Sends the paid order's confirmation, unless that is already happening. */
    void sendEmail() {
        if (emailStatus.get() == EmailStatus.NOT_SENT) {
            return;
        }
        emailStatus.set(EmailStatus.NOT_SENT);
        long id = order.id();
        run(() -> orders().sendEmail(id), sent -> showEmail(id, sent.emailStatus()),
                error -> showEmail(id, EmailStatus.FAILED));
    }

    /** Ignores the result for an earlier order. */
    private void showEmail(long orderId, EmailStatus status) {
        if (order.id() == orderId) {
            emailStatus.set(status);
        }
    }

    /** Where the order's email is when it was saved instead of sent. */
    Path savedEmail() {
        return services.outboxDir().resolve(order.number() + ".eml");
    }

    Optional<String> emailProblem() {
        return services.emailProblem();
    }

    // Cart

    /** The saved order must match the cart before it is paid, so a change on the payment screen goes to checkout. */
    private void cartChanged() {
        Screen now = navigator.currentProperty().get();
        if (now != Screen.CHECKOUT && now != Screen.PAYMENT) {
            return;
        }
        if (state.cart().lines().isEmpty()) {
            navigator.show(Screen.BUILDER);
        } else if (now == Screen.PAYMENT && !orderMatchesCart()) {
            navigator.show(Screen.CHECKOUT);
        }
    }

    private boolean orderMatchesCart() {
        List<OrderLine> lines = state.cart().lines().stream().map(OrderLine::from).toList();
        return order.lines().equals(lines);
    }

    /** Background work gets its own cart, because the customer's can change meanwhile. */
    private static Cart copy(Cart cart) {
        Cart copy = new Cart();
        for (CartLine line : cart.lines()) {
            copy.setQuantity(copy.add(line.name(), line.build()).id(), line.quantity());
        }
        return copy;
    }

    private OrderService orders() {
        return services.orders();
    }

    private <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        state.runAsync(() -> services.lock().run(work), onSuccess, onError);
    }
}
