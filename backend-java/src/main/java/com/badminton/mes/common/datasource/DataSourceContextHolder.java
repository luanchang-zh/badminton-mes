package com.badminton.mes.common.datasource;

/**
 * 数据源路由上下文：按线程保存本次操作期望使用的路由键。
 *
 * <p>为什么用 ThreadLocal：一次数据库操作在同一个请求线程内完成，
 * 路由是线程级的横切关注点，用参数传递会污染所有 DAO 方法签名。
 *
 * <p>使用约定（重要）：
 * <ul>
 *   <li>写入方只能是 {@code ReadOnlyRouteAspect}，业务代码不应直接调用 {@link #set}；</li>
 *   <li>切面必须在 {@code finally} 中调用 {@link #clear()}，否则线程池复用该线程时
 *       残留的路由键会让下一个无关请求误打从库；</li>
 *   <li>支持嵌套：{@link #set} 返回上一层的值，{@link #restore} 用它还原，
 *       保证内外层标注不同时不会互相污染。</li>
 * </ul>
 *
 * <p>本类不依赖 Spring 容器，可在纯单元测试中直接使用。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
public final class DataSourceContextHolder {

    /**
     * 当前线程的路由键。
     *
     * <p>为 {@code null} 表示没有显式指定，此时由数据源实现回退到
     * 事务只读标志或默认主库。
     */
    private static final ThreadLocal<DataSourceRouteKey> CURRENT_ROUTE = new ThreadLocal<>();

    /**
     * 设置当前线程的路由键。
     *
     * @param routeKey 目标路由键
     * @return 设置前的旧值，供 {@link #restore} 还原；无旧值时返回 {@code null}
     */
    public static DataSourceRouteKey set(DataSourceRouteKey routeKey) {
        DataSourceRouteKey previous = CURRENT_ROUTE.get();
        CURRENT_ROUTE.set(routeKey);
        return previous;
    }

    /**
     * 读取当前线程的路由键。
     *
     * @return 路由键；未设置时返回 {@code null}
     */
    public static DataSourceRouteKey get() {
        return CURRENT_ROUTE.get();
    }

    /**
     * 还原到上一层路由键：{@code previous} 为 {@code null} 时等同于清空。
     *
     * @param previousRouteKey {@link #set} 返回的旧值
     */
    public static void restore(DataSourceRouteKey previousRouteKey) {
        if (previousRouteKey == null) {
            CURRENT_ROUTE.remove();
            return;
        }
        CURRENT_ROUTE.set(previousRouteKey);
    }

    /**
     * 清空当前线程的路由键，切面在 {@code finally} 中调用。
     *
     * <p>必须 {@code remove()} 而不是 {@code set(null)}：后者会留下一个空条目，
     * 在线程池长驻线程上累积成内存泄漏。
     */
    public static void clear() {
        CURRENT_ROUTE.remove();
    }

    private DataSourceContextHolder() {
    }
}
