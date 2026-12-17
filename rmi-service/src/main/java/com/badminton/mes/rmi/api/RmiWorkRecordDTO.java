package com.badminton.mes.rmi.api;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

/** RMI 计件核算输入报工快照 DTO。 */
public class RmiWorkRecordDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long workRecordId;
    private Long sourceReportId;
    private Long employeeId;
    private LocalDate workDate;
    private Long workOrderId;
    private Long processId;
    private Long productId;
    private BigDecimal qualifiedQuantity;
    private BigDecimal defectQuantity;

    public Long getWorkRecordId() { return workRecordId; }
    public void setWorkRecordId(Long workRecordId) { this.workRecordId = workRecordId; }
    public Long getSourceReportId() { return sourceReportId; }
    public void setSourceReportId(Long sourceReportId) { this.sourceReportId = sourceReportId; }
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
}
