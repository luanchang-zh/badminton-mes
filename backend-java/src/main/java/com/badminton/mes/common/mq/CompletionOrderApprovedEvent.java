package com.badminton.mes.common.mq;

import java.time.LocalDateTime;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

/**
 * 完工单审核通过事件 DTO（用于异步推送 ERP 与死信队列重试）。
 */
@Data
public class CompletionOrderApprovedEvent implements DomainEvent {

    private String eventId;
    private String eventType = "COMPLETION_ORDER_APPROVED";
    private LocalDateTime occurredAt;
    private Long operatorId;

    private Long completionOrderId;
    private String finishNo;
    private Long taskId;
    private Long workOrderId;
    private Long productId;
    private String batchNo;
    private Integer finishQuantity;
    private Integer goodQuantity;
    private Integer defectQuantity;
    private String idempotencyKey;

    public static CompletionOrderApprovedEvent create(Long operatorId) {
        CompletionOrderApprovedEvent event = new CompletionOrderApprovedEvent();
        event.setEventId(UUID.randomUUID().toString().replace("-", ""));
        event.setOccurredAt(LocalDateTime.now());
        event.setOperatorId(operatorId);
        return event;
    }

    @Override
    @JsonIgnore
    public String getExchange() {
        return MqConstants.EXCHANGE_COMPLETION;
    }

    @Override
    @JsonIgnore
    public String getRoutingKey() {
        return MqConstants.ROUTING_COMPLETION_ERP_SYNC;
    }
}
