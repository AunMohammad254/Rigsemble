package com.rigsemble.owner;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Whether the owner is signed in. It ends by itself after ten minutes without use, and with the app. Creating an
 * account and signing in are slow, so call those in the background.
 */
public final class OwnerSession {

    private static final Duration IDLE_LIMIT = Duration.ofMinutes(10);

    private final OwnerStore store;
    private final InstantSource clock;
    /** One try at a time, so that tries made together all count. */
    private final Object signInLock = new Object();
    private final LongSupplier timer;
    /** The wait that is being timed, or null, and what the timer said when it started. Used with signInLock. */
    private Instant timedWait;
    private long timedFrom;
    /** Null while signed out. */
    private Instant lastUsed;

    public OwnerSession(OwnerStore store, InstantSource clock) {
        this(store, clock, System::nanoTime);
    }

    /** @param timer counts nanoseconds and, unlike the clock, can't be changed by anyone */
    OwnerSession(OwnerStore store, InstantSource clock, LongSupplier timer) {
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.timer = Objects.requireNonNull(timer, "timer");
    }

    public boolean hasAccount() {
        return store.load().isPresent();
    }

    /** Sets the first password and signs in. */
    public void create(char[] password) {
        synchronized (signInLock) {
            if (hasAccount()) {
                throw new IllegalStateException("The owner already has a password");
            }
            store.save(OwnerAccount.create(password));
            start();
        }
    }

    public SignInResult signIn(char[] password) {
        synchronized (signInLock) {
            OwnerAccount account = store.load().orElseThrow(() -> new NoSuchElementException("There is no owner yet"));
            SignInResult result = account.signIn(password, now(account));
            // Saved before the answer is given, so closing the app doesn't give new tries.
            store.save(account);
            if (result.outcome() == SignInResult.Outcome.OK) {
                start();
            } else if (result.outcome() == SignInResult.Outcome.WAIT && !account.waitStarted().equals(timedWait)) {
                timedWait = account.waitStarted();
                timedFrom = timer.getAsLong() - OwnerAccount.WAIT.minusSeconds(result.waitSeconds()).toNanos();
            }
            return result;
        }
    }

    /** The time, or a later one if the timer shows that the computer's clock was set back during the wait. */
    private Instant now(OwnerAccount account) {
        Instant now = clock.instant();
        if (timedWait == null || !timedWait.equals(account.waitStarted())) {
            return now;
        }
        Instant timed = timedWait.plusNanos(timer.getAsLong() - timedFrom);
        return timed.isAfter(now) ? timed : now;
    }

    public synchronized void signOut() {
        lastUsed = null;
    }

    public synchronized boolean isSignedIn() {
        if (lastUsed == null) {
            return false;
        }
        Instant now = clock.instant();
        if (now.isBefore(lastUsed)) {
            // The computer's clock was moved back. Count from there, or the ten minutes would take longer.
            lastUsed = now;
        } else if (Duration.between(lastUsed, now).compareTo(IDLE_LIMIT) >= 0) {
            lastUsed = null;
        }
        return lastUsed != null;
    }

    /** Call it whenever the mouse or keyboard is used. */
    public synchronized void used() {
        if (isSignedIn()) {
            lastUsed = clock.instant();
        }
    }

    private synchronized void start() {
        lastUsed = clock.instant();
    }
}
