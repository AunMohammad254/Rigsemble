package com.rigsemble.checkout;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.notify.EmailSender;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.payment.PaymentGateway;
import com.rigsemble.payment.PaymentResult;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.StorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.OptionalLong;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(60)
class OrderServiceTest {

    /** Scripted gateway that records every call and follows the PaymentGateway contract for charged order numbers. */
    static final class FakeGateway implements PaymentGateway {
        final List<String> calls = new CopyOnWriteArrayList<>();
        final List<Long> amounts = new CopyOnWriteArrayList<>();
        /** One entry per real charge. */
        final List<String> charged = new CopyOnWriteArrayList<>();
        private final java.util.Map<String, Long> approvedAmounts = new java.util.HashMap<>();
        volatile PaymentResult next = PaymentResult.APPROVED;
        volatile RuntimeException toThrow;
        volatile Error errorToThrow;
        volatile Runnable beforeAnswer = () -> { };

        @Override
        public PaymentResult pay(String orderNumber, long amountPkr) {
            calls.add(orderNumber);
            amounts.add(amountPkr);
            beforeAnswer.run();
            if (errorToThrow != null) {
                throw errorToThrow;
            }
            if (toThrow != null) {
                throw toThrow;
            }
            synchronized (this) {
                Long already = approvedAmounts.get(orderNumber);
                if (already != null) {
                    if (already == amountPkr) {
                        return PaymentResult.APPROVED;
                    }
                    throw new IllegalStateException("Already charged a different amount");
                }
                if (next == PaymentResult.APPROVED) {
                    approvedAmounts.put(orderNumber, amountPkr);
                    charged.add(orderNumber);
                }
                return next;
            }
        }
    }

    static final class FakeSender implements EmailSender {
        final List<String> sent = new CopyOnWriteArrayList<>();
        volatile Throwable failure;
        volatile EmailStatus answer = EmailStatus.SENT;
        volatile Runnable beforeSend = () -> { };

        @Override
        public EmailStatus send(Order order) throws IOException {
            beforeSend.run();
            if (failure instanceof IOException io) {
                throw io;
            }
            if (failure instanceof RuntimeException re) {
                throw re;
            }
            sent.add(order.number());
            return answer;
        }
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        jul.removeHandler(handler);
        jul.setUseParentHandlers(true);
    }

    @TempDir
    Path dir;

    FakeGateway gateway = new FakeGateway();
    FakeSender sender = new FakeSender();
    Database db;
    OrderRepository repo;
    OrderService service;
    Cart cart;
    final List<java.util.logging.LogRecord> logged = new CopyOnWriteArrayList<>();
    java.util.logging.Logger jul;
    java.util.logging.Handler handler;

    @BeforeEach
    void setUp() {
        jul = java.util.logging.Logger.getLogger("com.rigsemble.checkout.OrderService");
        jul.setUseParentHandlers(false);
        handler = new java.util.logging.Handler() {
            @Override public void publish(java.util.logging.LogRecord r) { logged.add(r); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        jul.addHandler(handler);
        db = Database.open(dir.resolve("rigsemble.db"));
        repo = new OrderRepository(db);
        service = new OrderService(repo, gateway, sender);
        cart = new Cart();
        cart.add("Vanguard", Build.starter(SampleCatalog.create()));
    }

    static CheckoutDetails details(String name) {
        return new CheckoutDetails(name, "a@example.com", "0300 1234567", DeliveryMethod.STANDARD, "12 Gulberg", "Lahore");
    }

    Order submitted() {
        return service.submit(OptionalLong.empty(), cart, details("Ali"));
    }

    Order stored(long id) {
        return repo.find(id).orElseThrow();
    }

    @Test
    void declineThenApproveLeavesOnePaidOrder() {
        Order o = submitted();
        gateway.next = PaymentResult.DECLINED;
        assertEquals(OrderStatus.PAYMENT_FAILED, service.pay(o.id()).status());
        assertEquals(OrderStatus.PAYMENT_FAILED, stored(o.id()).status());

        Order again = service.submit(OptionalLong.of(o.id()), cart, details("Ali"));
        assertEquals(o.id(), again.id());
        gateway.next = PaymentResult.APPROVED;
        assertEquals(OrderStatus.PAID, service.pay(o.id()).status());

        service.sendEmail(o.id());
        service.sendEmail(o.id());
        assertEquals(1, sender.sent.size());
        assertEquals(OrderStatus.PAID, stored(o.id()).status());
        assertEquals(EmailStatus.SENT, stored(o.id()).emailStatus());
        assertTrue(repo.find(o.id() + 1).isEmpty(), "only one order row");
    }

    @Test
    void connectionProblemStaysAwaiting() {
        Order o = submitted();
        gateway.next = PaymentResult.UNAVAILABLE;
        assertEquals(OrderStatus.AWAITING_PAYMENT, service.pay(o.id()).status());
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());

        gateway.toThrow = new IllegalStateException("socket closed");
        assertEquals(OrderStatus.AWAITING_PAYMENT, service.pay(o.id()).status());
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());
    }

    @Test
    void nullResultStaysAwaiting() {
        Order o = submitted();
        gateway.next = null;
        assertEquals(OrderStatus.AWAITING_PAYMENT, service.pay(o.id()).status());
    }

    @Test
    void connectionProblemAfterDeclineResetsToAwaiting() {
        Order o = submitted();
        gateway.next = PaymentResult.DECLINED;
        service.pay(o.id());
        gateway.next = PaymentResult.UNAVAILABLE;
        assertEquals(OrderStatus.AWAITING_PAYMENT, service.pay(o.id()).status());
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());
        gateway.next = PaymentResult.DECLINED;
        service.pay(o.id());
        gateway.toThrow = new RuntimeException("boom");
        assertEquals(OrderStatus.AWAITING_PAYMENT, service.pay(o.id()).status());
    }

    @Test
    void gatewayErrorsAreNotCaught() {
        Order o = submitted();
        gateway.errorToThrow = new AssertionError("fatal");
        assertThrows(AssertionError.class, () -> service.pay(o.id()));
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());
    }

    @Test
    void paidOrderIsNotChargedAgain() {
        Order o = submitted();
        service.pay(o.id());
        assertEquals(1, gateway.calls.size());
        Order second = service.pay(o.id());
        assertEquals(OrderStatus.PAID, second.status());
        assertEquals(1, gateway.calls.size());
    }

    @Test
    void amountAndNumberComeFromTheStoredOrder() {
        Order o = submitted();
        service.pay(o.id());
        assertEquals(o.number(), gateway.calls.get(0));
        assertEquals(o.totalPkr(), gateway.amounts.get(0));
    }

    @Test
    void payUnknownOrderThrows() {
        assertThrows(NoSuchElementException.class, () -> service.pay(999));
        assertEquals(0, gateway.calls.size());
    }

    @Test
    void resubmitUpdatesSameOrder() {
        Order o = submitted();
        CheckoutDetails changed = new CheckoutDetails("Sara", "s@example.com", "0301 7654321", DeliveryMethod.PICKUP, "", "");
        Order again = service.submit(OptionalLong.of(o.id()), cart, changed);
        assertEquals(o.id(), again.id());
        assertEquals(changed, stored(o.id()).details());
        assertEquals(0, stored(o.id()).deliveryFeePkr());
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());
        assertTrue(repo.find(o.id() + 1).isEmpty());
    }

    @Test
    void resubmitAfterDeclineGoesBackToAwaiting() {
        Order o = submitted();
        gateway.next = PaymentResult.DECLINED;
        service.pay(o.id());
        Order again = service.submit(OptionalLong.of(o.id()), cart, details("Ali"));
        assertEquals(OrderStatus.AWAITING_PAYMENT, again.status());
    }

    @Test
    void submitRefusesPaidOrder() {
        Order o = submitted();
        service.pay(o.id());
        assertThrows(IllegalStateException.class, () -> service.submit(OptionalLong.of(o.id()), cart, details("Other")));
        assertEquals("Ali", stored(o.id()).details().fullName());
        assertTrue(repo.find(o.id() + 1).isEmpty());
    }

    @Test
    void submitUnknownIdThrows() {
        assertThrows(NoSuchElementException.class, () -> service.submit(OptionalLong.of(42), cart, details("Ali")));
        assertTrue(repo.find(1).isEmpty());
    }

    @Test
    void submitRefusesEmptyCartAndBadDetailsWithoutTouchingStorage() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(OptionalLong.empty(), new Cart(), details("Ali")));
        CheckoutDetails bad = new CheckoutDetails("", "nope", "1", DeliveryMethod.STANDARD, "", "");
        assertThrows(IllegalArgumentException.class, () -> service.submit(OptionalLong.empty(), cart, bad));
        Order o = submitted();
        assertThrows(IllegalArgumentException.class, () -> service.submit(OptionalLong.of(o.id()), cart, bad));
        assertEquals("Ali", stored(o.id()).details().fullName());
        assertTrue(repo.find(o.id() + 1).isEmpty());
        assertTrue(repo.find(1).isPresent() && repo.find(2).isEmpty());
    }

    @Test
    void sendEmailRefusesUnpaidOrders() {
        Order o = submitted();
        assertThrows(IllegalStateException.class, () -> service.sendEmail(o.id()));
        gateway.next = PaymentResult.DECLINED;
        service.pay(o.id());
        assertThrows(IllegalStateException.class, () -> service.sendEmail(o.id()));
        assertEquals(0, sender.sent.size());
        assertThrows(NoSuchElementException.class, () -> service.sendEmail(999));
    }

    @Test
    void emailFailureKeepsOrderPaid() {
        Order o = submitted();
        service.pay(o.id());
        sender.failure = new IOException("smtp down");
        Order failed = service.sendEmail(o.id());
        assertEquals(EmailStatus.FAILED, failed.emailStatus());
        assertEquals(OrderStatus.PAID, failed.status());
        assertEquals(EmailStatus.FAILED, stored(o.id()).emailStatus());

        sender.failure = new IllegalArgumentException("bad address");
        assertEquals(EmailStatus.FAILED, service.sendEmail(o.id()).emailStatus());

        sender.failure = null;
        Order retried = service.sendEmail(o.id());
        assertEquals(EmailStatus.SENT, retried.emailStatus());
        assertEquals(EmailStatus.SENT, stored(o.id()).emailStatus());
        assertEquals(1, sender.sent.size());
    }

    @Test
    void outboxStatusIsKeptAndNotResent() {
        Order o = submitted();
        service.pay(o.id());
        sender.answer = EmailStatus.SAVED_TO_OUTBOX;
        assertEquals(EmailStatus.SAVED_TO_OUTBOX, service.sendEmail(o.id()).emailStatus());
        assertEquals(EmailStatus.SAVED_TO_OUTBOX, service.sendEmail(o.id()).emailStatus());
        assertEquals(1, sender.sent.size());
    }

    @Test
    void waitingEmailIsSentAfterRestart() {
        Order o = submitted();
        service.pay(o.id());
        OrderService restarted = new OrderService(new OrderRepository(Database.open(dir.resolve("rigsemble.db"))), gateway, sender);
        restarted.sendWaitingEmails();
        restarted.sendWaitingEmails();
        assertEquals(1, sender.sent.size());
        assertEquals(EmailStatus.SENT, stored(o.id()).emailStatus());
    }

    @Test
    void failedEmailIsSentOnceAfterARestartWithAWorkingSender() {
        Order o = submitted();
        service.pay(o.id());
        sender.failure = new IOException("wrong password");
        assertEquals(EmailStatus.FAILED, service.sendEmail(o.id()).emailStatus());
        assertEquals(0, sender.sent.size());

        // The app is started again, now with settings that work.
        sender.failure = null;
        OrderService restarted = new OrderService(new OrderRepository(Database.open(dir.resolve("rigsemble.db"))), gateway, sender);
        restarted.sendWaitingEmails();
        restarted.sendWaitingEmails();
        assertEquals(List.of(o.number()), sender.sent);
        assertEquals(EmailStatus.SENT, stored(o.id()).emailStatus());
    }

    @Test
    void waitingEmailsSkipUnpaidRetryFailedAndContinueAfterAFailure() {
        Order a = submitted();
        Order b = service.submit(OptionalLong.empty(), cart, details("Bela"));
        Order c = service.submit(OptionalLong.empty(), cart, details("Chaudhry"));
        Order unpaid = service.submit(OptionalLong.empty(), cart, details("Dawood"));
        service.pay(a.id());
        service.pay(b.id());
        service.pay(c.id());
        sender.failure = new IOException("down");
        service.sendEmail(a.id());   // a is now FAILED and is tried again at the next start
        sender.failure = null;
        AtomicBoolean first = new AtomicBoolean();

        // b fails with a runtime exception, c still goes out
        sender.beforeSend = () -> {
            if (first.compareAndSet(false, true)) {
                throw new IllegalStateException("first send blows up");
            }
        };
        service.sendWaitingEmails();
        assertEquals(EmailStatus.FAILED, stored(a.id()).emailStatus());
        assertEquals(EmailStatus.SENT, stored(b.id()).emailStatus());
        assertEquals(EmailStatus.SENT, stored(c.id()).emailStatus());
        assertEquals(EmailStatus.NOT_SENT, stored(unpaid.id()).emailStatus());
        assertEquals(List.of(b.number(), c.number()), sender.sent);
    }

    @Test
    void storageFailureForOneWaitingOrderDoesNotStopTheRest() throws Exception {
        Order a = submitted();
        Order b = service.submit(OptionalLong.empty(), cart, details("Bela"));
        service.pay(a.id());
        service.pay(b.id());
        // While a's email is sent, another connection holds the write lock, so saving a's result fails.
        // The lock is released before b is sent, so b's result saves normally.
        Connection[] locker = new Connection[1];
        sender.beforeSend = () -> {
            try {
                if (locker[0] == null) {
                    locker[0] = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
                    try (Statement s = locker[0].createStatement()) {
                        s.execute("BEGIN IMMEDIATE");
                    }
                } else if (!locker[0].isClosed()) {
                    locker[0].close();
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        };
        try {
            service.sendWaitingEmails();   // must not throw
        } finally {
            locker[0].close();
        }
        assertEquals(EmailStatus.NOT_SENT, stored(a.id()).emailStatus());
        assertEquals(EmailStatus.SENT, stored(b.id()).emailStatus());
        // The failure is logged with the order number and the exception class only.
        assertEquals(1, logged.size());
        java.util.logging.LogRecord record = logged.getFirst();
        String text = new java.util.logging.SimpleFormatter().formatMessage(record);
        assertEquals(java.util.logging.Level.WARNING, record.getLevel());
        assertTrue(text.contains(a.number()) && text.contains("StorageException"), text);
        assertTrue(!text.contains("example.com") && !text.contains("0300") && !text.contains("Ali"), text);
        assertEquals(null, record.getThrown());
    }

    @Test
    void twoThreadsPayingTheSameOrderChargeItOnce() throws Exception {
        Order o = submitted();
        CountDownLatch inGateway = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        gateway.beforeAnswer = () -> {
            inGateway.countDown();
            await(release);
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Order> first = pool.submit(() -> service.pay(o.id()));
            assertTrue(inGateway.await(10, TimeUnit.SECONDS));
            Thread[] second = new Thread[1];
            Future<Order> secondResult = pool.submit(() -> {
                second[0] = Thread.currentThread();
                return service.pay(o.id());
            });
            waitUntil(() -> (second[0] != null && second[0].getState() == Thread.State.BLOCKED) || gateway.calls.size() > 1);
            release.countDown();
            assertEquals(OrderStatus.PAID, first.get(10, TimeUnit.SECONDS).status());
            assertEquals(OrderStatus.PAID, secondResult.get(10, TimeUnit.SECONDS).status());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(1, gateway.calls.size());
        assertEquals(1, gateway.charged.size());
    }

    @Test
    void twoThreadsEmailingTheSameOrderSendOnce() throws Exception {
        Order o = submitted();
        service.pay(o.id());
        CountDownLatch inSend = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger entered = new AtomicInteger();
        sender.beforeSend = () -> {
            entered.incrementAndGet();
            inSend.countDown();
            await(release);
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Order> first = pool.submit(() -> service.sendEmail(o.id()));
            assertTrue(inSend.await(10, TimeUnit.SECONDS));
            Thread[] second = new Thread[1];
            Future<Order> secondResult = pool.submit(() -> {
                second[0] = Thread.currentThread();
                return service.sendEmail(o.id());
            });
            waitUntil(() -> (second[0] != null && second[0].getState() == Thread.State.BLOCKED) || entered.get() > 1);
            release.countDown();
            assertEquals(EmailStatus.SENT, first.get(10, TimeUnit.SECONDS).emailStatus());
            assertEquals(EmailStatus.SENT, secondResult.get(10, TimeUnit.SECONDS).emailStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(1, sender.sent.size());
    }

    @Test
    void submitDuringPaymentWaitsAndThenRefusesThePaidOrder() throws Exception {
        Order o = submitted();
        CountDownLatch inGateway = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        gateway.beforeAnswer = () -> {
            inGateway.countDown();
            await(release);
        };
        CheckoutDetails other = details("Someone Else");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Order> pay = pool.submit(() -> service.pay(o.id()));
            assertTrue(inGateway.await(10, TimeUnit.SECONDS));
            Thread[] submitter = new Thread[1];
            AtomicBoolean submitDone = new AtomicBoolean();
            Future<Order> submit = pool.submit(() -> {
                submitter[0] = Thread.currentThread();
                try {
                    return service.submit(OptionalLong.of(o.id()), cart, other);
                } finally {
                    submitDone.set(true);
                }
            });
            waitUntil(() -> (submitter[0] != null && submitter[0].getState() == Thread.State.BLOCKED) || submitDone.get());
            release.countDown();
            assertEquals(OrderStatus.PAID, pay.get(10, TimeUnit.SECONDS).status());
            java.util.concurrent.ExecutionException e =
                    assertThrows(java.util.concurrent.ExecutionException.class, () -> submit.get(10, TimeUnit.SECONDS));
            assertTrue(e.getCause() instanceof IllegalStateException);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals("Ali", stored(o.id()).details().fullName());
        assertEquals(OrderStatus.PAID, stored(o.id()).status());
        assertEquals(1, gateway.charged.size());
    }

    @Test
    void approvalWithFailedSaveThenChangedTotalIsNotPaidUntilTheChargedTotalIsRestored() throws Exception {
        Order o = submitted();
        long charged = o.totalPkr();
        Connection[] locker = new Connection[1];
        AtomicInteger calls = new AtomicInteger();
        gateway.beforeAnswer = () -> {
            if (calls.getAndIncrement() == 0) {
                try {
                    locker[0] = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
                    try (Statement s = locker[0].createStatement()) {
                        s.execute("BEGIN IMMEDIATE");
                    }
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        try {
            assertThrows(StorageException.class, () -> service.pay(o.id()));
        } finally {
            locker[0].close();
        }
        assertEquals(1, gateway.charged.size());

        cart.setQuantity(cart.lines().get(0).id(), 2);
        Order changed = service.submit(OptionalLong.of(o.id()), cart, details("Ali"));
        assertTrue(changed.totalPkr() != charged);
        assertEquals(OrderStatus.AWAITING_PAYMENT, service.pay(o.id()).status());
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());
        assertEquals(1, gateway.charged.size());

        cart.setQuantity(cart.lines().get(0).id(), 1);
        service.submit(OptionalLong.of(o.id()), cart, details("Ali"));
        assertEquals(OrderStatus.PAID, service.pay(o.id()).status());
        assertEquals(charged, stored(o.id()).totalPkr());
        assertEquals(1, gateway.charged.size());
    }

    @Test
    void gatewayFailuresAreLoggedWithoutDetails() {
        Order o = submitted();
        gateway.toThrow = new IllegalStateException("secret@example.com 0300 1234567");
        service.pay(o.id());
        service.pay(o.id());
        gateway.toThrow = null;
        service.pay(o.id());
        sender.failure = new IOException("a@example.com unreachable");
        service.sendEmail(o.id());
        assertEquals(3, logged.size());
        for (java.util.logging.LogRecord r : logged) {
            assertEquals(java.util.logging.Level.WARNING, r.getLevel());
            String text = new java.util.logging.SimpleFormatter().formatMessage(r);
            assertTrue(text.contains(o.number()), text);
            assertTrue(!text.contains("example.com") && !text.contains("0300"), text);
            assertEquals(null, r.getThrown());
        }
        assertTrue(new java.util.logging.SimpleFormatter().formatMessage(logged.get(0)).contains("IllegalStateException"));
        assertTrue(new java.util.logging.SimpleFormatter().formatMessage(logged.get(2)).contains("IOException"));
    }

    @Test
    void anEmailFailureReasonIsLoggedOnlyWhenTheSenderMarksItSafe() {
        Order o = submitted();
        service.pay(o.id());
        sender.failure = new com.rigsemble.notify.EmailSendException("The mail server refused the sign-in");
        service.sendEmail(o.id());
        assertEquals(1, logged.size());
        String text = new java.util.logging.SimpleFormatter().formatMessage(logged.getFirst());
        assertTrue(text.contains(o.number()) && text.contains("EmailSendException")
                && text.contains("The mail server refused the sign-in"), text);
        assertEquals(null, logged.getFirst().getThrown());

        // Any other IOException may hold a path or an address, so only its class is logged.
        logged.clear();
        sender.failure = new IOException("C:/Users/Ali/outbox/RS-000001.eml a@example.com");
        service.sendEmail(o.id());
        text = new java.util.logging.SimpleFormatter().formatMessage(logged.getFirst());
        assertTrue(text.contains("IOException") && !text.contains("Ali") && !text.contains("example.com"), text);
    }

    @Test
    void aBlockedEmailDoesNotBlockPaymentOrOtherEmails() throws Exception {
        Order paid = submitted();
        service.pay(paid.id());
        Order other = service.submit(OptionalLong.empty(), cart, details("Bela"));

        CountDownLatch inSend = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        sender.beforeSend = () -> {
            if (!first.getAndSet(false)) {
                return;
            }
            inSend.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Order> email = pool.submit(() -> service.sendEmail(paid.id()));
            assertTrue(inSend.await(10, TimeUnit.SECONDS));
            Future<Order> pay = pool.submit(() -> service.pay(other.id()));
            assertEquals(OrderStatus.PAID, pay.get(10, TimeUnit.SECONDS).status());
            // A mail server that doesn't answer for one order must not hold up the next customer's confirmation.
            Future<Order> otherEmail = pool.submit(() -> service.sendEmail(other.id()));
            assertEquals(EmailStatus.SENT, otherEmail.get(10, TimeUnit.SECONDS).emailStatus());
            assertTrue(!email.isDone());
            release.countDown();
            assertEquals(EmailStatus.SENT, email.get(10, TimeUnit.SECONDS).emailStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void approvalFollowedByFailedSaveThenRetryEndsPaidWithOneCharge() throws Exception {
        Order o = submitted();
        Connection[] locker = new Connection[1];
        AtomicInteger approvals = new AtomicInteger();
        gateway.beforeAnswer = () -> {
            if (approvals.getAndIncrement() == 0) {
                try {
                    locker[0] = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
                    try (Statement s = locker[0].createStatement()) {
                        s.execute("BEGIN IMMEDIATE");
                    }
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        try {
            assertThrows(StorageException.class, () -> service.pay(o.id()));
        } finally {
            locker[0].close();
        }
        assertEquals(OrderStatus.AWAITING_PAYMENT, stored(o.id()).status());
        assertEquals(OrderStatus.PAID, service.pay(o.id()).status());
        assertEquals(OrderStatus.PAID, stored(o.id()).status());
        assertEquals(1, gateway.charged.size());
        assertEquals(2, gateway.calls.size());
    }

    @Test
    void mockGatewayKeepsItsResultAndStaysApprovedOnceApproved() {
        MockPaymentGateway mock = new MockPaymentGateway(Duration.ZERO);
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 100));
        mock.setNextResult(PaymentResult.DECLINED);
        assertEquals(PaymentResult.DECLINED, mock.pay("RS-000002", 100));
        assertEquals(PaymentResult.DECLINED, mock.pay("RS-000002", 100));
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 100));
        mock.setNextResult(PaymentResult.UNAVAILABLE);
        assertEquals(PaymentResult.UNAVAILABLE, mock.pay("RS-000003", 100));
        mock.setNextResult(PaymentResult.APPROVED);
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000003", 100));
    }

    @Test
    void mockGatewayInterruptedReturnsUnavailableAndKeepsTheFlag() throws Exception {
        MockPaymentGateway mock = new MockPaymentGateway(Duration.ofSeconds(30));
        PaymentResult[] result = new PaymentResult[1];
        boolean[] flag = new boolean[1];
        Thread t = new Thread(() -> {
            result[0] = mock.pay("RS-000001", 100);
            flag[0] = Thread.currentThread().isInterrupted();
        });
        t.start();
        Thread.sleep(200);
        t.interrupt();
        t.join(10_000);
        assertEquals(PaymentResult.UNAVAILABLE, result[0]);
        assertTrue(flag[0]);
    }

    @Test
    void serviceUsesTheMockGatewayEndToEnd() {
        MockPaymentGateway mock = new MockPaymentGateway(Duration.ZERO);
        OrderService real = new OrderService(repo, mock, sender);
        Order o = real.submit(OptionalLong.empty(), cart, details("Ali"));
        assertSame(OrderStatus.PAID, real.pay(o.id()).status());
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(5);
        }
    }
}
