package com.badminton.mes.module.report.dashboard;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

import com.badminton.mes.common.json.Fastjson2Codec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 实时数据大屏增量广播推送服务（同时支持定时兜底、手动刷新与 MQ 事件驱动）。
 */
@Service
public class DashboardPushService {

    private static final Logger perfLog = LoggerFactory.getLogger("com.badminton.mes.perf");

    private final DashboardSnapshotService snapshotService;
    private final DashboardWebSocketHandler webSocketHandler;
    private final AtomicReference<DashboardOverviewRespVO> lastBroadcast = new AtomicReference<>();

    public DashboardPushService(DashboardSnapshotService snapshotService,
                                DashboardWebSocketHandler webSocketHandler) {
        this.snapshotService = snapshotService;
        this.webSocketHandler = webSocketHandler;
    }

    /** 定时兜底刷新：仅在存在活跃大屏连接时执行，零空闲负载。 */
    @Scheduled(fixedDelayString = "${mes.report.dashboard.refresh-interval:30000}")
    public void scheduledRefresh() {
        if (webSocketHandler.activeSessionCount() <= 0) {
            return;
        }
        pushRealtimeUpdate("SCHEDULE");
    }

    /**
     * 刷新快照并计算增量差异字段，通过 Fastjson2 序列化后广播至 /ws/dashboard。
     *
     * @param triggerSource 触发源标识
     * @return 推送回执
     */
    public DashboardPushResultRespVO pushRealtimeUpdate(String triggerSource) {
        long startNanos = System.nanoTime();
        DashboardOverviewRespVO current = snapshotService.refreshOverview();
        DashboardOverviewRespVO previous = lastBroadcast.getAndSet(current);

        List<String> changedSections = new ArrayList<>();
        Map<String, Object> deltaData = new LinkedHashMap<>();

        if (previous == null || !Objects.equals(previous.getKpiSummary(), current.getKpiSummary())) {
            changedSections.add("kpiSummary");
            deltaData.put("kpiSummary", current.getKpiSummary());
        }
        if (previous == null || !Objects.equals(previous.getProcessOutputs(), current.getProcessOutputs())) {
            changedSections.add("processOutputs");
            deltaData.put("processOutputs", current.getProcessOutputs());
        }
        if (previous == null || !Objects.equals(previous.getHourlyTrends(), current.getHourlyTrends())) {
            changedSections.add("hourlyTrends");
            deltaData.put("hourlyTrends", current.getHourlyTrends());
        }
        if (previous == null || !Objects.equals(previous.getDefectReasons(), current.getDefectReasons())) {
            changedSections.add("defectReasons");
            deltaData.put("defectReasons", current.getDefectReasons());
        }
        if (previous == null || !Objects.equals(previous.getEquipmentOee(), current.getEquipmentOee())) {
            changedSections.add("equipmentOee");
            deltaData.put("equipmentOee", current.getEquipmentOee());
        }
        if (previous == null || !Objects.equals(previous.getRegionalFlows(), current.getRegionalFlows())) {
            changedSections.add("regionalFlows");
            deltaData.put("regionalFlows", current.getRegionalFlows());
        }

        String pushType = previous == null ? "FULL" : "DELTA";
        LocalDateTime now = LocalDateTime.now();

        DashboardWsMessage message = new DashboardWsMessage();
        message.setType(pushType);
        message.setTriggerSource(triggerSource);
        message.setVersion(current.getVersion());
        message.setServerTime(now);
        message.setChangedSections(changedSections);
        message.setData(deltaData);

        int delivered = 0;
        if (webSocketHandler.activeSessionCount() > 0) {
            delivered = webSocketHandler.broadcastJson(Fastjson2Codec.toJsonString(message));
        }

        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        perfLog.info("WS_PUSH|{}|{}|sessions={}|sections={}|{}ms",
                triggerSource, pushType, delivered, changedSections.size(), durationMs);

        DashboardPushResultRespVO result = new DashboardPushResultRespVO();
        result.setVersion(current.getVersion());
        result.setPushType(pushType);
        result.setActiveSessions(delivered);
        result.setChangedSections(changedSections);
        result.setServerTime(now);
        return result;
    }
}
