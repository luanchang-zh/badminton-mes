package com.badminton.mes.ws;

import java.io.Serializable;

/** SOAP 创建外部生产工单请求（协议适配后转发至 /api/integration/work_orders）。 */
public class WorkOrderCreateReq implements Serializable {
    private static final long serialVersionUID = 1L;

    private String sourceSystem = "ERP_SOAP";
    private String externalWorkOrderNo;
    private String productCode;
    private String workshopCode;
    private String batchNo;
    private Long bomId;
    private Long routingId;
    private Long customerId;
    private Integer planQuantity;
    private Integer priority = 5;
    private String planStartTime;
    private String planEndTime;
    private String bearerToken;

    public String getSourceSystem() { return sourceSystem; }
    public void setSourceSystem(String sourceSystem) { this.sourceSystem = sourceSystem; }
    public String getExternalWorkOrderNo() { return externalWorkOrderNo; }
    public void setExternalWorkOrderNo(String externalWorkOrderNo) { this.externalWorkOrderNo = externalWorkOrderNo; }
    public String getProductCode() { return productCode; }
    public void setProductCode(String productCode) { this.productCode = productCode; }
    public String getWorkshopCode() { return workshopCode; }
    public void setWorkshopCode(String workshopCode) { this.workshopCode = workshopCode; }
    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
    public Long getBomId() { return bomId; }
    public void setBomId(Long bomId) { this.bomId = bomId; }
    public Long getRoutingId() { return routingId; }
    public void setRoutingId(Long routingId) { this.routingId = routingId; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public Integer getPlanQuantity() { return planQuantity; }
    public void setPlanQuantity(Integer planQuantity) { this.planQuantity = planQuantity; }
    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }
    public String getPlanStartTime() { return planStartTime; }
    public void setPlanStartTime(String planStartTime) { this.planStartTime = planStartTime; }
    public String getPlanEndTime() { return planEndTime; }
    public void setPlanEndTime(String planEndTime) { this.planEndTime = planEndTime; }
    public String getBearerToken() { return bearerToken; }
    public void setBearerToken(String bearerToken) { this.bearerToken = bearerToken; }
}
