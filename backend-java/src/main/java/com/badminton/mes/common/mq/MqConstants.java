package com.badminton.mes.common.mq;

/**
 * 第一阶段 RabbitMQ 冻结拓扑命名常量（Exchange / Queue / RoutingKey / DLQ）。
 *
 * <p>供 A（生产端、wage/erp 消费端）与 B（report-service 消费端）共同遵守。
 */
public final class MqConstants {

    /** 领域事件主交换机（Topic）。 */
    public static final String EXCHANGE_DOMAIN = "mes.domain.exchange";

    /** 报工审核通过路由键：同时投递至计件工资入账队列与大屏刷新队列。 */
    public static final String ROUTING_REPORT_APPROVED = "mes.report.approved";

    /** 队列 1：计件工资自动入账队列。 */
    public static final String QUEUE_WAGE_WORK_RECORD = "wage.work_record";

    /** 队列 2：实时数据大屏刷新队列。 */
    public static final String QUEUE_DASHBOARD_REFRESH = "dashboard.refresh";

    /** 完工同步主交换机（Direct）。 */
    public static final String EXCHANGE_COMPLETION = "mes.completion.exchange";

    /** 完工同步路由键。 */
    public static final String ROUTING_COMPLETION_ERP_SYNC = "erp.sync";

    /** 队列 3：完工单异步推 ERP 队列。 */
    public static final String QUEUE_COMPLETION_ERP = "mes.completion.erp.queue";

    /** 完工同步死信交换机（Direct）。 */
    public static final String EXCHANGE_COMPLETION_DLX = "mes.completion.dlx";

    /** 完工同步死信路由键。 */
    public static final String ROUTING_COMPLETION_ERP_DLQ = "erp.sync.dlq";

    /** 死信队列：重试 3 次耗尽后落入。 */
    public static final String QUEUE_COMPLETION_ERP_DLQ = "mes.completion.erp.dlq";

    private MqConstants() {
    }
}
