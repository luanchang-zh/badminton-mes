package com.badminton.mes.rmi.api;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

/** RMI 计件结算明细输出 DTO。 */
public class RmiWageDetailDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long settlementId;
    private Long workRecordId;
    private Long ruleId;
    private Long employeeId;
    private LocalDate workDate;
    private Long workOrderId;
    private Long processId;
    private Long productId;
    private BigDecimal qualifiedQuantity;
    private BigDecimal defectQuantity;
    private long unitPriceBasis;
    private int defectDeductionRate;
    private long calculatedAmountBasis;
    private long finalAmountBasis;

    public Long getSettlementId() { return settlementId; }
    public void setSettlementId(Long settlementId) { this.settlementId = settlementId; }
    public Long getWorkRecordId() { return workRecordId; }
    public void setWorkRecordId(Long workRecordId) { this.workRecordId = workRecordId; }
    public Long getRuleId() { return ruleId; }
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public LocalDate getWorkDate() { return workDate; }
    public void setWorkDate(LocalDate workDate) { this.workDate = workDate; }
    public Long getWorkOrderId() { return workOrderId; }
    public void setWorkOrderId(Long workOrderId) { this.workOrderId = workOrderId; }
    public Long getProcessId() { return processId; }
    public void setProcessId(Long processId) { this.processId = processId; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public BigDecimal getQualifiedQuantity() { return qualifiedQuantity; }
    public void setQualifiedQuantity(BigDecimal qualifiedQuantity) { this.qualifiedQuantity = qualifiedQuantity; }
    public BigDecimal getDefectQuantity() { return defectQuantity; }
    public void setDefectQuantity(BigDecimal defectQuantity) { this.defectQuantity = defectQuantity; }
    public long getUnitPriceBasis() { return unitPriceBasis; }
    public void setUnitPriceBasis(long unitPriceBasis) { this.unitPriceBasis = unitPriceBasis; }
    public int getDefectDeductionRate() { return defectDeductionRate; }
    public void setDefectDeductionRate(int defectDeductionRate) { this.defectDeductionRate = defectDeductionRate; }
    public long getCalculatedAmountBasis() { return calculatedAmountBasis; }
    public void setCalculatedAmountBasis(long calculatedAmountBasis) { this.calculatedAmountBasis = calculatedAmountBasis; }
    public long getFinalAmountBasis() { return finalAmountBasis; }
    public void setFinalAmountBasis(long finalAmountBasis) { this.finalAmountBasis = finalAmountBasis; }
}
