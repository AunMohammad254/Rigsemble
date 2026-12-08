package com.rigsemble.ui;

import java.util.Optional;

/** A text field for a whole number. "235,000" and "2.5" are refused, because guessing what was meant could be wrong. */
final class NumberField extends FormField {

    private static final long MAX_PRICE_PKR = 99_999_999;
    private static final int MAX_STOCK = 99_999;

    private final long min;
    private final long max;
    private final String problem;

    private NumberField(String id, String name, String example, long min, long max, String problem) {
        super(id, name, example);
        this.min = min;
        this.max = max;
        this.problem = problem;
    }

    NumberField(String id, String name, String example, int min, int max) {
        this(id, name, example, min, max, "Enter a whole number from " + min + " to " + max);
    }

    static NumberField price() {
        return new NumberField("PRICE", "Price in PKR", "235000", 1, MAX_PRICE_PKR,
                "Enter a whole number above 0, with digits only");
    }

    static NumberField stock() {
        return new NumberField("STOCK", "In stock", "10", 0, MAX_STOCK, "Enter a whole number, 0 or more");
    }

    @Override
    protected Optional<String> problem() {
        // At most 9 digits, so that it always fits in an int.
        boolean right = text().matches("[0-9]{1,9}") && Long.parseLong(text()) >= min && Long.parseLong(text()) <= max;
        return right ? Optional.empty() : Optional.of(problem);
    }

    /** Only after {@link #check()} said it is right. */
    int value() {
        return Integer.parseInt(text());
    }

    void setValue(long value) {
        input().setText(String.valueOf(value));
    }
}
