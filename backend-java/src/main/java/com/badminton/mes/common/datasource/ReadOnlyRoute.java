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
 * <p>显式路由优先级高于事务只读标志：外层是写事务时，若内层方法标注了本注解，
 * 仍会被路由到从库，调用方需自行确认该读操作能容忍主从延迟。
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
