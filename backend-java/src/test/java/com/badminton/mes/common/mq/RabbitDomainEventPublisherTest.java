package com.badminton.mes.common.mq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

class RabbitDomainEventPublisherTest {

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("mes.mq.enabled=false 时跳过消息发布且不请求 RabbitTemplate")
    @SuppressWarnings("unchecked")
    void skipsWhenDisabled() {
        MesMqProperties props = new MesMqProperties();
        props.setEnabled(false);
        ObjectProvider<RabbitTemplate> provider = mock(ObjectProvider.class);

        RabbitDomainEventPublisher publisher = new RabbitDomainEventPublisher(props, provider);
        publisher.publishAfterCommit(ReportApprovedEvent.create(1L));

        verify(provider, never()).getIfAvailable();
    }

    @Test
    @DisplayName("无事务上下文时立即发布，有事务时仅在 afterCommit 回调后发布")
    @SuppressWarnings("unchecked")
    void publishesAfterCommitOrImmediately() {
        MesMqProperties props = new MesMqProperties();
        props.setEnabled(true);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        ObjectProvider<RabbitTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(rabbitTemplate);

        RabbitDomainEventPublisher publisher = new RabbitDomainEventPublisher(props, provider);
        ReportApprovedEvent immediateEvent = ReportApprovedEvent.create(10L);
        publisher.publishAfterCommit(immediateEvent);

        verify(rabbitTemplate).convertAndSend(
                eq(MqConstants.EXCHANGE_DOMAIN),
                eq(MqConstants.ROUTING_REPORT_APPROVED),
                eq(immediateEvent),
                any(MessagePostProcessor.class));

        // 模拟事务中发布：提交前不应触发第二次发送，提交后触发
        TransactionSynchronizationManager.initSynchronization();
        CompletionOrderApprovedEvent txEvent = CompletionOrderApprovedEvent.create(20L);
        publisher.publishAfterCommit(txEvent);
        verify(rabbitTemplate, never()).convertAndSend(
                eq(MqConstants.EXCHANGE_COMPLETION),
                eq(MqConstants.ROUTING_COMPLETION_ERP_SYNC),
                eq(txEvent),
                any(MessagePostProcessor.class));

        List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
        assertThat(syncs).hasSize(1);
        syncs.get(0).afterCommit();

        verify(rabbitTemplate).convertAndSend(
                eq(MqConstants.EXCHANGE_COMPLETION),
                eq(MqConstants.ROUTING_COMPLETION_ERP_SYNC),
                eq(txEvent),
                any(MessagePostProcessor.class));
    }

    @Test
    @DisplayName("MesJacksonMessageConverter 支持 ReportApprovedEvent 序列化与白名单反序列化")
    void messageConverterRoundTrip() {
        MesJacksonMessageConverter converter = new MesJacksonMessageConverter(new ObjectMapper());
        ReportApprovedEvent event = ReportApprovedEvent.create(7L);
        event.setSourceReportId(1001L);
        event.setReportNo("REP-20261129-001");
        event.setWorkDate(LocalDate.of(2026, 11, 29));
        event.setQualifiedQuantity(new BigDecimal("120"));
        event.setDefectQuantity(new BigDecimal("3"));
        event.setAuditTime(LocalDateTime.of(2026, 11, 29, 18, 0, 0));

        Message msg = converter.toMessage(event, new MessageProperties());
        Object decoded = converter.fromMessage(msg);
        assertThat(decoded).isInstanceOf(ReportApprovedEvent.class);
        ReportApprovedEvent restored = (ReportApprovedEvent) decoded;
        assertThat(restored.getSourceReportId()).isEqualTo(1001L);
        assertThat(restored.getOperatorId()).isEqualTo(7L);
        assertThat(restored.getQualifiedQuantity()).isEqualByComparingTo("120");
    }
}
