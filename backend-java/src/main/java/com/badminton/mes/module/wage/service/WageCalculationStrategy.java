package com.badminton.mes.module.wage.service;

import java.time.LocalDate;
import java.util.List;

import com.badminton.mes.module.wage.dal.entity.WageWorkRecordEntity;
import com.badminton.mes.module.wage.service.dto.WageCalculationResult;

/**
 * 计件工资结算计算策略接口（支持本地计算与后续 RMI 远程计算切换，冻结 WageSettlementServiceImpl 边界）。
 */
public interface WageCalculationStrategy {

    /**
     * 按生效规则计算已锁定报工快照的结算明细和批次合计。
     *
     * @param settlementId 结算主键
     * @param records      已悲观锁定且未被占用的报工
     * @param periodStart  周期开始日期
     * @param periodEnd    周期结束日期
     * @return 计算结果
     */
    WageCalculationResult calculate(Long settlementId, List<WageWorkRecordEntity> records,
                                    LocalDate periodStart, LocalDate periodEnd);
}
