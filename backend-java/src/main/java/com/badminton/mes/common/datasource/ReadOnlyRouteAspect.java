package com.badminton.mes.common.datasource;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 只读路由切面：为标注 {@link ReadOnlyRoute} 的方法在本次执行内设置从库路由键。
 *
 * <p><b>职责边界：</b>本切面只处理 {@link ReadOnlyRoute} 这一个显式标记。
 * {@code @Transactional(readOnly = true)} 不在这里处理，而是由
 * {@link ReadWriteRoutingDataSource#determineCurrentLookupKey()} 直接读取事务只读标志完成——
 * 这样既不需要改项目里已有的 144 处注解，也不依赖切面与事务拦截器的执行顺序。
 *
 * <p><b>嵌套还原：</b>{@link DataSourceContextHolder#set} 返回上一层路由键，
 * 本切面在 {@code finally} 中用 {@link DataSourceContextHolder#restore} 还原，
 * 保证内层方法退出后外层仍保持原有路由意图。
 *
 * <p>开关 {@code mes.datasource.read-write-routing.enabled=false} 时本切面不装配，
 * 标注了 {@link ReadOnlyRoute} 的方法行为与未标注完全一致。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@Aspect
@Component
@ConditionalOnProperty(
        name = "mes.datasource.read-write-routing.enabled",
        havingValue = "true")
public class ReadOnlyRouteAspect {

    /**
     * 拦截标注 {@link ReadOnlyRoute} 的方法，在其执行期间把路由指向从库。
     *
     * @param joinPoint 被拦截的方法调用
     * @return 原方法的返回值
     * @throws Throwable 原方法抛出的异常原样向上传递
     */
    @Around("@annotation(com.badminton.mes.common.datasource.ReadOnlyRoute)"
            + " || @within(com.badminton.mes.common.datasource.ReadOnlyRoute)")
    public Object routeToSlave(ProceedingJoinPoint joinPoint) throws Throwable {
        DataSourceRouteKey previousRoute = DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);
        try {
            return joinPoint.proceed();
        } finally {
            // 必须还原而不是直接 clear：外层可能已经设置了路由键（嵌套调用场景）。
            DataSourceContextHolder.restore(previousRoute);
        }
    }
}
