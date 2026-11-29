package com.badminton.mes.module.report.dashboard;

import com.badminton.mes.common.core.CommonResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 实时数据大屏 REST 控制器（遵循报表模块登录后全员可访问策略）。
 */
@RestController
@RequestMapping("/api/report/dashboard")
public class DashboardScreenController {

    private final DashboardSnapshotService snapshotService;
    private final DashboardPushService pushService;

    public DashboardScreenController(DashboardSnapshotService snapshotService,
                                     DashboardPushService pushService) {
        this.snapshotService = snapshotService;
        this.pushService = pushService;
    }

    /** 获取大屏首屏综合概览数据（供 /screen 页面初始化秒级渲染）。 */
    @GetMapping("/overview")
    public CommonResult<DashboardOverviewRespVO> overview() {
        return CommonResult.success(snapshotService.getOverview());
    }

    /** 手动触发一次大屏快照刷新与 WebSocket 增量推送（受 Guava 令牌桶保护）。 */
    @PostMapping("/refresh")
    public CommonResult<DashboardPushResultRespVO> refresh() {
        if (!snapshotService.tryAcquireManualRefresh()) {
            DashboardOverviewRespVO cached = snapshotService.getOverview();
            DashboardPushResultRespVO throttled = new DashboardPushResultRespVO();
            throttled.setVersion(cached.getVersion());
            throttled.setPushType("CACHED");
            throttled.setActiveSessions(0);
            throttled.setServerTime(cached.getSnapshotTime());
            return CommonResult.success(throttled);
        }
        return CommonResult.success(pushService.pushRealtimeUpdate("MANUAL"));
    }
}
