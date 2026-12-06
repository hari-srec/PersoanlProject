package com.bakeflow.shared.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void roundsHalfUpToTwoDecimals() {
        assertThat(Money.round(new BigDecimal("12.345"))).isEqualTo(new BigDecimal("12.35"));
        assertThat(Money.round(new BigDecimal("12.344"))).isEqualTo(new BigDecimal("12.34"));
    }

    @Test
    void parsesStringsToScaleTwo() {
        assertThat(Money.of("180")).isEqualTo(new BigDecimal("180.00"));
        assertThat(Money.ZERO).isEqualTo(new BigDecimal("0.00"));
    }
}
