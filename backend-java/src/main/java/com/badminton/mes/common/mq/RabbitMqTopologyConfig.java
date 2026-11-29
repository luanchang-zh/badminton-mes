package com.badminton.mes.common.mq;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * 第一阶段 RabbitMQ 拓扑与死信队列自动声明配置（仅在 {@code mes.mq.enabled=true} 时激活）。
 */
@Configuration
@EnableRabbit
@ConditionalOnProperty(prefix = "mes.mq", name = "enabled", havingValue = "true")
public class RabbitMqTopologyConfig {

    @Bean
    public MessageConverter mesRabbitMessageConverter(ObjectMapper objectMapper) {
        return new MesJacksonMessageConverter(objectMapper);
    }

    @Bean
    public TopicExchange domainEventExchange() {
        return new TopicExchange(MqConstants.EXCHANGE_DOMAIN, true, false);
    }

    @Bean
    public Queue wageWorkRecordQueue() {
        return QueueBuilder.durable(MqConstants.QUEUE_WAGE_WORK_RECORD).build();
    }

    @Bean
    public Queue dashboardRefreshQueue() {
        return QueueBuilder.durable(MqConstants.QUEUE_DASHBOARD_REFRESH).build();
    }

    @Bean
    public Binding wageWorkRecordBinding(Queue wageWorkRecordQueue, TopicExchange domainEventExchange) {
        return BindingBuilder.bind(wageWorkRecordQueue)
                .to(domainEventExchange)
                .with(MqConstants.ROUTING_REPORT_APPROVED);
    }

    @Bean
    public Binding dashboardRefreshBinding(Queue dashboardRefreshQueue, TopicExchange domainEventExchange) {
        return BindingBuilder.bind(dashboardRefreshQueue)
                .to(domainEventExchange)
                .with(MqConstants.ROUTING_REPORT_APPROVED);
    }

    @Bean
    public DirectExchange completionExchange() {
        return new DirectExchange(MqConstants.EXCHANGE_COMPLETION, true, false);
    }

    @Bean
    public DirectExchange completionDeadLetterExchange() {
        return new DirectExchange(MqConstants.EXCHANGE_COMPLETION_DLX, true, false);
    }

    @Bean
    public Queue completionErpQueue() {
        return QueueBuilder.durable(MqConstants.QUEUE_COMPLETION_ERP)
                .deadLetterExchange(MqConstants.EXCHANGE_COMPLETION_DLX)
                .deadLetterRoutingKey(MqConstants.ROUTING_COMPLETION_ERP_DLQ)
                .build();
    }

    @Bean
    public Queue completionErpDlq() {
        return QueueBuilder.durable(MqConstants.QUEUE_COMPLETION_ERP_DLQ).build();
    }

    @Bean
    public Binding completionErpBinding(Queue completionErpQueue, DirectExchange completionExchange) {
        return BindingBuilder.bind(completionErpQueue)
                .to(completionExchange)
                .with(MqConstants.ROUTING_COMPLETION_ERP_SYNC);
    }

    @Bean
    public Binding completionErpDlqBinding(Queue completionErpDlq, DirectExchange completionDeadLetterExchange) {
        return BindingBuilder.bind(completionErpDlq)
                .to(completionDeadLetterExchange)
                .with(MqConstants.ROUTING_COMPLETION_ERP_DLQ);
    }
}
