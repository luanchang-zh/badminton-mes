package com.badminton.mes.common.mq;

/**
 * 领域事件发布门面：强制支持事务提交后（afterCommit）可靠发送。
 */
public interface DomainEventPublisher {

    /**
     * 若当前存在活跃数据库事务，则注册 afterCommit 回调发送；否则立即发送。
     *
     * @param event 领域事件
     */
    void publishAfterCommit(DomainEvent event);

    /**
     * 立即投递领域事件（用于无事务补偿或非事务方法）。
     *
     * @param event 领域事件
     */
    void publishImmediately(DomainEvent event);
}
