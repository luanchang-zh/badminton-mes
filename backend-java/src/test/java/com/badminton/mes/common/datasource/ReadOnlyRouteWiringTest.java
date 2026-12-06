package com.badminton.mes.common.datasource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 验证 {@link ReadOnlyRoute} 切面确实织入到标注它的 bean 上。
 *
 * <p>为什么需要这条测试：注解写在类上不代表切面会生效。
 * 切面依赖 {@code @ConditionalOnProperty} 与 AOP 自动配置，
 * 一旦开关判断、切点表达式或 AOP 配置任一处写错，注解会**静默失效**——
 * 编译通过、启动正常、查询也能跑，只是全部落在主库。
 * 这种失效没有任何报错，只能靠断言暴露。
 *
 * <p>用 {@code ApplicationContextRunner} 而非 {@code @SpringBootTest}：
 * 后者会拉起完整的 JPA/DataSource 上下文，需要真实数据库；
 * 这里只关心「代理是否被创建」，用 mock 的 {@link JdbcTemplate} 即可。
 *
 * <p>真实的「执行期间走从库」由 {@code ReadWriteRoutingIntegrationTest} 覆盖，
 * 那条测试需要运行中的 MySQL 主从。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@DisplayName("只读路由切面织入")
class ReadOnlyRouteWiringTest {

    /** 只装配切面、AOP 与一个测试 bean，不碰数据库。 */
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class))
            .withUserConfiguration(RouteAspectTestConfiguration.class)
            .withPropertyValues("mes.datasource.read-write-routing.enabled=true");

    @Test
    @DisplayName("标注 @ReadOnlyRoute 的 bean 被代理，注解可被切点识别")
    void annotatedBeanIsProxied() {
        contextRunner.run(context -> {
            AnnotatedProbe probe = context.getBean(AnnotatedProbe.class);

            assertThat(AopUtils.isAopProxy(probe))
                    .as("标注 @ReadOnlyRoute 的 bean 必须被 AOP 代理，否则注解等于摆设")
                    .isTrue();
            assertThat(AopUtils.getTargetClass(probe).isAnnotationPresent(ReadOnlyRoute.class))
                    .as("目标类上应存在 @ReadOnlyRoute，切面的 @within 切点依赖它")
                    .isTrue();
        });
    }

    @Test
    @DisplayName("未标注 @ReadOnlyRoute 的 bean 不被该切面代理")
    void unannotatedBeanIsNotProxiedByRouteAspect() {
        contextRunner.run(context -> {
            PlainProbe plainProbe = context.getBean(PlainProbe.class);

            // 这条断言防止切点写得太宽（例如把 execution(* *(..)) 全拦），
            // 那会给所有 bean 套代理，影响启动性能与调试体验。
            assertThat(AopUtils.isAopProxy(plainProbe)).isFalse();
        });
    }

    /**
     * 测试用配置。
     *
     * <p>刻意用 {@code @Import} 精确引入切面，而不是 {@code @ComponentScan}：
     * 扫描整个 {@code common.datasource} 包会把 {@code ReadWriteRoutingConfig}
     * 一并加载，而它依赖 {@code DataSourceProperties} 与两个 Hikari 数据源，
     * 会让这个只关心 AOP 的测试因为缺数据库配置而启动失败。
     */
    @Configuration
    @Import(ReadOnlyRouteAspect.class)
    static class RouteAspectTestConfiguration {

        @Bean
        AnnotatedProbe annotatedProbe() {
            return new AnnotatedProbe();
        }

        @Bean
        PlainProbe plainProbe() {
            return new PlainProbe();
        }
    }

    /** 标注了注解的 bean，应被切面代理。 */
    @ReadOnlyRoute
    static class AnnotatedProbe {
        /** 模拟一个查询方法。 */
        public String querySomething() {
            return "annotated";
        }
    }

    /** 未标注注解的 bean，不应被该切面代理。 */
    static class PlainProbe {
        /** 模拟一个无关方法。 */
        public String querySomething() {
            return "plain";
        }
    }
}
