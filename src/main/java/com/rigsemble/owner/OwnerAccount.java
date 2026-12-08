package com.rigsemble.owner;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * The owner's password and the tries to guess it. Nothing outside can reset the count or end the wait: the private
 * fields change only when someone tries to sign in.
 */
public final class OwnerAccount {

    public static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_WRONG_TRIES = 5;
    static final Duration WAIT = Duration.ofSeconds(30);

    private final PasswordHash password;
    private int wrongTries;
    /** Null when there is no wait. */
    private Instant waitStarted;

    /** An account that was stored earlier. */
    public OwnerAccount(PasswordHash password, int wrongTries, Instant waitStarted) {
        this.password = Objects.requireNonNull(password, "password");
        this.wrongTries = wrongTries;
        this.waitStarted = waitStarted;
    }

    public static OwnerAccount create(char[] password) {
        if (password.length < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("The password needs at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        return new OwnerAccount(PasswordHash.of(password), 0, null);
    }

    /** After five wrong tries nothing is checked for 30 seconds, not even the right password. */
    public SignInResult signIn(char[] typed, Instant now) {
        if (waitStarted != null) {
            Duration passed = Duration.between(waitStarted, now);
            // Below zero if the computer's clock was moved back and the app restarted. Whoever can do that can also move it forward.
            if (!passed.isNegative() && passed.compareTo(WAIT) < 0) {
                return new SignInResult(SignInResult.Outcome.WAIT, Math.ceilDiv(WAIT.minus(passed).toMillis(), 1000));
            }
            waitStarted = null;
            wrongTries = 0;
        }
        if (password.matches(typed)) {
            wrongTries = 0;
            return new SignInResult(SignInResult.Outcome.OK, 0);
        }
        wrongTries++;
        if (wrongTries < MAX_WRONG_TRIES) {
            return new SignInResult(SignInResult.Outcome.WRONG, 0);
        }
        waitStarted = now;
        return new SignInResult(SignInResult.Outcome.WAIT, WAIT.toSeconds());
    }

    // For storing the account.

    public PasswordHash password() {
        return password;
    }

    public int wrongTries() {
        return wrongTries;
    }

    public Instant waitStarted() {
        return waitStarted;
    }
}
