package com.badminton.mes.rmi.server;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;
import com.badminton.mes.rmi.api.RmiWageCalculationResponseDTO;
import com.badminton.mes.rmi.api.RmiWageDetailDTO;
import com.badminton.mes.rmi.api.RmiWorkRecordDTO;
import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import org.apache.commons.lang3.Validate;

/**
 * 计件单价核算 RMI 服务端实现（算法口径与主后端 WageSettlementCalculator 完全一致）。
 */
public class WageCalculationRemoteServiceImpl extends UnicastRemoteObject implements WageCalculationRemoteService {

    private static final long serialVersionUID = 1L;
    private static final BigDecimal RATE_BASIS = BigDecimal.valueOf(10_000L);

    private final transient PieceRateRuleProvider ruleProvider;

    public WageCalculationRemoteServiceImpl(PieceRateRuleProvider ruleProvider) throws RemoteException {
        super();
        this.ruleProvider = Validate.notNull(ruleProvider, "ruleProvider 不能为空");
    }

    @Override
    public RmiWageCalculationResponseDTO calculatePieceRate(
            Long settlementId,
            List<RmiWorkRecordDTO> records,
            LocalDate periodStart,
            LocalDate periodEnd) throws RemoteException {
        Validate.notNull(settlementId, "settlementId 不能为空");
        Validate.notNull(periodStart, "periodStart 不能为空");
        Validate.notNull(periodEnd, "periodEnd 不能为空");
        List<RmiWorkRecordDTO> safeRecords = records == null ? List.of() : records;
        if (safeRecords.isEmpty()) {
            RmiWageCalculationResponseDTO empty = new RmiWageCalculationResponseDTO();
            empty.setDetails(List.of());
            empty.setQualifiedTotal(BigDecimal.ZERO);
            empty.setDefectTotal(BigDecimal.ZERO);
            empty.setAmountTotal(0L);
            return empty;
        }

        Set<Long> processIds = safeRecords.stream()
                .map(RmiWorkRecordDTO::getProcessId)
                .collect(Collectors.toSet());
        List<RmiPieceRateRuleDTO> candidates = ruleProvider.findCandidates(processIds, periodStart, periodEnd);
        Map<Long, List<RmiPieceRateRuleDTO>> rulesByProcess = candidates.stream()
                .collect(Collectors.groupingBy(RmiPieceRateRuleDTO::getProcessId, HashMap::new, Collectors.toList()));
        rulesByProcess.values().forEach(list -> list.sort(
                Comparator.comparing(RmiPieceRateRuleDTO::getEffectiveStart).reversed()
                        .thenComparing(RmiPieceRateRuleDTO::getRuleId).reversed()));

        List<RmiWageDetailDTO> details = new ArrayList<>(safeRecords.size());
        BigDecimal qualifiedTotal = BigDecimal.ZERO;
        BigDecimal defectTotal = BigDecimal.ZERO;
        long amountTotal = 0L;

        for (RmiWorkRecordDTO record : safeRecords) {
            RmiPieceRateRuleDTO rule = matchRule(record, rulesByProcess.getOrDefault(record.getProcessId(), List.of()));
            RmiWageDetailDTO detail = buildDetail(settlementId, record, rule);
            details.add(detail);
            qualifiedTotal = qualifiedTotal.add(record.getQualifiedQuantity());
            defectTotal = defectTotal.add(record.getDefectQuantity());
            amountTotal = Math.addExact(amountTotal, detail.getFinalAmountBasis());
        }

        RmiWageCalculationResponseDTO response = new RmiWageCalculationResponseDTO();
        response.setDetails(details);
        response.setQualifiedTotal(qualifiedTotal);
        response.setDefectTotal(defectTotal);
        response.setAmountTotal(amountTotal);
        return response;
    }

    @Override
    public List<RmiPieceRateRuleDTO> queryPieceRateRules(
            Set<Long> processIds, LocalDate periodStart, LocalDate periodEnd) throws RemoteException {
        return ruleProvider.findCandidates(processIds, periodStart, periodEnd);
    }

    private RmiPieceRateRuleDTO matchRule(RmiWorkRecordDTO record, List<RmiPieceRateRuleDTO> candidates)
            throws RemoteException {
        RmiPieceRateRuleDTO genericRule = null;
        for (RmiPieceRateRuleDTO rule : candidates) {
            if (!isEffective(rule, record.getWorkDate())) {
                continue;
            }
            if (Objects.equals(rule.getProductId(), record.getProductId())) {
                return rule;
            }
            if (rule.getProductId() == null && genericRule == null) {
                genericRule = rule;
            }
        }
        if (genericRule == null) {
            throw new RemoteException("SETTLEMENT_RULE_MISSING: 报工 "
                    + record.getSourceReportId() + " 未匹配到有效计件规则");
        }
        return genericRule;
    }

    private boolean isEffective(RmiPieceRateRuleDTO rule, LocalDate workDate) {
        return !rule.getEffectiveStart().isAfter(workDate)
                && (rule.getEffectiveEnd() == null || !rule.getEffectiveEnd().isBefore(workDate));
    }

    private RmiWageDetailDTO buildDetail(Long settlementId, RmiWorkRecordDTO record, RmiPieceRateRuleDTO rule) {
        RmiWageDetailDTO detail = new RmiWageDetailDTO();
        detail.setSettlementId(settlementId);
        detail.setWorkRecordId(record.getWorkRecordId());
        detail.setRuleId(rule.getRuleId());
        detail.setEmployeeId(record.getEmployeeId());
        detail.setWorkDate(record.getWorkDate());
        detail.setWorkOrderId(record.getWorkOrderId());
        detail.setProcessId(record.getProcessId());
        detail.setProductId(record.getProductId());
        detail.setQualifiedQuantity(record.getQualifiedQuantity());
        detail.setDefectQuantity(record.getDefectQuantity());
        detail.setUnitPriceBasis(rule.getUnitPriceBasis());
        detail.setDefectDeductionRate(rule.getDefectDeductionRate());
        long amount = calculateAmount(record.getQualifiedQuantity(), record.getDefectQuantity(),
                rule.getUnitPriceBasis(), rule.getDefectDeductionRate());
        detail.setCalculatedAmountBasis(amount);
        detail.setFinalAmountBasis(amount);
        return detail;
    }

    public static long calculateAmount(BigDecimal qualifiedQuantity, BigDecimal defectQuantity,
                                       long unitPriceBasis, int deductionRateBasis) {
        BigDecimal qualifiedAmount = qualifiedQuantity.multiply(BigDecimal.valueOf(unitPriceBasis));
        BigDecimal deductionAmount = defectQuantity.multiply(BigDecimal.valueOf(unitPriceBasis))
                .multiply(BigDecimal.valueOf(deductionRateBasis))
                .divide(RATE_BASIS, 8, RoundingMode.HALF_UP);
        long calculatedAmount = qualifiedAmount.subtract(deductionAmount)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
        return Math.max(calculatedAmount, 0L);
    }
}
