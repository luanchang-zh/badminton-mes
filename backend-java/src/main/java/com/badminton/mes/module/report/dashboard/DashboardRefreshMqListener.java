package com.badminton.mes.module.report.dashboard;

import java.util.concurrent.TimeUnit;

import com.badminton.mes.common.mq.MqConstants;
import com.badminton.mes.common.mq.ReportApprovedEvent;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * 实时数据大屏 MQ 刷新监听器（消费 {@code dashboard.refresh} 队列，实现报工后 1~2 秒内大屏跳变）。
 *
 * <p>必须同时开启 {@code mes.mq.enabled=true} 与 {@code mes.report.dashboard.mq-consumer-enabled=true}
 * 才激活，防止 {@code backend-1/2} 与 {@code report-service} 竞争抢消费同一个大屏队列。
 */
@Component
@ConditionalOnExpression("${mes.mq.enabled:false} and ${mes.report.dashboard.mq-consumer-enabled:false}")
public class DashboardRefreshMqListener {

    private static final Logger log = LoggerFactory.getLogger(DashboardRefreshMqListener.class);

    private final DashboardPushService pushService;
    private final Cache<String, Boolean> recentEventIds = CacheBuilder.newBuilder()
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .maximumSize(10_000)
            .build();

    public DashboardRefreshMqListener(DashboardPushService pushService) {
        this.pushService = pushService;
    }

    @RabbitListener(queues = MqConstants.QUEUE_DASHBOARD_REFRESH)
    public synchronized void onReportApproved(ReportApprovedEvent event) {
        if (event == null) {
            return;
        }
        String eventId = StringUtils.trimToNull(event.getEventId());
        if (eventId != null && recentEventIds.getIfPresent(eventId) != null) {
            log.debug("[大屏 MQ 防重跳过] eventId={}", eventId);
            return;
        }
        log.info("[大屏 MQ 事件触发刷新] sourceReportId={}, eventId={}", event.getSourceReportId(), eventId);
        pushService.pushRealtimeUpdate("MQ_REPORT_APPROVED");
        // 刷新成功后才去重，失败时允许 RabbitMQ 重投原事件。
        if (eventId != null) {
            recentEventIds.put(eventId, Boolean.TRUE);
        }
    }
}
