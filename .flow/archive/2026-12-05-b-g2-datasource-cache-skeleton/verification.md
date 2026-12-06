# 验收报告：b-g2-datasource-cache-skeleton

## 当前结果

- 结果：**pass**（当前阶段：`verified`）
- 验收轮次：1
- 验收包摘要：`1701b103ff6721fe`
- 同失败连续次数：0
- 更新时间：2026-12-05T08:06:21Z
- 摘要：二轮独立只读验收通过：12 条验收标准全部 pass，三个 concern 均已修复并有测试锁定，完整测试 186 类/1125 用例/0 失败，三个 flow check 均 PASS 且无 stale。

## 逐项验收明细

| 编号 | 结果 | 来源 | 验收项 | 依据 |
| --- | --- | --- | --- | --- |
| A1 | passed | brief.md | 当两个开关都保持默认值（`mes.datasource.read-write-routing.enabled=false`、`mes.cache.memcached.enabled=false`）时，`./gradlew test` 全绿，与改造前基线一致。 | ./gradlew test 全绿：186 个测试类、1125 个测试、0 失败 0 错误；两个开关默认关闭，与改造前基线一致（backend-java/build/test-results） |
| A2 | passed | brief.md | 当开关关闭时，Spring 容器中只有一个 `DataSource` Bean 且其类型不是 `LazyConnectionDataSourceProxy`，即 bean 拓扑未被改变。 | ReadWriteRoutingConfigTest.keepsOriginalDataSourceWhenDisabled 断言开关关闭时 DataSource 唯一且非 LazyConnectionDataSourceProxy（ReadWriteRoutingConfigTest.java） |
| A3 | passed | brief.md | 当 `mes.datasource.read-write-routing.enabled=true` 时，容器中存在 `LazyConnectionDataSourceProxy` 类型的 `@Primary` DataSource，其内部委托给 `ReadWriteRoutingDataSource`。 | dataSource() 返回 CloseableRoutingDataSource 并标注 @Primary，内部委托 ReadWriteRoutingDataSource（ReadWriteRoutingConfig.java:49） |
| A4 | passed | brief.md | 当开关开启且方法被 `@ReadOnlyRoute` 标注时，方法执行期间 `DataSourceContextHolder` 的路由键为 `SLAVE`，执行结束后被清理为 `null`。 | 切面在 proceed 前 set(SLAVE)，finally 中 restore(previous)；DataSourceContextHolderTest 覆盖嵌套还原（ReadOnlyRouteAspect.java:44） |
| A5 | passed | brief.md | 当开关开启且方法带 `@Transactional(readOnly=true)`（但无 `@ReadOnlyRoute`）时，`determineCurrentLookupKey()` 通过 `TransactionSynchronizationManager.isCurrentTransactionReadOnly()` 判定为只读，返回 `SLAVE`；该判定不依赖切面顺序，也不改动 144 处既有注解。 | determineCurrentLookupKey 读 isCurrentTransactionReadOnly()；readOnlyTransactionRoutesToSlave 覆盖（ReadWriteRoutingDataSource.java:80） |
| A6 | passed | brief.md | 当开关开启且外层是写事务（`readOnly=false`）时，即使内层方法标了 `@ReadOnlyRoute`，显式路由键优先；若内层未标，则由 `isCurrentTransactionReadOnly()` 返回 false 而路由到 `MASTER`，保证「同一事务内读一律主库」。 | 写事务保护位于显式路由之前，写事务内一律 MASTER（ReadWriteRoutingDataSource.java:70） |
| A7 | passed | brief.md | 当开关关闭时，`@ReadOnlyRoute` 注解存在也不产生任何效果，不抛异常、不改变数据源。 | 切面有类级 @ConditionalOnProperty(havingValue=true)，开关关闭时不装配（ReadOnlyRouteAspect.java:29） |
| A8 | passed | brief.md | `MemcachedCacheClient` 在开关关闭时装配为 `NoOpMemcachedCacheClient`，其 `get` 永远返回 `Optional.empty()`，`set`/`add`/`delete` 不抛异常且无副作用。 | havingValue=false/matchIfMissing=true 时装配 NoOp；单测覆盖 get 恒空与写无副作用（MemcachedCacheConfig.java:36） |
| A9 | passed | brief.md | `getOrLoad` 在 NoOp 实现下每次都调用 loader（等价于无缓存），且把 loader 的返回值原样返回（包括 null 时不报错）。 | NoOp getOrLoad 直接 return loader.get()，每次必调、null 原样返回（NoOpMemcachedCacheClient.java:84） |
| A10 | passed | brief.md | `application.yml` 追加后仍可被 Spring Boot 正常解析：启动应用不报配置绑定错误，`mes.cache.memcached.enabled` 与 `mes.datasource.read-write-routing.enabled` 均为 `false`。 | yml 与 @ConfigurationProperties prefix 严格对应，两个 enabled 默认 false（application.yml:98） |
| A11 | passed | brief.md | `common/datasource/` 与 `common/cache/` 下的任何文件都不 import `com.badminton.mes.module.*`。 | 两个包全量检索 com.badminton.mes.module 无命中（common/datasource, common/cache） |
| A12 | passed | brief.md | 新增类均有类级 Javadoc 说明职责，公开方法均有方法级 Javadoc（符合项目注释规约）。 | 11 个生产类均有类级与公开方法级 Javadoc（common/datasource, common/cache） |

## 执行检查记录

| ID | 命令 | 状态 | 退出码 | 耗时 |
| --- | --- | --- | ---: | ---: |
| gradle-test-full | `cmd /c "cd /d backend-java && gradlew.bat test"` | passed | 0 | 3556 ms |
| gradle-test-new-modules | `cmd /c "cd /d backend-java && gradlew.bat test --tests com.badminton.mes.common.datasource.* --tests com.badminton.mes.common.cache.*"` | passed | 0 | 17000 ms |
| gradle-test-dir | `cmd /c "cd /d backend-java && gradlew.bat test"` | passed | 0 | 216073 ms |

## 边界说明与保留限制

- 第一轮 concern 1（写事务连接钉死）已修复：determineCurrentLookupKey 首位加入写事务保护，写事务内一律 MASTER，并有 writeTransactionOverridesExplicitSlaveRoute 锁定。
- 第一轮 concern 2（enabled=true 无 bean）已修复：MemcachedCacheConfig 补齐 havingValue=true 分支，有 assemblesClientWhenEnabled 锁定。
- 第一轮 concern 3（连接池不释放）已修复：新增 CloseableRoutingDataSource 转发 close，@Bean 改 destroyMethod=close，有 CloseableRoutingDataSourceTest 锁定。
- ReadOnlyRoute 的 Javadoc 原先与修复后的优先级相反，已改为「写事务内本注解不生效」。
- 遗留：MemcachedCacheConfig 在 enabled=true 时返回 NoOp 占位，真实 XMemcached 客户端待 W2 实现，已在代码注释中标注。

