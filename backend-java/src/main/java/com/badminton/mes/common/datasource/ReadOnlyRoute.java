package com.badminton.mes.common.datasource;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 只读路由标记：标注在方法上时，本次执行内的数据库读写路由到从库。
 *
 * <p>与 {@code @Transactional(readOnly = true)} 的分工：
 * <ul>
 *   <li>{@code @Transactional(readOnly = true)} 表达的是「本事务不写库」，
 *       由 {@code ReadWriteRoutingDataSource} 直接读取事务只读标志来路由，
 *       项目里已有的 144 处标注无需改动即可生效；</li>
 *   <li>本注解用于「语义上只读、但方法本身不开事务」的查询（例如纯内存聚合、
 *       单条 JPA Repository 查询），此时没有事务上下文可读取，需要一个显式标记。</li>
 * </ul>
 *
 * <p><b>写事务内本注解不生效</b>：若外层是写事务（{@code readOnly = false}），
 * 无论方法是否标注本注解，路由一律为主库。原因是延迟代理只在事务内第一条 SQL 时
 * 确定目标库，此后事务的连接就被钉死；若允许写事务的首个 SQL 走从库，后续写操作
 * 会被只读从库拒绝或写错库。需要在写事务内读从库是不可能的，调用方不应如此设计。
 *
 * <p>开关 {@code mes.datasource.read-write-routing.enabled=false} 时本注解完全无副作用。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ReadOnlyRoute {
}
