package com.rigsemble.order;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhoneNumberTest {

    @ParameterizedTest
    @ValueSource(strings = {"03001234567", "0300 1234567", "0300-1234567", "+923001234567", "+92 300 1234567",
            "  +92 300-123 4567 "})
    void everyStyleOfOneNumberIsEqual(String typed) {
        PhoneNumber expected = PhoneNumber.parse("03001234567").orElseThrow();
        assertEquals(expected, PhoneNumber.parse(typed).orElseThrow());
        assertEquals(expected.hashCode(), PhoneNumber.parse(typed).orElseThrow().hashCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0300", "04212345678", "+1 300 1234567", "030012345678", "0300\n1234567", "phone"})
    void refusesWhatIsNotAMobileNumber(String typed) {
        assertTrue(PhoneNumber.parse(typed).isEmpty());
    }

    @Test
    void differentNumbersAreNotEqual() {
        assertNotEquals(PhoneNumber.parse("03001234567"), PhoneNumber.parse("03001234568"));
    }
}
