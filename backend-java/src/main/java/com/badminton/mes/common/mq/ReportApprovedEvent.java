package com.badminton.mes.common.mq;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

/**
 * 现场报工审核通过冻结事件 DTO（Gate 2 契约）。
 *
 * <p>路由键：{@link MqConstants#ROUTING_REPORT_APPROVED}，同时分发给
 * {@code wage.work_record} 与 {@code dashboard.refresh} 两个队列。
 */
@Data
public class ReportApprovedEvent implements DomainEvent {

    private String eventId;
    private String eventType = "REPORT_APPROVED";
    private LocalDateTime occurredAt;
    private Long operatorId;

    private Long sourceReportId;
    private String reportNo;
    private Long workOrderId;
    private Long taskId;
    private Long dispatchDetailId;
    private Long processId;
    private Long productId;
    private Long employeeId;
    private Long workshopId;
    private Long lineId;
    private LocalDate workDate;
    private BigDecimal qualifiedQuantity;
    private BigDecimal defectQuantity;
    private LocalDateTime auditTime;

    public static ReportApprovedEvent create(Long operatorId) {
        ReportApprovedEvent event = new ReportApprovedEvent();
        event.setEventId(UUID.randomUUID().toString().replace("-", ""));
        event.setOccurredAt(LocalDateTime.now());
        event.setOperatorId(operatorId);
        return event;
    }

    @Override
    @JsonIgnore
    public String getExchange() {
        return MqConstants.EXCHANGE_DOMAIN;
    }

    @Override
    @JsonIgnore
    public String getRoutingKey() {
        return MqConstants.ROUTING_REPORT_APPROVED;
    }
}
