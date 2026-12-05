package com.badminton.mes.common.datasource;

/**
 * 数据源路由键：标识本次数据库操作应使用主库还是从库。
 *
 * <p>取值会作为 {@code AbstractRoutingDataSource} 的 lookup key，
 * 因此常量值与配置类里注册的 targetDataSources 键名必须保持一致。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
public enum DataSourceRouteKey {

    /** 主库：所有写操作与写事务内的读操作。 */
    MASTER,

    /** 从库：只读事务与显式标注 {@link ReadOnlyRoute} 的查询。 */
    SLAVE
}
