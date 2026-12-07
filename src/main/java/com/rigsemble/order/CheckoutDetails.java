package com.rigsemble.order;

import java.util.Objects;

/** What the customer typed at checkout. Text is trimmed and never null. */
public record CheckoutDetails(String fullName, String email, String phone, Delivery delivery, String address, String city) {

    public CheckoutDetails {
        fullName = clean(fullName);
        email = clean(email);
        phone = clean(phone);
        address = clean(address);
        city = clean(city);
        Objects.requireNonNull(delivery, "delivery");
    }

    private static String clean(String s) {
        return s == null ? "" : s.strip();
    }
}
