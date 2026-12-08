package com.rigsemble.owner;

import com.rigsemble.owner.SignInResult.Outcome;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OwnerSessionTest {

    private static final char[] PASSWORD = "open sesame".toCharArray();

    /** Keeps the account in memory. */
    private static final class MemoryStore implements OwnerStore {
        private OwnerAccount account;

        @Override
        public Optional<OwnerAccount> load() {
            return Optional.ofNullable(account);
        }

        @Override
        public void save(OwnerAccount account) {
            this.account = account;
        }
    }

    private Instant now = Instant.parse("2026-12-08T10:00:00Z");
    private final MemoryStore store = new MemoryStore();
    private long nanos;
    private final OwnerSession session = new OwnerSession(store, () -> now, () -> nanos);

    private void pass(Duration time) {
        now = now.plus(time);
    }

    @Test
    void theFirstPasswordSignsInAndCannotBeReplaced() {
        assertFalse(session.hasAccount());
        session.create(PASSWORD);
        assertTrue(session.hasAccount());
        assertTrue(session.isSignedIn());
        assertThrows(IllegalStateException.class, () -> session.create("another one".toCharArray()));
    }

    @Test
    void signsInAndOut() {
        session.create(PASSWORD);
        session.signOut();
        assertFalse(session.isSignedIn());
        assertEquals(Outcome.WRONG, session.signIn("wrong one".toCharArray()).outcome());
        assertEquals(1, store.account.wrongTries(), "saved at once");
        assertFalse(session.isSignedIn());
        assertEquals(Outcome.OK, session.signIn(PASSWORD).outcome());
        assertTrue(session.isSignedIn());
    }

    @Test
    void theWaitNeverTakesLongerThanThirtySecondsOfRealTime() {
        session.create(PASSWORD);
        session.signOut();
        for (int i = 0; i < 5; i++) {
            session.signIn("wrong one".toCharArray());
        }
        // 29 seconds pass, but the computer's clock is set back by 28.
        nanos += Duration.ofSeconds(29).toNanos();
        pass(Duration.ofSeconds(1));
        assertEquals(new SignInResult(Outcome.WAIT, 1), session.signIn(PASSWORD));
        nanos += Duration.ofSeconds(1).toNanos();
        assertEquals(Outcome.OK, session.signIn(PASSWORD).outcome());
    }

    @Test
    void tenMinutesWithoutUseSignOut() {
        session.create(PASSWORD);
        pass(Duration.ofMinutes(9));
        session.used();
        pass(Duration.ofMinutes(9));
        assertTrue(session.isSignedIn());
        pass(Duration.ofMinutes(1));
        session.used();
        assertFalse(session.isSignedIn(), "using it too late doesn't count");
        session.used();
        assertFalse(session.isSignedIn());
    }

    @Test
    void aClockThatIsMovedBackDoesNotKeepTheOwnerSignedInForLonger() {
        session.create(PASSWORD);
        pass(Duration.ofHours(-5));
        assertTrue(session.isSignedIn());
        pass(Duration.ofMinutes(10));
        assertFalse(session.isSignedIn());
    }
}
