package com.badminton.mes.module.report.boot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * report-service 独立启动类：只提供只读报表与大屏聚合接口。
 *
 * <p><b>为什么单独拆一个进程：</b>
 * 报表与大屏是典型的「重聚合、高并发、读多写少」负载，SQL 往往要扫大范围数据。
 * 把它与写业务放在同一进程里，会与报工、派工等写操作争抢同一个连接池与 JVM 堆；
 * 而且报表的长查询会拖慢写接口的响应。拆开后可以独立扩缩容、独立调 JVM 参数。
 *
 * <p><b>扫描范围刻意收窄：</b>
 * 只扫 {@code com.badminton.mes.common} 与 {@code com.badminton.mes.module.report}。
 * 这是拆分成败的关键——如果还能扫到其他业务模块的 Entity/Repository，
 * 那就不是拆分，只是把单体复制了一份。
 * 为此 report 模块内所有跨模块查询都已改为裸 SQL（见
 * {@code SceneRepairQueryRepository}），不再依赖任何外部 JPA 实体。
 *
 * <p><b>排除的自动配置：</b>
 * <ul>
 *   <li>{@link DataSourceAutoConfiguration}：数据源由
 *       {@code ReadWriteRoutingConfig} 或单数据源配置提供，
 *       不能让 Boot 再按默认规则建一个；</li>
 *   <li>{@link HibernateJpaAutoConfiguration}：report 全程使用
 *       {@code NamedParameterJdbcTemplate}，没有 Entity，不需要 JPA；</li>
 *   <li>{@link FlywayAutoConfiguration}：report 没有自己的表，
 *       迁移脚本由主应用负责。</li>
 *   <li>{@link DataJpaRepositoriesAutoConfiguration}：只要 classpath 上有
 *       {@code JpaRepository} 且存在任意 DataSource，它就会激活并注册一个依赖
 *       {@code entityManagerFactory} 的 {@code jpaSharedEM} 代理。我们已排除
 *       {@link HibernateJpaAutoConfiguration}，该代理就会找不到依赖而启动失败
 *       （报错形如 "A component required a bean named 'entityManagerFactory'"）。
 *       因此必须一并排除——report 全程用 {@code NamedParameterJdbcTemplate}，
 *       本来也不需要 Spring Data JPA。</li>
 *   <li>{@link DataRedisRepositoriesAutoConfiguration}：Boot 会默认扫描主类所在包
 *       （{@code com.badminton.mes}）下的所有 Repository 接口。report 进程虽然只扫
 *       {@code common} + {@code report}，但 Redis 仓库自动配置仍会把全项目的
 *       Repository 捞进来做「是否可作为 Redis 仓库」的判断，启动日志里会刷出
 *       几十行 "Could not safely identify store assignment"。排除它即可让
 *       report 的启动日志保持干净，也避免误注册。</li>
 * </ul>
 *
 * <p><b>为什么启动类放在 {@code module.report.boot} 而不是 {@code com.badminton.mes}：</b>
 * 测试里的 {@code @WebMvcTest} / {@code @SpringBootTest} 会在测试类所在包的**祖先包**中
 * 查找唯一的 {@code @SpringBootConfiguration}。若本类与 {@code MesApplication} 同在
 * {@code com.badminton.mes}，两者都会成为候选，导致全项目 17 个切片测试报
 * {@code IllegalStateException: Found multiple @SpringBootConfiguration}。
 * 放到 {@code module.report.boot} 后，它是各业务模块包的**兄弟**而非祖先，
 * 因此不会被测试探测到，主应用的测试配置不受任何影响。
 *
 * <p>端口默认 18093，见 {@code application-report.yml}。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Profile("report")
@EnableScheduling
@SpringBootApplication(
        scanBasePackages = {
                "com.badminton.mes.common",
                "com.badminton.mes.module.report"
        },
        exclude = {
                DataSourceAutoConfiguration.class,
                HibernateJpaAutoConfiguration.class,
                DataJpaRepositoriesAutoConfiguration.class,
                DataRedisRepositoriesAutoConfiguration.class,
                FlywayAutoConfiguration.class
        })
public class ReportServiceApplication {

    /**
     * 进程入口。
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(ReportServiceApplication.class, args);
    }
}
