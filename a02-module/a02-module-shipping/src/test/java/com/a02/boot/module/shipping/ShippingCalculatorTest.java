package com.a02.boot.module.shipping;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShippingCalculatorTest {

    private final ShippingCalculator calculator = new ShippingCalculator();

    @ParameterizedTest
    @CsvSource({
            "0.01,  1,  800",
            "1.00,  1,  800",
            "1.001, 2, 1000",
            "2,     2, 1000",
            "30,   30, 6600"
    })
    void roundsUpOnlyPartialKilograms(BigDecimal weightKg, int billableKg, int feeFen) {
        var quote = calculator.quote(weightKg);
        assertEquals(billableKg, quote.billableKg());
        assertEquals(feeFen, quote.feeFen());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-1", "0", "30.001"})
    void enforcesWeightRangeWithoutWebValidation(BigDecimal weightKg) {
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(weightKg));
    }
}
