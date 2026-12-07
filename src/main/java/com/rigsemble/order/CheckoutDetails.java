package com.rigsemble.order;

import java.util.Objects;

/** What the customer typed at checkout. Text is trimmed and never null; pickup keeps no address or city. */
public record CheckoutDetails(String fullName, String email, String phone, Delivery delivery, String address, String city) {

    public CheckoutDetails {
        Objects.requireNonNull(delivery, "delivery");
        fullName = clean(fullName);
        email = clean(email);
        phone = clean(phone);
        address = delivery == Delivery.PICKUP ? "" : clean(address);
        city = delivery == Delivery.PICKUP ? "" : clean(city);

    }

    private static String clean(String s) {
        return s == null ? "" : s.strip();
    }
}
