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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 实时数据大屏 MQ 刷新监听器（消费 {@code dashboard.refresh} 队列，实现报工后 1~2 秒内大屏跳变）。
 */
@Component
@ConditionalOnProperty(prefix = "mes.mq", name = "enabled", havingValue = "true")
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
    public void onReportApproved(ReportApprovedEvent event) {
        if (event == null) {
            return;
        }
        String eventId = StringUtils.trimToNull(event.getEventId());
        if (eventId != null) {
            Boolean seen = recentEventIds.getIfPresent(eventId);
            if (Boolean.TRUE.equals(seen)) {
                log.debug("[大屏 MQ 防重跳过] eventId={}", eventId);
                return;
            }
            recentEventIds.put(eventId, Boolean.TRUE);
        }
        log.info("[大屏 MQ 事件触发刷新] sourceReportId={}, eventId={}", event.getSourceReportId(), eventId);
        pushService.pushRealtimeUpdate("MQ_REPORT_APPROVED");
    }
}
