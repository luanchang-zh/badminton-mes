package com.badminton.mes.ws;

import java.io.Serializable;

/** SOAP 工单状态查询响应。 */
public class WorkOrderStatusResp implements Serializable {
    private static final long serialVersionUID = 1L;

    private boolean found;
    private String workOrderNo;
    private String productName;
    private String batchNo;
    private int planQuantity;
    private int finishQuantity;
    private int orderStatus;
    private String statusLabel;
    private String message;

    public boolean isFound() { return found; }
    public void setFound(boolean found) { this.found = found; }
    public String getWorkOrderNo() { return workOrderNo; }
    public void setWorkOrderNo(String workOrderNo) { this.workOrderNo = workOrderNo; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
    public int getPlanQuantity() { return planQuantity; }
    public void setPlanQuantity(int planQuantity) { this.planQuantity = planQuantity; }
    public int getFinishQuantity() { return finishQuantity; }
    public void setFinishQuantity(int finishQuantity) { this.finishQuantity = finishQuantity; }
    public int getOrderStatus() { return orderStatus; }
    public void setOrderStatus(int orderStatus) { this.orderStatus = orderStatus; }
    public String getStatusLabel() { return statusLabel; }
    public void setStatusLabel(String statusLabel) { this.statusLabel = statusLabel; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
