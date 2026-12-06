package com.badminton.mes.rmi.api;

import java.io.Serializable;
import java.time.LocalDate;

/** RMI 计件规则主数据 DTO。 */
public class RmiPieceRateRuleDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long ruleId;
    private Long processId;
    private Long productId;
    private long unitPriceBasis;
    private int defectDeductionRate;
    private LocalDate effectiveStart;
    private LocalDate effectiveEnd;

    public Long getRuleId() { return ruleId; }
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    public Long getProcessId() { return processId; }
    public void setProcessId(Long processId) { this.processId = processId; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public long getUnitPriceBasis() { return unitPriceBasis; }
    public void setUnitPriceBasis(long unitPriceBasis) { this.unitPriceBasis = unitPriceBasis; }
    public int getDefectDeductionRate() { return defectDeductionRate; }
    public void setDefectDeductionRate(int defectDeductionRate) { this.defectDeductionRate = defectDeductionRate; }
    public LocalDate getEffectiveStart() { return effectiveStart; }
    public void setEffectiveStart(LocalDate effectiveStart) { this.effectiveStart = effectiveStart; }
    public LocalDate getEffectiveEnd() { return effectiveEnd; }
    public void setEffectiveEnd(LocalDate effectiveEnd) { this.effectiveEnd = effectiveEnd; }
}
