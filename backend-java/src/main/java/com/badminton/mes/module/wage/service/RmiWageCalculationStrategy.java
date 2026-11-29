package com.badminton.mes.module.wage.service;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

import com.badminton.mes.common.core.GlobalErrorCodeConstants;
import com.badminton.mes.common.exception.ServiceException;
import com.badminton.mes.module.wage.constants.WageErrorCodeConstants;
import com.badminton.mes.module.wage.dal.entity.WageSettlementDetailEntity;
import com.badminton.mes.module.wage.dal.entity.WageWorkRecordEntity;
import com.badminton.mes.module.wage.service.dto.WageCalculationResult;
import com.badminton.mes.rmi.api.RmiWageCalculationResponseDTO;
import com.badminton.mes.rmi.api.RmiWageDetailDTO;
import com.badminton.mes.rmi.api.RmiWorkRecordDTO;
import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 计件核算 RMI 远程策略实现（{@code mes.wage.calc.mode=rmi}）。
 *
 * <p>属于计算卸载：仅将规则匹配与金额累加委派给 {@code rmi-service}，本地事务边界仍保留在
 * {@code WageSettlementServiceImpl} 内，远程异常触发整体回滚。
 */
@Component
@ConditionalOnProperty(prefix = "mes.wage.calc", name = "mode", havingValue = "rmi")
public class RmiWageCalculationStrategy implements WageCalculationStrategy {

    private final Supplier<WageCalculationRemoteService> remoteServiceSupplier;

    @Autowired
    public RmiWageCalculationStrategy(
            @Value("${mes.wage.calc.rmi-host:127.0.0.1}") String rmiHost,
            @Value("${mes.wage.calc.rmi-port:11099}") int rmiPort) {
        this(() -> lookupStub(rmiHost, rmiPort));
    }

    RmiWageCalculationStrategy(Supplier<WageCalculationRemoteService> remoteServiceSupplier) {
        this.remoteServiceSupplier = remoteServiceSupplier;
    }

    @Override
    public WageCalculationResult calculate(Long settlementId, List<WageWorkRecordEntity> records,
                                           LocalDate periodStart, LocalDate periodEnd) {
        List<RmiWorkRecordDTO> rmiRecords = records.stream().map(this::toRmiRecord).toList();
        try {
            WageCalculationRemoteService proxy = RmiInvocationMonitor.wrap(
                    WageCalculationRemoteService.class, remoteServiceSupplier.get());
            RmiWageCalculationResponseDTO response = proxy.calculatePieceRate(
                    settlementId, rmiRecords, periodStart, periodEnd);
            List<WageSettlementDetailEntity> details = response.getDetails().stream()
                    .map(this::toDetailEntity)
                    .toList();
            return new WageCalculationResult(
                    details, response.getQualifiedTotal(), response.getDefectTotal(), response.getAmountTotal());
        } catch (RemoteException ex) {
            if (StringUtils.contains(ex.getMessage(), "SETTLEMENT_RULE_MISSING")) {
                throw new ServiceException(WageErrorCodeConstants.SETTLEMENT_RULE_MISSING, ex.getMessage());
            }
            throw new ServiceException(GlobalErrorCodeConstants.SYSTEM_ERROR,
                    "计件核算 RMI 远程调用失败: " + ex.getMessage());
        }
    }

    private static WageCalculationRemoteService lookupStub(String host, int port) {
        try {
            Registry registry = LocateRegistry.getRegistry(host, port);
            return (WageCalculationRemoteService) registry.lookup(WageCalculationRemoteService.BIND_NAME);
        } catch (Exception ex) {
            throw new ServiceException(GlobalErrorCodeConstants.SYSTEM_ERROR,
                    "连接 RMI 计件服务失败 (" + host + ":" + port + "): " + ex.getMessage());
        }
    }

    private RmiWorkRecordDTO toRmiRecord(WageWorkRecordEntity entity) {
        RmiWorkRecordDTO dto = new RmiWorkRecordDTO();
        dto.setWorkRecordId(entity.getId());
        dto.setSourceReportId(entity.getSourceReportId());
        dto.setEmployeeId(entity.getEmployeeId());
        dto.setWorkDate(entity.getWorkDate());
        dto.setWorkOrderId(entity.getWorkOrderId());
        dto.setProcessId(entity.getProcessId());
        dto.setProductId(entity.getProductId());
        dto.setQualifiedQuantity(entity.getQualifiedQuantity());
        dto.setDefectQuantity(entity.getDefectQuantity());
        return dto;
    }

    private WageSettlementDetailEntity toDetailEntity(RmiWageDetailDTO dto) {
        WageSettlementDetailEntity entity = new WageSettlementDetailEntity();
        entity.setSettlementId(dto.getSettlementId());
        entity.setWorkRecordId(dto.getWorkRecordId());
        entity.setRuleId(dto.getRuleId());
        entity.setEmployeeId(dto.getEmployeeId());
        entity.setWorkDate(dto.getWorkDate());
        entity.setWorkOrderId(dto.getWorkOrderId());
        entity.setProcessId(dto.getProcessId());
        entity.setProductId(dto.getProductId());
        entity.setQualifiedQuantity(dto.getQualifiedQuantity());
        entity.setDefectQuantity(dto.getDefectQuantity());
        entity.setUnitPriceBasis(dto.getUnitPriceBasis());
        entity.setDefectDeductionRate(dto.getDefectDeductionRate());
        entity.setCalculatedAmountBasis(dto.getCalculatedAmountBasis());
        entity.setFinalAmountBasis(dto.getFinalAmountBasis());
        entity.setActive(true);
        return entity;
    }
}
