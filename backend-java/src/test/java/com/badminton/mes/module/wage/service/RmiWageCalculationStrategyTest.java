package com.badminton.mes.module.wage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.rmi.RemoteException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.badminton.mes.common.exception.ServiceException;
import com.badminton.mes.module.wage.dal.entity.WageWorkRecordEntity;
import com.badminton.mes.module.wage.service.dto.WageCalculationResult;
import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;
import com.badminton.mes.rmi.api.RmiWageCalculationResponseDTO;
import com.badminton.mes.rmi.api.RmiWageDetailDTO;
import com.badminton.mes.rmi.api.RmiWorkRecordDTO;
import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RmiWageCalculationStrategyTest {

    @Test
    @DisplayName("RmiWageCalculationStrategy 通过动态代理完成远程计算并精确映射明细与合计")
    void mapsRemoteCalculationResultCorrectly() {
        WageCalculationRemoteService fakeStub = new WageCalculationRemoteService() {
            @Override
            public RmiWageCalculationResponseDTO calculatePieceRate(
                    Long settlementId, List<RmiWorkRecordDTO> records, LocalDate periodStart, LocalDate periodEnd) {
                RmiWageDetailDTO detail = new RmiWageDetailDTO();
                detail.setSettlementId(settlementId);
                detail.setWorkRecordId(records.get(0).getWorkRecordId());
                detail.setRuleId(2L);
                detail.setEmployeeId(records.get(0).getEmployeeId());
                detail.setWorkDate(records.get(0).getWorkDate());
                detail.setWorkOrderId(records.get(0).getWorkOrderId());
                detail.setProcessId(records.get(0).getProcessId());
                detail.setProductId(records.get(0).getProductId());
                detail.setQualifiedQuantity(records.get(0).getQualifiedQuantity());
                detail.setDefectQuantity(records.get(0).getDefectQuantity());
                detail.setUnitPriceBasis(25_000L);
                detail.setDefectDeductionRate(1_000);
                detail.setCalculatedAmountBasis(247_500L);
                detail.setFinalAmountBasis(247_500L);

                RmiWageCalculationResponseDTO resp = new RmiWageCalculationResponseDTO();
                resp.setDetails(List.of(detail));
                resp.setQualifiedTotal(BigDecimal.TEN);
                resp.setDefectTotal(BigDecimal.ONE);
                resp.setAmountTotal(247_500L);
                return resp;
            }

            @Override
            public List<RmiPieceRateRuleDTO> queryPieceRateRules(
                    Set<Long> processIds, LocalDate periodStart, LocalDate periodEnd) {
                return List.of();
            }
        };

        RmiWageCalculationStrategy strategy = new RmiWageCalculationStrategy(() -> fakeStub);
        WageWorkRecordEntity entity = new WageWorkRecordEntity();
        entity.setId(501L);
        entity.setSourceReportId(9001L);
        entity.setEmployeeId(7L);
        entity.setWorkDate(LocalDate.of(2026, 11, 29));
        entity.setWorkOrderId(300L);
        entity.setProcessId(10L);
        entity.setProductId(100L);
        entity.setQualifiedQuantity(BigDecimal.TEN);
        entity.setDefectQuantity(BigDecimal.ONE);

        WageCalculationResult result = strategy.calculate(
                88L, List.of(entity), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        assertThat(result.totalAmountBasis()).isEqualTo(247_500L);
        assertThat(result.details()).hasSize(1);
        assertThat(result.details().get(0).getRuleId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("RMI 远程异常或缺失规则异常会转化为 ServiceException 触发本地事务回滚")
    void translatesRemoteExceptionToServiceException() {
        WageCalculationRemoteService failingStub = new WageCalculationRemoteService() {
            @Override
            public RmiWageCalculationResponseDTO calculatePieceRate(
                    Long settlementId, List<RmiWorkRecordDTO> records, LocalDate periodStart, LocalDate periodEnd)
                    throws RemoteException {
                throw new RemoteException("SETTLEMENT_RULE_MISSING: 报工 999 未匹配到有效计件规则");
            }

            @Override
            public List<RmiPieceRateRuleDTO> queryPieceRateRules(
                    Set<Long> processIds, LocalDate periodStart, LocalDate periodEnd) {
                return List.of();
            }
        };

        RmiWageCalculationStrategy strategy = new RmiWageCalculationStrategy(() -> failingStub);
        assertThatThrownBy(() -> strategy.calculate(
                1L, List.of(new WageWorkRecordEntity()), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .isInstanceOf(ServiceException.class)
                .hasMessageContaining("SETTLEMENT_RULE_MISSING");
    }
}
