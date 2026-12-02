package com.importadora.repuestos.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Regla §4 (ajustada en V3): el costo puede venir en USD o en Bs.
 *   USD: precio = costo * tasa * (1 + porcentaje/100)
 *   BOB: precio = costo * (1 + porcentaje/100)   [la tasa no aplica]
 */
class PriceCalculatorTest {

    private final PriceCalculator calculator = new PriceCalculator();

    @Test
    void appliesAdditionPercentageAndRate() {
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("10"), new BigDecimal("6.96"), new BigDecimal("20"));

        assertThat(price).isEqualByComparingTo("83.52");
    }

    @Test
    void roundsHalfUpToTwoDecimals() {
        // 3 * 6.96 * 1.10 = 22.968 -> 22.97
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("3"), new BigDecimal("6.96"), new BigDecimal("10"));

        assertThat(price).isEqualByComparingTo("22.97");
    }

    @Test
    void zeroAdditionIsCostTimesRate() {
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("10"), new BigDecimal("6.96"), BigDecimal.ZERO);

        assertThat(price).isEqualByComparingTo("69.60");
    }

    @Test
    void alwaysReturnsTwoDecimals() {
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("2"), new BigDecimal("3"), BigDecimal.ZERO);

        assertThat(price.scale()).isEqualTo(2);
        assertThat(price).isEqualByComparingTo("6.00");
    }

    @Test
    void percentIsNotAFraction() {
        // 20 debe significar 20 %, no 2000 %.
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("100"), new BigDecimal("1"), new BigDecimal("20"));

        assertThat(price).isEqualByComparingTo("120.00");
    }

    /** Perfiles de docs/: el precio del proveedor ya esta en Bs. */
    @Test
    void bobIgnoresExchangeRate() {
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("56.70"), new BigDecimal("6.96"), new BigDecimal("20"),
                PriceCalculator.BOB);

        assertThat(price).isEqualByComparingTo("68.04");
    }

    @Test
    void usdCurrencyMultipliesByRate() {
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("10"), new BigDecimal("6.96"), new BigDecimal("20"),
                PriceCalculator.USD);

        assertThat(price).isEqualByComparingTo("83.52");
    }

    @Test
    void bobWithZeroAdditionIsTheCost() {
        BigDecimal price = calculator.salePriceBs(
                new BigDecimal("12.345"), new BigDecimal("6.96"), BigDecimal.ZERO,
                PriceCalculator.BOB);

        assertThat(price).isEqualByComparingTo("12.35");
    }
}
