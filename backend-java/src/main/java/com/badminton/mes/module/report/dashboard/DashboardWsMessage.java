package com.badminton.mes.module.report.dashboard;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import lombok.Data;

/**
 * 原生 WebSocket (/ws/dashboard) 推送帧负载（由 Fastjson2 序列化）。
 */
@Data
public class DashboardWsMessage {
    /** 消息类型：FULL（全量快照）或 DELTA（增量变更分区）。 */
    private String type;
    /** 触发源：CONNECT / SCHEDULE / MANUAL / MQ_REPORT_APPROVED。 */
    private String triggerSource;
    private long version;
    private LocalDateTime serverTime;
    private List<String> changedSections = List.of();
    private Map<String, Object> data = Map.of();
}
