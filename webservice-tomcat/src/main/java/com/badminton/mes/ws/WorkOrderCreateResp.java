package com.badminton.mes.ws;

import java.io.Serializable;

/** SOAP 工单创建转发响应。 */
public class WorkOrderCreateResp implements Serializable {
    private static final long serialVersionUID = 1L;

    private boolean success;
    private String code;
    private String status;
    private Long businessId;
    private String businessNo;
    private String message;

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getBusinessId() { return businessId; }
    public void setBusinessId(Long businessId) { this.businessId = businessId; }
    public String getBusinessNo() { return businessNo; }
    public void setBusinessNo(String businessNo) { this.businessNo = businessNo; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
