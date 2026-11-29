package com.badminton.mes.module.wage.service;

import java.time.LocalDate;
import java.util.List;

import com.badminton.mes.module.wage.dal.entity.WageWorkRecordEntity;
import com.badminton.mes.module.wage.service.dto.WageCalculationResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 本地计件工资结算策略（默认启用，直接委托原有 {@link WageSettlementCalculator}）。
 */
@Component
@ConditionalOnProperty(prefix = "mes.wage.calc", name = "mode", havingValue = "local", matchIfMissing = true)
public class LocalWageCalculationStrategy implements WageCalculationStrategy {

    private final WageSettlementCalculator calculator;

    public LocalWageCalculationStrategy(WageSettlementCalculator calculator) {
        this.calculator = calculator;
    }

    @Override
    public WageCalculationResult calculate(Long settlementId, List<WageWorkRecordEntity> records,
                                           LocalDate periodStart, LocalDate periodEnd) {
        return calculator.calculate(settlementId, records, periodStart, periodEnd);
    }
}
