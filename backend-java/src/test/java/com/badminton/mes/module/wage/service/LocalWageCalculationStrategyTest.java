package com.badminton.mes.module.wage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.badminton.mes.module.wage.service.dto.WageCalculationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalWageCalculationStrategyTest {

    @Test
    @DisplayName("LocalWageCalculationStrategy 透传委托 WageSettlementCalculator 计算")
    void delegatesToWageSettlementCalculator() {
        WageSettlementCalculator calculator = mock(WageSettlementCalculator.class);
        LocalWageCalculationStrategy strategy = new LocalWageCalculationStrategy(calculator);

        LocalDate start = LocalDate.of(2026, 11, 1);
        LocalDate end = LocalDate.of(2026, 11, 30);
        WageCalculationResult expected = new WageCalculationResult(List.of(), BigDecimal.TEN, BigDecimal.ZERO, 10_000L);
        when(calculator.calculate(99L, List.of(), start, end)).thenReturn(expected);

        WageCalculationResult actual = strategy.calculate(99L, List.of(), start, end);
        assertThat(actual).isSameAs(expected);
        verify(calculator).calculate(99L, List.of(), start, end);
    }
}
