package com.rigsemble.order;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Checks checkout details. Returns a short, fixable message per bad field, in {@link Field} order. */
public final class CheckoutValidator {

    public enum Field { FULL_NAME, EMAIL, PHONE, ADDRESS, CITY }

    private static final int NAME_MAX = 100;
    private static final int EMAIL_MAX = 254;
    private static final int ADDRESS_MAX = 300;
    private static final int CITY_MAX = 100;

    private static final Pattern LOCAL = Pattern.compile("[A-Za-z0-9_%+'-]+(\\.[A-Za-z0-9_%+'-]+)*");
    private static final Pattern LABEL = Pattern.compile("[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    private static final Pattern TLD = Pattern.compile("[A-Za-z]{2,63}|xn--[A-Za-z0-9-]{1,59}");
    private static final Pattern PHONE = Pattern.compile("(\\+92|0)3\\d{9}");
    private static final Set<String> EXPRESS_CITIES = Set.of("lahore", "karachi", "islamabad");

    private CheckoutValidator() {
    }

    /** Empty when everything is valid. */
    public static Map<Field, String> validate(CheckoutDetails d) {
        Map<Field, String> errors = new EnumMap<>(Field.class);

        String name = d.fullName();
        if (name.isEmpty()) {
            errors.put(Field.FULL_NAME, "Enter your full name");
        } else if (hasControlChars(name)) {
            errors.put(Field.FULL_NAME, "Remove line breaks and special characters from your name");
        } else if (name.length() > NAME_MAX) {
            errors.put(Field.FULL_NAME, "Shorten your name to " + NAME_MAX + " characters or fewer");
        }

        String email = d.email();
        if (email.length() > EMAIL_MAX) {
            errors.put(Field.EMAIL, "Shorten your email to " + EMAIL_MAX + " characters or fewer");
        } else if (hasControlChars(email) || !isValidEmail(email)) {
            errors.put(Field.EMAIL, "Enter an email like name@example.com");
        }

        String phone = d.phone();
        if (hasControlChars(phone) || !PHONE.matcher(phone.replace(" ", "").replace("-", "")).matches()) {
            errors.put(Field.PHONE, "Enter a mobile number like 0300 1234567");
        }

        if (d.delivery() != Delivery.PICKUP) {
            String address = d.address();
            if (address.isEmpty()) {
                errors.put(Field.ADDRESS, "Enter your delivery address");
            } else if (hasControlChars(address)) {
                errors.put(Field.ADDRESS, "Remove line breaks from the address");
            } else if (address.length() > ADDRESS_MAX) {
                errors.put(Field.ADDRESS, "Shorten the address to " + ADDRESS_MAX + " characters or fewer");
            }

            String city = d.city();
            if (city.isEmpty()) {
                errors.put(Field.CITY, "Enter your city");
            } else if (hasControlChars(city)) {
                errors.put(Field.CITY, "Remove line breaks from the city");
            } else if (city.length() > CITY_MAX) {
                errors.put(Field.CITY, "Shorten the city to " + CITY_MAX + " characters or fewer");
            } else if (d.delivery() == Delivery.EXPRESS
                    && !EXPRESS_CITIES.contains(city.toLowerCase(Locale.ROOT))) {
                errors.put(Field.CITY, "Express is only available in Lahore, Karachi and Islamabad");
            }
        }
        return errors;
    }

    private static boolean hasControlChars(String s) {
        return s.chars().anyMatch(Character::isISOControl);
    }

    /** ASCII allow-list; no regex over the whole address, so long input can't be slow. */
    private static boolean isValidEmail(String email) {
        int at = email.indexOf('@');
        if (at < 1 || at != email.lastIndexOf('@')) {
            return false;
        }
        String local = email.substring(0, at);
        String domain = email.substring(at + 1);
        if (local.length() > 64 || !LOCAL.matcher(local).matches()) {
            return false;
        }
        String[] labels = domain.split("\\.", -1);
        if (labels.length < 2) {
            return false;
        }
        for (String label : labels) {
            if (!LABEL.matcher(label).matches()) {
                return false;
            }
        }
        return TLD.matcher(labels[labels.length - 1]).matches();
    }
}
