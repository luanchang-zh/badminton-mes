package com.badminton.mes.common.datasource;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 主从读写分离路由数据源：按当前线程的上下文选择主库或从库。
 *
 * <p><b>路由优先级（从高到低）：</b>
 * <ol>
 *   <li>写事务保护：只要当前处于写事务（{@code isSynchronizationActive() &&
 *       !isCurrentTransactionReadOnly()}），无论有无显式路由键一律走【主库】；</li>
 *   <li>{@link DataSourceContextHolder} 中的显式路由键（由 {@code ReadOnlyRouteAspect}
 *       依据 {@link ReadOnlyRoute} 写入）；</li>
 *   <li>当前事务的只读标志 {@code isCurrentTransactionReadOnly()}，
 *       使项目里已有的 {@code @Transactional(readOnly = true)} 无需改动即生效；</li>
 *   <li>兜底为主库，保证任何未标注的路径都不会误读从库。</li>
 * </ol>
 *
 * <p><b>为什么写事务保护必须排在显式路由之前（数据正确性红线）：</b>
 * {@code LazyConnectionDataSourceProxy} 只在事务内**第一条真正执行的 SQL** 时确定目标库，
 * 此后该事务的 Connection 就被钉死。若写事务里的第一个 SQL 恰好落在标注了
 * {@link ReadOnlyRoute} 的方法上，整个事务的连接会被钉到从库，后续写操作要么被只读
 * 从库拒绝、要么写进从库造成主从数据错乱。因此写事务内的一切读都必须留在主库——
 * 这也正是「同一事务内读一律主库」这条规则的实现方式。
 *
 * <p><b>为什么必须在外面套 {@code LazyConnectionDataSourceProxy}：</b>
 * Spring 的事务拦截器在开启事务时就会向 DataSource 索取连接。如果本类直接暴露给
 * JPA，{@link #determineCurrentLookupKey()} 会在事务开启瞬间被调用一次并固化连接，
 * 之后方法体内无论标注什么都无法再切换数据源——这正是读写分离最常见的失效原因。
 * 套一层延迟代理后，连接推迟到第一条真正执行的 SQL 才获取，此时路由键已经就绪。
 *
 * <p><b>写后读一致性：</b>同一事务内的读一律走主库。因为外层写事务的
 * {@code readOnly=false}，{@link #determineCurrentLookupKey()} 会返回 {@code MASTER}，
 * 从而避免主从延迟导致的「刚写完查不到」。
 *
 * <p><b>路由日志：</b>每次确定路由时记录一条 DEBUG 日志（含目标库与判定依据）。
 * 演示或排查时把 {@code com.badminton.mes.common.datasource.ReadWriteRoutingDataSource}
 * 的日志级别调到 DEBUG，即可直接看到每次查询落在哪个库；
 * 默认 INFO 级别下不输出，避免高频查询刷屏拖慢生产。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
public class ReadWriteRoutingDataSource extends AbstractRoutingDataSource {

    private static final Logger logger = LoggerFactory.getLogger(ReadWriteRoutingDataSource.class);

    /**
     * 构造路由数据源。
     *
     * @param masterDataSource 主库数据源，承载所有写操作
     * @param slaveDataSource  从库数据源，承载只读查询
     */
    public ReadWriteRoutingDataSource(DataSource masterDataSource, DataSource slaveDataSource) {
        // 默认目标数据源设为主库：任何未匹配到路由键的场景都退化为单库行为，
        // 保证功能正确性优先于性能收益。
        setDefaultTargetDataSource(masterDataSource);
        setTargetDataSources(java.util.Map.of(
                DataSourceRouteKey.MASTER, masterDataSource,
                DataSourceRouteKey.SLAVE, slaveDataSource));
        // 必须在设置 targetDataSources 之后调用，否则内部 resolvedDataSources 为空。
        afterPropertiesSet();
    }

    /**
     * 决定本次连接使用的数据源键。
     *
     * @return {@link DataSourceRouteKey#SLAVE} 或 {@link DataSourceRouteKey#MASTER}
     */
    @Override
    protected Object determineCurrentLookupKey() {
        // 写事务保护：事务内一旦确定连接就无法再切换，故写事务内所有读必须留在主库，
        // 否则写操作可能被路由到只读从库而失败或产生主从数据错乱。
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            logRoute(DataSourceRouteKey.MASTER, "写事务保护");
            return DataSourceRouteKey.MASTER;
        }

        DataSourceRouteKey explicitRoute = DataSourceContextHolder.get();
        if (explicitRoute != null) {
            logRoute(explicitRoute, "显式 @ReadOnlyRoute");
            return explicitRoute;
        }
        // 显式标注缺失时回退到事务只读标志，让既有的 @Transactional(readOnly = true) 自动生效。
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            logRoute(DataSourceRouteKey.SLAVE, "只读事务");
            return DataSourceRouteKey.SLAVE;
        }
        logRoute(DataSourceRouteKey.MASTER, "兜底");
        return DataSourceRouteKey.MASTER;
    }

    /**
     * 记录本次路由决策。
     *
     * <p>用 DEBUG 而非 INFO：路由在每个事务/查询上都会触发，
     * INFO 级别在压测或高并发下会产生海量日志，反而掩盖真正的问题。
     * 需要演示时通过配置临时打开该类所在包的 DEBUG 级别即可。
     *
     * <p>日志里带上「判定依据」是关键——只打印 MASTER/SLAVE 无法区分
     * 「因为写事务保护走了主库」和「因为没有标注兜底走了主库」，
     * 这两种情况在排查「为什么没走从库」时结论完全不同。
     *
     * @param route  最终选定的数据源键
     * @param reason 判定依据
     */
    private void logRoute(DataSourceRouteKey route, String reason) {
        if (logger.isDebugEnabled()) {
            logger.debug("[读写分离路由] target={}, reason={}", route, reason);
        }
    }
}
