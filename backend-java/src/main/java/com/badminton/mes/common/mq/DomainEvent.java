package com.badminton.mes.common.mq;

import java.time.LocalDateTime;

/**
 * 跨服务异步领域事件契约接口。
 */
public interface DomainEvent {

    /** 全局唯一事件幂等追踪标识。 */
    String getEventId();

    /** 事件类型标识。 */
    String getEventType();

    /** 事件产生时间。 */
    LocalDateTime getOccurredAt();

    /** 触发本次业务动作的操作人主键（消费端禁止伪造 SecurityContextHolder）。 */
    Long getOperatorId();

    /** 目标交换机。 */
    String getExchange();

    /** 目标路由键。 */
    String getRoutingKey();
}
