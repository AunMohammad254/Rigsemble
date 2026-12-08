package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import com.rigsemble.owner.OwnerSession;
import com.rigsemble.payment.MockPaymentGateway;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * What the screens need from outside the window.
 *
 * @param testGateway  the gateway {@code orders} uses, for the test choices on the payment screen only
 * @param outboxDir    where emails are saved when they can't be sent
 * @param emailProblem the email setting that is invalid, by name and never by value, if there is one
 * @param owner        whether the owner is signed in
 */
record AppServices(OrderService orders, MockPaymentGateway testGateway, InstanceLock lock, Path outboxDir,
                   Optional<String> emailProblem, OwnerSession owner) {

    /** Runs work that uses the data folder in the background, then one of the callbacks on the JavaFX thread. */
    <T> void run(AppState state, Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        state.runAsync(() -> lock.run(work), onSuccess, onError);
    }
}
