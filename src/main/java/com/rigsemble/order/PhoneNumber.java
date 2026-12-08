package com.rigsemble.order;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Pakistani mobile number. However it was typed, the same number is always equal: the digits are kept in one private
 * form and nothing else can create one.
 */
public final class PhoneNumber {

    private static final Pattern MOBILE = Pattern.compile("(?:\\+92|0)(3\\d{9})");

    private final String digits;

    private PhoneNumber(String digits) {
        this.digits = digits;
    }

    /** Accepts 0300 1234567 and +92 300 1234567, with or without spaces and dashes. Empty for anything else. */
    public static Optional<PhoneNumber> parse(String typed) {
        Matcher mobile = MOBILE.matcher(typed.replace(" ", "").replace("-", ""));
        return mobile.matches() ? Optional.of(new PhoneNumber(mobile.group(1))) : Optional.empty();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PhoneNumber phone && digits.equals(phone.digits);
    }

    @Override
    public int hashCode() {
        return digits.hashCode();
    }

    /** Hidden, so that a customer's number can't end up in a log. */
    @Override
    public String toString() {
        return "PhoneNumber";
    }
}
