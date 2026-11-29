package com.badminton.mes.common.mq;

import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 基于 RabbitMQ + Spring 事务同步的领域事件发布实现。
 */
@Component
public class RabbitDomainEventPublisher implements DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitDomainEventPublisher.class);

    private final MesMqProperties mqProperties;
    private final ObjectProvider<RabbitTemplate> rabbitTemplateProvider;

    public RabbitDomainEventPublisher(MesMqProperties mqProperties,
                                      ObjectProvider<RabbitTemplate> rabbitTemplateProvider) {
        this.mqProperties = mqProperties;
        this.rabbitTemplateProvider = rabbitTemplateProvider;
    }

    @Override
    public void publishAfterCommit(DomainEvent event) {
        Validate.notNull(event, "领域事件不能为空");
        if (!mqProperties.isEnabled()) {
            log.debug("[MQ 未启用] 跳过事务后事件发布: type={}, eventId={}",
                    event.getEventType(), event.getEventId());
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            doPublish(event);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                doPublish(event);
            }
        });
    }

    @Override
    public void publishImmediately(DomainEvent event) {
        Validate.notNull(event, "领域事件不能为空");
        if (!mqProperties.isEnabled()) {
            log.debug("[MQ 未启用] 跳过立即事件发布: type={}, eventId={}",
                    event.getEventType(), event.getEventId());
            return;
        }
        doPublish(event);
    }

    private void doPublish(DomainEvent event) {
        RabbitTemplate rabbitTemplate = rabbitTemplateProvider.getIfAvailable();
        if (rabbitTemplate == null) {
            log.warn("[MQ 发布跳过] RabbitTemplate 不可用: type={}, eventId={}",
                    event.getEventType(), event.getEventId());
            return;
        }
        rabbitTemplate.convertAndSend(event.getExchange(), event.getRoutingKey(), event, message -> {
            if (event.getEventId() != null) {
                message.getMessageProperties().setMessageId(event.getEventId());
            }
            return message;
        });
        log.info("[MQ 事件已发送] exchange={}, routingKey={}, type={}, eventId={}",
                event.getExchange(), event.getRoutingKey(), event.getEventType(), event.getEventId());
    }
}
