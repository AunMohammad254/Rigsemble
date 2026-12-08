package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import com.rigsemble.payment.MockPaymentGateway;

import java.nio.file.Path;
import java.util.Optional;

/**
 * What the purchase screens need from outside the window.
 *
 * @param testGateway  the gateway {@code orders} uses, for the test choices on the payment screen only
 * @param outboxDir    where emails are saved when they can't be sent
 * @param emailProblem the email setting that is invalid, by name and never by value, if there is one
 */
record PurchaseServices(OrderService orders, MockPaymentGateway testGateway, InstanceLock lock, Path outboxDir,
                        Optional<String> emailProblem) {
}
