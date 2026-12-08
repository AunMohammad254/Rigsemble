package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.PurposeProfile;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppStateTest {

    private final AppState state = new AppState(Inventory.of(Builds.CATALOG, 5));

    @AfterEach
    void close() {
        state.close();
    }

    @Test
    void startsWithAnEmptyBuild() {
        assertEquals(Builds.CATALOG.all(), state.catalog().all());
        assertEquals(Build.empty(), state.getBuild());
        assertEquals(PurposeProfile.GAMING, state.getPurpose());
        assertEquals(650_000, state.getBudgetPkr());
        assertEquals(Category.CPU, state.getActiveCategory());
        assertEquals(OptionalLong.empty(), state.currentOrderId());
        assertEquals(0, state.cartItemCountProperty().get());
    }

    @Test
    void cartCountFollowsCartChanged() {
        var line = state.cart().add("Vanguard", Build.starter(Builds.CATALOG));
        state.cart().setQuantity(line.id(), 3);
        state.cartChanged();
        assertEquals(3, state.cartItemCountProperty().get());
    }

    @Test
    void remembersAndClearsTheCurrentOrder() {
        state.setCurrentOrderId(7);
        assertEquals(OptionalLong.of(7), state.currentOrderId());
        state.clearCurrentOrderId();
        assertEquals(OptionalLong.empty(), state.currentOrderId());
    }

    @Test
    void workRunsOffTheFxThreadAndSuccessReturnsToIt() throws Exception {
        CompletableFuture<String> result = new CompletableFuture<>();
        FxTest.onFx(() -> {
            state.runAsync(
                    () -> Platform.isFxApplicationThread() + " " + Thread.currentThread().isDaemon(),
                    value -> result.complete(value + " " + Platform.isFxApplicationThread()),
                    result::completeExceptionally);
            return null;
        });
        assertEquals("false true true", result.get(10, TimeUnit.SECONDS));
    }

    @Test
    void errorsReachOnErrorOnTheFxThread() throws Exception {
        IllegalStateException failure = new IllegalStateException("no database");
        CompletableFuture<Throwable> caught = new CompletableFuture<>();
        AtomicBoolean onFxThread = new AtomicBoolean();
        FxTest.onFx(() -> {
            state.runAsync(() -> {
                throw failure;
            }, value -> caught.complete(null), error -> {
                onFxThread.set(Platform.isFxApplicationThread());
                caught.complete(error);
            });
            return null;
        });
        assertSame(failure, caught.get(10, TimeUnit.SECONDS));
        assertTrue(onFxThread.get());
    }

    @Test
    void closeStopsWorkAndDropsItsCallbacks() throws Exception {
        CountDownLatch running = new CountDownLatch(1);
        CompletableFuture<Thread> stopped = new CompletableFuture<>();
        AtomicBoolean calledBack = new AtomicBoolean();
        FxTest.onFx(() -> {
            state.runAsync(() -> {
                running.countDown();
                try {
                    Thread.sleep(60_000);
                } finally {
                    stopped.complete(Thread.currentThread());
                }
                return null;
            }, value -> calledBack.set(true), error -> calledBack.set(true));
            return null;
        });
        assertTrue(running.await(10, TimeUnit.SECONDS));
        state.close();
        Thread worker = stopped.get(10, TimeUnit.SECONDS);
        worker.join(10_000);
        assertFalse(worker.isAlive());
        FxTest.onFx(() -> null);
        assertFalse(calledBack.get());
    }
}
