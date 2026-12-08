package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CartLine;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OutOfStockException;
import com.rigsemble.order.OrderLine;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.nio.file.Path;
import java.util.List;
import java.util.NoSuchElementException;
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

    /**
     * UNSAVED means the payment may have been approved, but its result couldn't be saved. UNCONFIRMED means that
     * checking it again after that got no answer.
     */
    enum Payment { READY, PROCESSING, DECLINED, UNAVAILABLE, UNSAVED, UNCONFIRMED }

    /** Why the customer is still, or again, at checkout. */
    enum CheckoutProblem { NOT_SAVED, ORDER_MISSING, OUT_OF_STOCK }

    private static final System.Logger LOG = System.getLogger(PurchaseSession.class.getName());

    private final AppState state;
    private final Navigator navigator;
    private final PurchaseServices services;

    private final StringProperty fullName = new SimpleStringProperty(this, "fullName", "");
    private final StringProperty email = new SimpleStringProperty(this, "email", "");
    private final StringProperty phone = new SimpleStringProperty(this, "phone", "");
    private final StringProperty address = new SimpleStringProperty(this, "address", "");
    private final StringProperty city = new SimpleStringProperty(this, "city", "");
    private final ObjectProperty<DeliveryMethod> delivery = new SimpleObjectProperty<>(this, "delivery", DeliveryMethod.STANDARD);

    private final ReadOnlyBooleanWrapper saving = new ReadOnlyBooleanWrapper(this, "saving");
    private List<String> soldOutParts = List.of();
    private final ReadOnlyObjectWrapper<CheckoutProblem> checkoutProblem =
            new ReadOnlyObjectWrapper<>(this, "checkoutProblem");
    private final ReadOnlyObjectWrapper<Payment> payment =
            new ReadOnlyObjectWrapper<>(this, "payment", Payment.READY);
    private final ReadOnlyObjectWrapper<EmailStatus> emailStatus = new ReadOnlyObjectWrapper<>(this, "emailStatus");

    /** The order on the payment or confirmation screen. Null before the first one and after a completed one. */
    private Order order;
    /** True from an UNSAVED result until the gateway gives a clear answer that is saved. */
    private boolean mayBeCharged;

    private PurchaseSession(AppState state, Navigator navigator, PurchaseServices services) {
        this.state = state;
        this.navigator = navigator;
        this.services = services;
    }

    /** Adds the purchase screens to the app. Navigation is locked while an order is being saved or paid. */
    static PurchaseSession install(AppState state, Navigator navigator, PurchaseServices services) {
        PurchaseSession session = new PurchaseSession(state, navigator, services);
        navigator.register(Screen.CHECKOUT, () -> new CheckoutScreen(state, navigator, session));
        navigator.register(Screen.PAYMENT, () ->
                new PaymentScreen(navigator, session, new TestPaymentChoices(services.testGateway())));
        navigator.register(Screen.CONFIRMATION, () -> new ConfirmationScreen(state, navigator, session));
        navigator.currentProperty().addListener((o, was, now) -> session.screenLeft(was));
        state.cartItemCountProperty().addListener((o, was, now) -> session.cartChanged());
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

    ObjectProperty<DeliveryMethod> deliveryProperty() {
        return delivery;
    }

    CheckoutDetails details() {
        return new CheckoutDetails(fullName.get(), email.get(), phone.get(), delivery.get(), address.get(), city.get());
    }

    /** The next customer at this computer must not see them, or have an order sent to them. */
    private void clearDetails() {
        for (StringProperty detail : List.of(fullName, email, phone, address, city)) {
            detail.set("");
        }
        delivery.set(DeliveryMethod.STANDARD);
    }

    // The order

    Order order() {
        return order;
    }

    ReadOnlyBooleanProperty savingProperty() {
        return saving.getReadOnlyProperty();
    }

    /** Null when there is none. It is forgotten when the customer leaves checkout. */
    ReadOnlyObjectProperty<CheckoutProblem> checkoutProblemProperty() {
        return checkoutProblem.getReadOnlyProperty();
    }

    /** Saves the cart and the typed details, which must be valid, as the current unpaid order. Then shows payment. */
    void submit() {
        if (navigator.lockedProperty().get()) {
            return;
        }
        checkoutProblem.set(null);
        showSaving(true);
        OptionalLong existing = state.currentOrderId();
        Cart cart = copy(state.cart());
        CheckoutDetails details = details();
        run(() -> orders().submit(existing, cart, details), saved -> {
            order = saved;
            state.setCurrentOrderId(saved.id());
            showPayment(Payment.READY);
            showSaving(false);
            if (navigator.currentProperty().get() == Screen.CHECKOUT && orderMatchesCart()) {
                navigator.show(Screen.PAYMENT);
            }
        }, error -> {
            Failures.log(LOG, "Saving the order", error);
            showSaving(false);
            if (error instanceof OutOfStockException soldOut) {
                showSoldOut(soldOut);
            } else if (error instanceof NoSuchElementException) {
                state.clearCurrentOrderId();
                checkoutProblem.set(CheckoutProblem.ORDER_MISSING);
            } else {
                checkoutProblem.set(CheckoutProblem.NOT_SAVED);
            }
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
        run(() -> orders().pay(id.getAsLong()), this::paymentAnswered, this::paymentFailed);
    }

    private void paymentFailed(Throwable error) {
        Failures.log(LOG, "Paying the order", error);
        if (error instanceof NoSuchElementException && !mayBeCharged) {
            // Thrown before the gateway is asked, so nothing was charged.
            showPayment(Payment.READY);
            state.clearCurrentOrderId();
            checkoutProblem.set(CheckoutProblem.ORDER_MISSING);
            navigator.show(Screen.CHECKOUT);
        } else if (error instanceof OutOfStockException soldOut && !mayBeCharged) {
            // Also thrown before the gateway is asked.
            showPayment(Payment.READY);
            showSoldOut(soldOut);
            navigator.show(Screen.CHECKOUT);
        } else {
            mayBeCharged = true;
            showPayment(Payment.UNSAVED);
        }
    }

    /** Shows the stock as it is now, after something was sold. */
    private void refreshStock() {
        run(orders()::inventory, state::refresh, error -> Failures.log(LOG, "Loading the stock", error));
    }

    private void showSoldOut(OutOfStockException soldOut) {
        refreshStock();
        soldOutParts = soldOut.partNames();
        // Cleared first, so that the message is shown again if the same part is still missing.
        checkoutProblem.set(null);
        checkoutProblem.set(CheckoutProblem.OUT_OF_STOCK);
    }

    /** The names of the parts behind the last OUT_OF_STOCK problem. */
    List<String> soldOutParts() {
        return soldOutParts;
    }

    private void paymentAnswered(Order answered) {
        switch (answered.status()) {
            case PAID, PACKED, SENT, DELIVERED -> {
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
                clearDetails();
                refreshStock();
            }
            case PAYMENT_FAILED -> {
                mayBeCharged = false;
                showPayment(Payment.DECLINED);
            }
            // No answer doesn't settle whether an earlier, unsaved attempt was charged.
            case AWAITING_PAYMENT, CANCELLED -> showPayment(mayBeCharged ? Payment.UNCONFIRMED : Payment.UNAVAILABLE);
        }
    }

    // These two are the only places that change the saving and payment state, so the lock always follows them.

    private void showSaving(boolean now) {
        navigator.setLocked(now);
        saving.set(now);
    }

    private void showPayment(Payment now) {
        navigator.setLocked(switch (now) {
            case PROCESSING, UNSAVED, UNCONFIRMED -> true;
            case READY, DECLINED, UNAVAILABLE -> false;
        });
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
                error -> {
                    Failures.log(LOG, "Sending the confirmation", error);
                    showEmail(id, EmailStatus.FAILED);
                });
    }

    /** Ignores the result for an earlier order. */
    private void showEmail(long orderId, EmailStatus status) {
        if (order != null && order.id() == orderId) {
            emailStatus.set(status);
            if (navigator.currentProperty().get() != Screen.CONFIRMATION) {
                order = null;
            }
        }
    }

    private void screenLeft(Screen left) {
        if (left == Screen.CHECKOUT) {
            checkoutProblem.set(null);
        } else if (left == Screen.CONFIRMATION && emailStatus.get() != EmailStatus.NOT_SENT) {
            // Otherwise the order is dropped when its email is finished.
            order = null;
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
