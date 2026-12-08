package com.rigsemble;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyTest {

    @Test
    void formatsWithCommasRegardlessOfDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
            assertEquals("PKR 519,500", Money.format(519_500));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void formatsSmallAndZeroAmounts() {
        assertEquals("PKR 0", Money.format(0));
        assertEquals("PKR 999", Money.format(999));
        assertEquals("PKR 1,000", Money.format(1_000));
    }
}
