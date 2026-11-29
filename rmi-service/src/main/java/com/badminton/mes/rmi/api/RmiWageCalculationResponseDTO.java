package com.badminton.mes.rmi.api;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/** RMI 计件核算结果汇总 DTO。 */
public class RmiWageCalculationResponseDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private List<RmiWageDetailDTO> details;
    private BigDecimal qualifiedTotal;
    private BigDecimal defectTotal;
    private long amountTotal;

    public List<RmiWageDetailDTO> getDetails() { return details; }
    public void setDetails(List<RmiWageDetailDTO> details) { this.details = details; }
    public BigDecimal getQualifiedTotal() { return qualifiedTotal; }
    public void setQualifiedTotal(BigDecimal qualifiedTotal) { this.qualifiedTotal = qualifiedTotal; }
    public BigDecimal getDefectTotal() { return defectTotal; }
    public void setDefectTotal(BigDecimal defectTotal) { this.defectTotal = defectTotal; }
    public long getAmountTotal() { return amountTotal; }
    public void setAmountTotal(long amountTotal) { this.amountTotal = amountTotal; }
}
