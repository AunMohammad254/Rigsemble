package com.rigsemble.order;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.rigsemble.order.CheckoutValidator.Field.ADDRESS;
import static com.rigsemble.order.CheckoutValidator.Field.CITY;
import static com.rigsemble.order.CheckoutValidator.Field.EMAIL;
import static com.rigsemble.order.CheckoutValidator.Field.FULL_NAME;
import static com.rigsemble.order.CheckoutValidator.Field.PHONE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckoutValidatorTest {

    private static CheckoutDetails details(String name, String email, String phone, DeliveryMethod d, String address, String city) {
        return new CheckoutDetails(name, email, phone, d, address, city);
    }

    private static CheckoutDetails valid() {
        return details("Ayesha Khan", "ayesha@example.com", "0300 1234567", DeliveryMethod.STANDARD, "12 Mall Road", "Multan");
    }

    private static Map<CheckoutValidator.Field, String> check(CheckoutDetails d) {
        return CheckoutValidator.validate(d);
    }

    @Test
    void validDetailsHaveNoErrors() {
        assertTrue(check(valid()).isEmpty());
    }

    @Test
    void pickupNeedsNoAddressOrCity() {
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).isEmpty());
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.PICKUP, null, null)).isEmpty());
    }

    @Test
    void standardNeedsAddressAndCity() {
        var errors = check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.STANDARD, "", "  "));
        assertEquals(List.of(ADDRESS, CITY), List.copyOf(errors.keySet()));
    }

    @Test
    void expressAcceptsLowercaseLahoreAndRejectsMultan() {
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.EXPRESS, "1 Road", "lahore")).isEmpty());
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.EXPRESS, "1 Road", " KARACHI ")).isEmpty());
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.EXPRESS, "1 Road", "Islamabad")).isEmpty());
        var errors = check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.EXPRESS, "1 Road", "Multan"));
        assertEquals("Express is only available in Lahore, Karachi and Islamabad", errors.get(CITY));
        assertEquals(1, errors.size());
    }

    @Test
    void phoneStylesPass() {
        for (String p : List.of("0300 1234567", "0300-1234567", "+92 300 1234567", "03001234567")) {
            assertFalse(check(details("Ali", "a@b.com", p, DeliveryMethod.PICKUP, "", "")).containsKey(PHONE), p);
        }
    }

    @Test
    void badPhonesFail() {
        for (String p : List.of("12345", "", "0400 1234567", "0300 12345678", "+92 0300 1234567", "0300\n1234567")) {
            assertTrue(check(details("Ali", "a@b.com", p, DeliveryMethod.PICKUP, "", "")).containsKey(PHONE), p);
        }
    }

    @Test
    void badEmailsFail() {
        for (String e : List.of("a@b", "", "no-at.com", "a b@c.com", "a@b.com\nBcc: x@y.com", "a@@b.com", "@b.com")) {
            var errors = check(details("Ali", e, "03001234567", DeliveryMethod.PICKUP, "", ""));
            assertEquals("Enter an email like name@example.com", errors.get(EMAIL), e);
        }
    }

    @Test
    void nameAcceptsAnyLettersButRejectsControlCharsAndBlank() {
        assertTrue(check(details("علی احمد", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).isEmpty());
        assertTrue(check(details("Zoë O'Brien-Smith", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).isEmpty());
        assertTrue(check(details("", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(FULL_NAME));
        assertTrue(check(details("Al\ni", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(FULL_NAME));
        assertTrue(check(details("Al\ti", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(FULL_NAME));
    }

    @Test
    void lengthLimits() {
        assertTrue(check(details("a".repeat(100), "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).isEmpty());
        assertTrue(check(details("a".repeat(101), "a@b.com", "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(FULL_NAME));
        String longEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "e".repeat(62);
        assertEquals(255, longEmail.length());
        assertTrue(check(details("Ali", longEmail, "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(EMAIL));
        String okEmail = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "e".repeat(61);
        assertEquals(254, okEmail.length());
        assertFalse(check(details("Ali", okEmail, "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(EMAIL));
        assertFalse(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.STANDARD, "x".repeat(300), "Multan")).containsKey(ADDRESS));
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.STANDARD, "x".repeat(301), "Multan")).containsKey(ADDRESS));
        assertTrue(check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.STANDARD, "x", "c".repeat(101))).containsKey(CITY));
    }

    @Test
    void addressAndCityRejectLineBreaks() {
        var errors = check(details("Ali", "a@b.com", "03001234567", DeliveryMethod.STANDARD, "1 Road\nFlat 2", "Mul\rtan"));
        assertEquals(List.of(ADDRESS, CITY), List.copyOf(errors.keySet()));
    }

    @Test
    void errorsAreInFieldOrder() {
        var errors = check(details("", "x", "1", DeliveryMethod.STANDARD, "", ""));
        assertEquals(List.of(FULL_NAME, EMAIL, PHONE, ADDRESS, CITY), List.copyOf(errors.keySet()));
    }

    @Test
    void nullsBecomeEmptyAndTextIsTrimmed() {
        CheckoutDetails d = new CheckoutDetails(null, "  a@b.com ", null, DeliveryMethod.PICKUP, null, null);
        assertEquals("", d.fullName());
        assertEquals("a@b.com", d.email());
        assertEquals("", d.phone());
        assertEquals("", d.address());
        assertEquals("", d.city());
    }

    @Test
    void deliveryLabelsNotesAndFees() {
        assertEquals("Standard", DeliveryMethod.STANDARD.label());
        assertEquals("3–5 days, nationwide", DeliveryMethod.STANDARD.note());
        assertEquals("Express", DeliveryMethod.EXPRESS.label());
        assertEquals("Next day · LHE / KHI / ISB", DeliveryMethod.EXPRESS.note());
        assertEquals("Store pickup", DeliveryMethod.PICKUP.label());
        assertEquals("Hafeez Centre, Lahore", DeliveryMethod.PICKUP.note());
        assertEquals(1500, DeliveryMethod.EXPRESS.feePkr());
        assertEquals(0, DeliveryMethod.STANDARD.feePkr());
        assertEquals(0, DeliveryMethod.PICKUP.feePkr());
    }

    @Test
    void emailAllowListRejectsRecipientAndHeaderTricks() {
        for (String e : List.of("a,evil@x.com", "x@y.com,z.com", "a;b@x.com", "<a@b.com>", "\"a\"@b.com", "a(b)@x.com",
                "a\u2028b@x.com", "a\u2029b@x.com", "a\u00a0b@x.com", "a\u200bb@x.com", "a\u202eb@x.com",
                "a@b.\u2028com", "a@b.--", "a@-b.com", "a@b-.com", "a@b.c", "a@b.c0m", "a@b..com",
                ".a@b.com", "a.@b.com", "a..b@b.com", "a@" + "x".repeat(64) + ".com", "a@b.xn--",
                "a".repeat(65) + "@b.com", "\u00e9@b.com", "a@b\u00fccher.com")) {
            assertEquals("Enter an email like name@example.com",
                    check(details("Ali", e, "03001234567", DeliveryMethod.PICKUP, "", "")).get(EMAIL), e);
        }
    }

    @Test
    void emailAllowListAcceptsNormalAddresses() {
        for (String e : List.of("name@example.com", "first.last+tag@mail.example.co.uk", "o'brien@example.com",
                "a@xn--bcher-kva.example", "a@b.xn--p1ai", "a_b%c-d@x-y.org", "a".repeat(64) + "@b.com")) {
            assertFalse(check(details("Ali", e, "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(EMAIL), e);
        }
    }

    @Test
    void longEmailLikeInputIsRejectedQuickly() {
        String evil = "a.".repeat(120) + "!@" + "b.".repeat(10);
        long start = System.nanoTime();
        assertTrue(check(details("Ali", evil, "03001234567", DeliveryMethod.PICKUP, "", "")).containsKey(EMAIL));
        assertTrue((System.nanoTime() - start) < 500_000_000L);
    }

    @Test
    void pickupDropsAddressAndCity() {
        CheckoutDetails d = details("Ali", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "x\ny".repeat(500), "Mul\ttan");
        assertEquals("", d.address());
        assertEquals("", d.city());
        assertTrue(check(d).isEmpty());
        assertEquals("1 Road", details("Ali", "a@b.com", "03001234567", DeliveryMethod.STANDARD, "1 Road", "Multan").address());
    }
}
