package com.badminton.mes.module.andon.service;

import java.time.Duration;
import java.util.Optional;

import com.badminton.mes.common.scheduling.DistributedLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 安灯异常超时扫描任务入口。
 *
 * <p>调度器只负责按配置的固定延迟触发扫描，不在调度线程中重复实现响应超时、自动升级或通知规则。
 * 具体事件由服务层逐条放入 {@code REQUIRES_NEW} 事务处理，使某一事件的锁冲突、数据异常或通知记录失败
 * 不会回滚同一轮中已经成功处理的其他事件。固定延迟从上一次执行结束后计时，可避免扫描耗时较长时并发叠加任务。
 * 调度入口不捕获批次级异常，候选事件级错误隔离和失败审计统一由事件服务负责。
 */
@Component
@ConditionalOnProperty(prefix = "mes.andon", name = "timeout-scan-enabled", havingValue = "true", matchIfMissing = true)
public class AndonTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(AndonTimeoutScheduler.class);
    private static final String LOCK_KEY = "mes:lock:andon:timeout";
    private static final Duration LOCK_TTL = Duration.ofSeconds(50);

    /** 统一承载候选事件查询、超时状态迁移、日志与通知副作用的事件服务。 */
    private final AndonEventService eventService;
    private final DistributedLock distributedLock;

    /**
     * 兼容单参构造入口（无分布式锁直通执行）。
     *
     * @param eventService 安灯事件业务服务
     */
    public AndonTimeoutScheduler(AndonEventService eventService) {
        this(eventService, null);
    }

    /**
     * 注入事件服务与分布式锁；双实例部署下确保同一时间窗仅一个节点执行扫描。
     *
     * @param eventService    安灯事件业务服务
     * @param distributedLock 分布式互斥锁（受 mes.scheduling.distributed-lock.enabled 控制）
     */
    @Autowired
    public AndonTimeoutScheduler(AndonEventService eventService, DistributedLock distributedLock) {
        this.eventService = eventService;
        this.distributedLock = distributedLock;
    }

    /**
     * 触发一轮安灯超时扫描。
     */
    @Scheduled(
            initialDelayString = "${mes.andon.timeout-scan-initial-delay-ms:60000}",
            fixedDelayString = "${mes.andon.timeout-scan-interval-ms:60000}")
    public void processTimeoutEvents() {
        if (distributedLock == null) {
            eventService.processTimeoutEvents();
            return;
        }
        Optional<String> lockToken = distributedLock.tryLock(LOCK_KEY, LOCK_TTL);
        if (lockToken.isEmpty()) {
            log.debug("[安灯超时扫描] 未抢到分布式锁，跳过本轮扫描");
            return;
        }
        try {
            log.info("[安灯超时扫描] 已获取分布式锁，开始执行扫描");
            eventService.processTimeoutEvents();
        } finally {
            distributedLock.unlock(LOCK_KEY, lockToken.get());
        }
    }
}
