package com.badminton.mes.module.report.dashboard;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 手动或事件驱动大屏推送回执。
 */
@Data
public class DashboardPushResultRespVO {
    private long version;
    private String pushType;
    private int activeSessions;
    private List<String> changedSections = List.of();
    private LocalDateTime serverTime;
}
