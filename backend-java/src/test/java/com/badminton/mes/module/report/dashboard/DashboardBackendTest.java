package com.badminton.mes.module.report.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.badminton.mes.common.mq.ReportApprovedEvent;
import com.badminton.mes.common.office.OfficeExportService;
import com.badminton.mes.common.security.LoginSessionReader;
import com.badminton.mes.common.security.LoginUser;
import com.badminton.mes.common.security.RequiresRoles;
import com.badminton.mes.module.report.controller.vo.RealtimeProductionRespVO;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.DefectReasonItem;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.HourlyTrendItem;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.ProcessOutputItem;
import com.badminton.mes.module.report.dashboard.DashboardQueryDao.WorkshopOrderStats;
import com.badminton.mes.module.report.service.RealtimeProductionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

class DashboardBackendTest {

    @Test
    @DisplayName("首帧失败时主动断开，让客户端重连获取全量快照，避免只收到后续 MQ 增量")
    void disconnectsWhenInitialSnapshotFails() throws Exception {
        DashboardSnapshotService snapshots = mock(DashboardSnapshotService.class);
        when(snapshots.getOverview()).thenThrow(new IllegalStateException("snapshot unavailable"));
        DashboardWebSocketHandler handler = new DashboardWebSocketHandler(snapshots);
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("failed-client");
        when(session.isOpen()).thenReturn(true);

        handler.afterConnectionEstablished(session);

        assertThat(handler.activeSessionCount()).isZero();
        verify(session).close(CloseStatus.SERVER_ERROR);
    }

    @Test
    @DisplayName("大屏快照聚合与增量推送服务首次全量、二次仅推变更分区")
    void snapshotAndDeltaPushBehavior() throws Exception {
        RealtimeProductionService realtimeService = mock(RealtimeProductionService.class);
        DashboardQueryDao queryDao = mock(DashboardQueryDao.class);
        OfficeExportService officeExportService = new OfficeExportService();

        RealtimeProductionRespVO.Overview rtOverview = new RealtimeProductionRespVO.Overview();
        rtOverview.setPlanQuantity(1000);
        rtOverview.setGoodQuantity(800);
        rtOverview.setDefectQuantity(20);
        rtOverview.setEquipmentTotalCount(10);
        rtOverview.setRunningEquipmentCount(8);
        rtOverview.setUnavailableEquipmentCount(1);
        rtOverview.setOpenAndonCount(2);
        rtOverview.setDataStatus("FRESH");
        when(realtimeService.overviewForKanban(any())).thenReturn(rtOverview);

        ProcessOutputItem proc = new ProcessOutputItem();
        proc.setProcessCode("P-01");
        proc.setProcessName("植毛");
        proc.setInputQuantity(820);
        proc.setGoodQuantity(800);
        proc.setDefectQuantity(20);
        when(queryDao.listProcessOutputs(anyInt())).thenReturn(List.of(proc));
        when(queryDao.listHourlyTrends(any())).thenReturn(List.of(new HourlyTrendItem()));
        when(queryDao.listDefectReasons(anyInt())).thenReturn(List.of(new DefectReasonItem()));
        when(queryDao.listWorkshopOrderStats()).thenReturn(List.of(new WorkshopOrderStats("一车间", 3, 1000, 800, 20)));

        DashboardSnapshotServiceImpl snapshotService =
                new DashboardSnapshotServiceImpl(realtimeService, queryDao, officeExportService);
        DashboardWebSocketHandler wsHandler = new DashboardWebSocketHandler(snapshotService);
        DashboardPushService pushService = new DashboardPushService(snapshotService, wsHandler);

        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("ws-1");
        when(session.isOpen()).thenReturn(true);
        wsHandler.afterConnectionEstablished(session);
        assertThat(wsHandler.activeSessionCount()).isEqualTo(1);

        DashboardPushResultRespVO firstPush = pushService.pushRealtimeUpdate("MANUAL");
        assertThat(firstPush.getPushType()).isEqualTo("FULL");
        assertThat(firstPush.getActiveSessions()).isEqualTo(1);
        assertThat(firstPush.getChangedSections()).contains("kpiSummary", "processOutputs", "equipmentOee");

        // 仅修改实时良品数量，验证第二次推送类型为 DELTA 且只包含受影响的分区
        rtOverview.setGoodQuantity(850);
        DashboardRefreshMqListener listener = new DashboardRefreshMqListener(pushService);
        ReportApprovedEvent event = ReportApprovedEvent.create(1L);
        listener.onReportApproved(event);

        ArgumentCaptor<TextMessage> msgCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(session, times(3)).sendMessage(msgCaptor.capture());
        var delta = JsonMapper.builder().build().readTree(msgCaptor.getValue().getPayload());
        assertThat(delta.path("type").asString()).isEqualTo("DELTA");
        assertThat(delta.path("triggerSource").asString()).isEqualTo("MQ_REPORT_APPROVED");
        assertThat(delta.path("data").propertyNames()).containsExactlyInAnyOrder("kpiSummary", "regionalFlows");
    }

    @Test
    @DisplayName("原生 WebSocket 握手拦截器校验 token 并在有效时写入用户会话")
    void handshakeInterceptorValidatesToken() {
        LoginSessionReader sessionReader = mock(LoginSessionReader.class);
        LoginUser user = new LoginUser();
        user.setUserId(1L);
        user.setUserNo("admin");
        when(sessionReader.resolve("valid-tok")).thenReturn(Optional.of(user));

        DashboardHandshakeInterceptor interceptor = new DashboardHandshakeInterceptor(sessionReader, false);
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        WebSocketHandler handler = mock(WebSocketHandler.class);

        MockHttpServletRequest missingReq = new MockHttpServletRequest("GET", "/ws/dashboard");
        assertThat(interceptor.beforeHandshake(
                new ServletServerHttpRequest(missingReq), response, handler, new HashMap<>())).isFalse();
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);

        MockHttpServletRequest okReq = new MockHttpServletRequest("GET", "/ws/dashboard");
        okReq.setParameter("token", "valid-tok");
        Map<String, Object> attrs = new HashMap<>();
        assertThat(interceptor.beforeHandshake(
                new ServletServerHttpRequest(okReq), response, handler, attrs)).isTrue();
        assertThat(attrs.get(DashboardHandshakeInterceptor.ATTR_LOGIN_USER)).isEqualTo(user);
    }

    @Test
    @DisplayName("大屏概览与 POI 导出控制器遵循报表权限策略且响应头正确")
    void controllersFollowPolicyAndReturnValidResponses() throws Exception {
        assertThat(DashboardScreenController.class.getAnnotation(RequiresRoles.class)).isNull();
        assertThat(DashboardExportController.class.getAnnotation(RequiresRoles.class)).isNull();

        DashboardSnapshotService snapshotService = mock(DashboardSnapshotService.class);
        DashboardPushService pushService = mock(DashboardPushService.class);
        when(snapshotService.exportExcelReport()).thenReturn(new byte[]{1, 2, 3});
        when(snapshotService.exportWordReport("B01")).thenReturn(new byte[]{4, 5});
        when(snapshotService.exportPptReport()).thenReturn(new byte[]{6, 7, 8, 9});

        DashboardExportController exportController = new DashboardExportController(snapshotService);
        var excelResp = exportController.exportExcel();
        assertThat(excelResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(excelResp.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("attachment");
        assertThat(exportController.exportWord("B01").getBody()).hasSize(2);
        assertThat(exportController.exportPpt().getBody()).hasSize(4);

        DashboardOverviewRespVO overview = new DashboardOverviewRespVO();
        when(snapshotService.getOverview()).thenReturn(overview);
        DashboardScreenController screenController = new DashboardScreenController(snapshotService, pushService);
        assertThat(screenController.overview().getData()).isSameAs(overview);
    }
}
