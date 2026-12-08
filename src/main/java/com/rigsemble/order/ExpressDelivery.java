package com.rigsemble.order;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Paid next-day delivery, in three cities only. */
final class ExpressDelivery extends DeliveryMethod {

    private static final Set<String> CITIES = Set.of("lahore", "karachi", "islamabad");

    ExpressDelivery() {
        super("EXPRESS", "Express", "Next day · LHE / KHI / ISB");
    }

    @Override
    public long feePkr() {
        return 1500;
    }

    @Override
    public Optional<String> cityProblem(String city) {
        return CITIES.contains(city.strip().toLowerCase(Locale.ROOT)) ? Optional.empty()
                : Optional.of("Express is only available in Lahore, Karachi and Islamabad");
    }
}
