package com.badminton.mes.common.datasource;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 读写分离装配的开关行为验证。
 *
 * <p><b>最关键的一条是「开关关闭时 bean 拓扑不变」</b>：只要容器里出现
 * {@link LazyConnectionDataSourceProxy}，就说明包装生效了，而项目里既有的
 * {@code @DataJpaTest} 与 H2 测试上下文可能因此加载失败。因此本测试必须断言
 * 开关关闭时 DataSource 不是延迟代理类型。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("读写分离装配")
class ReadWriteRoutingConfigTest {

    /** 同时加载自动配置与本次配置类，模拟真实启动场景。 */
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class))
            .withUserConfiguration(ReadWriteRoutingConfig.class, PropertiesRegistrar.class)
            .withPropertyValues(
                    "spring.datasource.url=jdbc:h2:mem:routing-test;DB_CLOSE_DELAY=-1",
                    "spring.datasource.driver-class-name=org.h2.Driver",
                    "spring.datasource.username=sa",
                    "spring.datasource.password=");

    /**
     * 属性类注册器。
     *
     * <p>{@link ApplicationContextRunner} 不做组件扫描，因此生产代码里
     * {@code @Component} 标注的 {@link ReadWriteRoutingProperties} 不会被自动注册，
     * 需要在此显式声明，否则断言属性无法注入。
     */
    @Configuration
    @EnableConfigurationProperties(ReadWriteRoutingProperties.class)
    static class PropertiesRegistrar {
    }

    @Test
    @DisplayName("开关关闭时 DataSource 不是延迟代理，bean 拓扑未被改变")
    void keepsOriginalDataSourceWhenDisabled() {
        contextRunner
                .withPropertyValues("mes.datasource.read-write-routing.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(DataSource.class);
                    assertThat(context.getBean(DataSource.class))
                            .isNotInstanceOf(LazyConnectionDataSourceProxy.class);
                });
    }

    @Test
    @DisplayName("开关缺失时同样不包装 DataSource")
    void keepsOriginalDataSourceWhenPropertyMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(DataSource.class);
            assertThat(context.getBean(DataSource.class))
                    .isNotInstanceOf(LazyConnectionDataSourceProxy.class);
        });
    }

    @Test
    @DisplayName("开关关闭时不装配切面")
    void doesNotCreateAspectWhenDisabled() {
        contextRunner
                .withPropertyValues("mes.datasource.read-write-routing.enabled=false")
                .run(context ->
                        assertThat(context).doesNotHaveBean(ReadOnlyRouteAspect.class));
    }

    @Test
    @DisplayName("属性类默认关闭")
    void propertiesDefaultToDisabled() {
        contextRunner.run(context -> {
            ReadWriteRoutingProperties properties = context.getBean(ReadWriteRoutingProperties.class);
            assertThat(properties.isEnabled()).isFalse();
        });
    }
}
