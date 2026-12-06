package com.badminton.mes.module.report.dashboard;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    @Test
    @DisplayName("刷新失败的事件重投后会重新刷新，成功后才拦截重复投递")
    void retriesBeforeDeduplicatingFailedRefresh() {
        DashboardPushService pushService = mock(DashboardPushService.class);
        DashboardRefreshMqListener listener = new DashboardRefreshMqListener(pushService);
        ReportApprovedEvent event = ReportApprovedEvent.create(1L);
        when(pushService.pushRealtimeUpdate("MQ_REPORT_APPROVED"))
                .thenThrow(new IllegalStateException("snapshot unavailable"))
                .thenReturn(new DashboardPushResultRespVO());

        assertThrows(IllegalStateException.class, () -> listener.onReportApproved(event));
        listener.onReportApproved(event);
        listener.onReportApproved(event);

        verify(pushService, times(2)).pushRealtimeUpdate("MQ_REPORT_APPROVED");
    }
}
