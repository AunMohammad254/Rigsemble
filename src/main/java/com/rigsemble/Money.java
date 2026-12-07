package com.rigsemble;

import java.util.Locale;

/** Formats whole-PKR prices. */
public final class Money {

    private Money() {
    }

    public static String format(long pkr) {
        return "PKR " + String.format(Locale.US, "%,d", pkr);
    }
}
