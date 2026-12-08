package com.rigsemble.owner;

import com.rigsemble.owner.SignInResult.Outcome;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OwnerAccountTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    private final OwnerAccount account = OwnerAccount.create(right());

    private static char[] right() {
        return "open sesame".toCharArray();
    }

    private static char[] wrong() {
        return "open barley".toCharArray();
    }

    private void fiveWrongTries() {
        for (int i = 0; i < 4; i++) {
            assertEquals(Outcome.WRONG, account.signIn(wrong(), NOW).outcome());
        }
        assertEquals(new SignInResult(Outcome.WAIT, 30), account.signIn(wrong(), NOW));
    }

    @Test
    void needsEightCharacters() {
        assertThrows(IllegalArgumentException.class, () -> OwnerAccount.create("1234567".toCharArray()));
        assertEquals(Outcome.OK, OwnerAccount.create("12345678".toCharArray()).signIn("12345678".toCharArray(), NOW).outcome());
    }

    @Test
    void theFifthWrongTryStartsAWait() {
        fiveWrongTries();
        assertEquals(new SignInResult(Outcome.WAIT, 20), account.signIn(right(), NOW.plusSeconds(10)), "even with the right one");
        assertEquals(new SignInResult(Outcome.WAIT, 1), account.signIn(right(), NOW.plusMillis(29_001)));
        assertEquals(Outcome.OK, account.signIn(right(), NOW.plusSeconds(30)).outcome());
    }

    @Test
    void afterTheWaitThereAreFiveNewTries() {
        fiveWrongTries();
        for (int i = 0; i < 4; i++) {
            assertEquals(Outcome.WRONG, account.signIn(wrong(), NOW.plusSeconds(31)).outcome());
        }
        assertEquals(Outcome.WAIT, account.signIn(wrong(), NOW.plusSeconds(31)).outcome());
    }

    @Test
    void theWaitSurvivesARestart() {
        fiveWrongTries();
        OwnerAccount reopened = new OwnerAccount(account.password(), account.wrongTries(), account.waitStarted());
        assertEquals(new SignInResult(Outcome.WAIT, 25), reopened.signIn(right(), NOW.plusSeconds(5)));
    }

    @Test
    void aClockThatIsMovedBackNeverMakesTheWaitLonger() {
        fiveWrongTries();
        for (long back : new long[] {1, 20, 3600, 400L * 24 * 3600}) {
            OwnerAccount same = new OwnerAccount(account.password(), account.wrongTries(), account.waitStarted());
            assertEquals(Outcome.OK, same.signIn(right(), NOW.minusSeconds(back)).outcome());
        }
    }

    @Test
    void theRightPasswordResetsTheCount() {
        for (int i = 0; i < 4; i++) {
            account.signIn(wrong(), NOW);
        }
        assertEquals(Outcome.OK, account.signIn(right(), NOW).outcome());
        assertEquals(0, account.wrongTries());
        assertEquals(Outcome.WRONG, account.signIn(wrong(), NOW).outcome());
    }

    @Test
    void theSamePasswordGetsADifferentHashEachTime() {
        PasswordHash first = PasswordHash.of(right());
        PasswordHash second = PasswordHash.of(right());
        assertEquals(16, first.salt().length);
        assertEquals(32, first.hash().length);
        assertEquals(600_000, first.rounds());
        assertFalse(Arrays.equals(first.salt(), second.salt()));
        assertFalse(Arrays.equals(first.hash(), second.hash()));
        assertTrue(new PasswordHash(first.salt(), first.hash(), first.rounds()).matches(right()));
        assertFalse(first.matches(wrong()));
        // What it gives away is a copy.
        first.hash()[0]++;
        assertTrue(first.matches(right()));
        assertFalse(first.toString().contains("sesame"));
    }
}
