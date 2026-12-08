package com.rigsemble.order;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryMethodTest {

    @Test
    void eachMethodKnowsItsFee() {
        assertEquals(List.of(0L, 1500L, 0L), DeliveryMethod.all().stream().map(DeliveryMethod::feePkr).toList());
    }

    @Test
    void onlyExpressLimitsTheCity() {
        assertEquals(Optional.of("Express is only available in Lahore, Karachi and Islamabad"),
                DeliveryMethod.EXPRESS.cityProblem("Multan"));
        assertEquals(Optional.empty(), DeliveryMethod.EXPRESS.cityProblem("lahore"));
        assertEquals(Optional.empty(), DeliveryMethod.STANDARD.cityProblem("Multan"));
    }

    @Test
    void onlyPickupNeedsNoAddress() {
        assertTrue(DeliveryMethod.STANDARD.needsAddress());
        assertTrue(DeliveryMethod.EXPRESS.needsAddress());
        assertFalse(DeliveryMethod.PICKUP.needsAddress());
    }

    @Test
    void savedCodesFindTheSameMethodAgain() {
        assertEquals(List.of("STANDARD", "EXPRESS", "PICKUP"), DeliveryMethod.all().stream().map(DeliveryMethod::code).toList());
        for (DeliveryMethod method : DeliveryMethod.all()) {
            assertSame(method, DeliveryMethod.fromCode(method.code()));
        }
        assertThrows(IllegalArgumentException.class, () -> DeliveryMethod.fromCode("DRONE"));
    }
}
