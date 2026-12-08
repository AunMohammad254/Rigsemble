package com.rigsemble.payment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Timeout(30)
class MockPaymentGatewayTest {

    private final MockPaymentGateway mock = new MockPaymentGateway(Duration.ZERO);

    @Test
    void sameNumberAndAmountStaysApprovedEvenAfterTheResultChanges() {
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 100));
        mock.setNextResult(PaymentResult.DECLINED);
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 100));
    }

    @Test
    void chargedNumberWithADifferentAmountThrowsAndIsNeverApproved() {
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 100));
        assertThrows(IllegalStateException.class, () -> mock.pay("RS-000001", 200));
        mock.setNextResult(PaymentResult.APPROVED);
        assertThrows(IllegalStateException.class, () -> mock.pay("RS-000001", 200));
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 100));
    }

    @Test
    void declinedNumberMayBeTriedAgainWithANewAmount() {
        mock.setNextResult(PaymentResult.DECLINED);
        assertEquals(PaymentResult.DECLINED, mock.pay("RS-000001", 100));
        assertEquals(PaymentResult.DECLINED, mock.pay("RS-000001", 100));
        mock.setNextResult(PaymentResult.UNAVAILABLE);
        assertEquals(PaymentResult.UNAVAILABLE, mock.pay("RS-000001", 150));
        mock.setNextResult(PaymentResult.APPROVED);
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 200));
        assertEquals(PaymentResult.APPROVED, mock.pay("RS-000001", 200));
        assertThrows(IllegalStateException.class, () -> mock.pay("RS-000001", 100));
    }

    @Test
    void keepsItsChosenResultForNewNumbers() {
        mock.setNextResult(PaymentResult.DECLINED);
        assertEquals(PaymentResult.DECLINED, mock.pay("RS-000002", 100));
        assertEquals(PaymentResult.DECLINED, mock.pay("RS-000003", 100));
    }

    @Test
    void concurrentCallsForOneNumberWithDifferentAmountsApproveOnlyOne() throws Exception {
        MockPaymentGateway slow = new MockPaymentGateway(Duration.ofMillis(50));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<PaymentResult>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                long amount = 100 + i;
                Callable<PaymentResult> job = () -> {
                    start.await();
                    try {
                        return slow.pay("RS-000001", amount);
                    } catch (IllegalStateException e) {
                        return null;
                    }
                };
                futures.add(pool.submit(job));
            }
            start.countDown();
            int approved = 0;
            for (Future<PaymentResult> f : futures) {
                if (f.get(10, TimeUnit.SECONDS) == PaymentResult.APPROVED) {
                    approved++;
                }
            }
            assertEquals(1, approved);
        } finally {
            pool.shutdownNow();
        }
    }
}
