package com.badminton.mes.module.scene.service;

import com.badminton.mes.common.mq.CompletionOrderApprovedEvent;
import com.badminton.mes.common.mq.MqConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 完工单审核通过异步推 ERP 消费者（失败重试 3 次耗尽后自动进入 {@code mes.completion.erp.dlq}）。
 */
@Component
@ConditionalOnProperty(prefix = "mes.mq", name = "enabled", havingValue = "true")
public class CompletionErpSyncMqListener {

    private static final Logger log = LoggerFactory.getLogger(CompletionErpSyncMqListener.class);

    private final SceneCompletionOrderService completionOrderService;

    public CompletionErpSyncMqListener(SceneCompletionOrderService completionOrderService) {
        this.completionOrderService = completionOrderService;
    }

    @RabbitListener(queues = MqConstants.QUEUE_COMPLETION_ERP)
    public void onCompletionApproved(CompletionOrderApprovedEvent event) {
        if (event == null || event.getCompletionOrderId() == null) {
            return;
        }
        log.info("[完工 ERP 异步同步开始] completionOrderId={}, finishNo={}, eventId={}",
                event.getCompletionOrderId(), event.getFinishNo(), event.getEventId());
        completionOrderService.syncFromMq(event.getCompletionOrderId());
        log.info("[完工 ERP 异步同步成功] completionOrderId={}", event.getCompletionOrderId());
    }
}
