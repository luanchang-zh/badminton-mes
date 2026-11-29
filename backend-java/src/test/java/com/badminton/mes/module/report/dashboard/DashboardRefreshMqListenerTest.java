package com.badminton.mes.module.report.dashboard;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.badminton.mes.common.mq.ReportApprovedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DashboardRefreshMqListenerTest {

    @Test
    @DisplayName("消费报工审核事件触发大屏刷新，并由 Guava 缓存拦截重复 eventId")
    void triggersRefreshAndDeduplicatesByEventId() {
        DashboardPushService pushService = mock(DashboardPushService.class);
        DashboardRefreshMqListener listener = new DashboardRefreshMqListener(pushService);

        ReportApprovedEvent event = ReportApprovedEvent.create(1L);
        event.setSourceReportId(888L);

        listener.onReportApproved(event);
        listener.onReportApproved(event);

        verify(pushService, times(1)).pushRealtimeUpdate("MQ_REPORT_APPROVED");
    }
}
