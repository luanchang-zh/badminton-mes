# 目标

<!-- Change: b-g2-datasource-cache-skeleton -->
为成员 B 的第一阶段 G2 交付铺好代码骨架：新增 `common/datasource/` 读写分离设施与 `common/cache/` Memcached 抽象，两者都由 Feature Flag 控制且**默认关闭**。开关关闭时 Bean 拓扑与改造前完全一致，保证现有 181 个测试源文件不受影响；开关打开时才启用从库路由与缓存客户端。

本次只交付「可切换的空壳」，不接入任何真实热点数据、不做 report-service 拆分，因此交付后系统行为与改造前等价，但 W2 只需填实现与打开开关即可验证读写分离与缓存命中。

> 用户原始需求：
> 完成分支二：B 的 G2 代码骨架（读写分离 + Memcached 缓存）
> 
> 背景：G0（LoginSession 迁移到 common/security）与 G1（Log4j2 + spring-boot-starter-amqp）已由 A 和 C 合入 main，B 的代码骨架可以开始。
> 
> 要交付的内容：
> 1. common/datasource/ 读写分离骨架
>    - ReadOnlyRoute 注解（标记只读方法）
>    - DataSourceContextHolder（ThreadLocal 保存当前路由键）
>    - ReadWriteRoutingDataSource extends AbstractRoutingDataSource
>    - 配置类：必须用 LazyConnectionDataSourceProxy 包住 RoutingDataSource，否则 144 处 @Transactional(readOnly=true) 的路由完全失效
>    - 开关 mes.datasource.read-write-routing.enabled 默认 false
>    - 开关关闭时必须保持原 bean 拓扑（不做任何包装），保证 181 个测试不受影响
> 
> 2. common/cache/ Memcached 骨架
>    - MemcachedCacheClient 接口（get / set / add / delete / getOrLoad）
>    - NoOpMemcachedCacheClient 空实现，默认装配
>    - 真实实现需要 xmemcached 依赖，但真实缓存的热点数据接入放到 W2，本次只做骨架
>    - 开关 mes.cache.memcached.enabled 默认 false
> 
> 3. application.yml 追加配置块
>    - mes.cache.memcached.*（enabled / servers / default-ttl-seconds）
>    - mes.datasource.read-write-routing.*（enabled / slave-url / slave-username / slave-password）
>    - 只追加不重排，块顺序按 mq -> wage -> erp -> cache -> datasource
> 
> 明确不做：
> - 不做 report-service 拆分（W4）
> - 不做 Memcached 真实热点数据接入（W2）
> - 不改动任何 dal/repository 目录
> - 不改 frontend-web/nginx.conf
> - 不改 WageSettlementServiceImpl / WageSettlementCalculator

# 范围

## 目录结构

### 新建

- `backend-java/src/main/java/com/badminton/mes/common/datasource/ReadOnlyRoute.java` — 只读路由注解，标记需要路由到从库的方法
- `backend-java/src/main/java/com/badminton/mes/common/datasource/DataSourceContextHolder.java` — ThreadLocal 保存当前路由键，提供 set/clear/get
- `backend-java/src/main/java/com/badminton/mes/common/datasource/ReadWriteRoutingDataSource.java` — 继承 `AbstractRoutingDataSource`，按 ThreadLocal 选择主/从
- `backend-java/src/main/java/com/badminton/mes/common/datasource/ReadWriteRoutingProperties.java` — 绑定 `mes.datasource.read-write-routing.*`
- `backend-java/src/main/java/com/badminton/mes/common/datasource/ReadWriteRoutingConfig.java` — 开关开启时装配 Routing + `LazyConnectionDataSourceProxy` + AOP 切面
- `backend-java/src/main/java/com/badminton/mes/common/datasource/ReadOnlyRouteAspect.java` — 切面：只拦截 `@ReadOnlyRoute`，在方法执行前设置显式路由键、执行后清理（`@Transactional(readOnly=true)` 不在此处理）
- `backend-java/src/main/java/com/badminton/mes/common/cache/MemcachedCacheClient.java` — 缓存客户端接口（get / set / add / delete / getOrLoad）
- `backend-java/src/main/java/com/badminton/mes/common/cache/NoOpMemcachedCacheClient.java` — 空实现，默认装配，所有读返回 miss、所有写为 no-op
- `backend-java/src/main/java/com/badminton/mes/common/cache/MemcachedProperties.java` — 绑定 `mes.cache.memcached.*`

### 修改

- `backend-java/src/main/resources/application.yml` — 在 `mes:` 块内追加 `cache` 与 `datasource` 两个子块，位置在既有 `erp` 块之后、`report` 块之前；不重排任何既有键
- `backend-java/build.gradle` — 追加 `xmemcached` 与 `commons-pool2` 依赖（G1 已通过，可安全追加；本次仅声明依赖，真实客户端实现放 W2）

### 删除

无。

### 明确不建

- **不做 `report-service` 拆分**：属 W4 任务，且依赖从库复制跑通（B 的 W2 交付）。
- **不接入 Memcached 真实热点数据**：工艺路线与产品基础资料的缓存接入放 W2，本次只留接口与 NoOp 实现，避免在骨架阶段就引入缓存一致性问题。
- **不新建 XMemcached 客户端实现类**：`xmemcached` 依赖声明后，真实实现（连接池、序列化、异常降级）需要配合 W2 的写入时机设计，现在写等于写两遍。
- **不改任何 `module/*/dal/repository/`**：本次不碰数据访问层，读写分离通过 AOP 在 service 层生效。
- **不在 `common/` 下引入 `module.*` 依赖**：拆服务前提，违反即失败。

# 非目标

- 不顺带优化现有 N+1 查询或补索引（属 B 的 W5 性能调优）。
- 不改 `WageSettlementServiceImpl` / `WageSettlementCalculator`（A 已冻结，B 永不写入）。
- 不改 `frontend-web/nginx.conf`（C 独占）。
- 不改 `deploy/phase1/docker-compose.phase1.yml`（A 独占）。
- 不做 Neo4j、不做压测、不做 `report-service` 的 3 处 JPA→裸 SQL 改造。

# 验收示例

- 当两个开关都保持默认值（`mes.datasource.read-write-routing.enabled=false`、`mes.cache.memcached.enabled=false`）时，`./gradlew test` 全绿，与改造前基线一致。
- 当开关关闭时，Spring 容器中只有一个 `DataSource` Bean 且其类型不是 `LazyConnectionDataSourceProxy`，即 bean 拓扑未被改变。
- 当 `mes.datasource.read-write-routing.enabled=true` 时，容器中存在 `LazyConnectionDataSourceProxy` 类型的 `@Primary` DataSource，其内部委托给 `ReadWriteRoutingDataSource`。
- 当开关开启且方法被 `@ReadOnlyRoute` 标注时，方法执行期间 `DataSourceContextHolder` 的路由键为 `SLAVE`，执行结束后被清理为 `null`。
- 当开关开启且方法带 `@Transactional(readOnly=true)`（但无 `@ReadOnlyRoute`）时，`determineCurrentLookupKey()` 通过 `TransactionSynchronizationManager.isCurrentTransactionReadOnly()` 判定为只读，返回 `SLAVE`；该判定不依赖切面顺序，也不改动 144 处既有注解。
- 当开关开启且外层是写事务（`readOnly=false`）时，即使内层方法标了 `@ReadOnlyRoute`，显式路由键优先；若内层未标，则由 `isCurrentTransactionReadOnly()` 返回 false 而路由到 `MASTER`，保证「同一事务内读一律主库」。
- 当开关关闭时，`@ReadOnlyRoute` 注解存在也不产生任何效果，不抛异常、不改变数据源。
- `MemcachedCacheClient` 在开关关闭时装配为 `NoOpMemcachedCacheClient`，其 `get` 永远返回 `Optional.empty()`，`set`/`add`/`delete` 不抛异常且无副作用。
- `getOrLoad` 在 NoOp 实现下每次都调用 loader（等价于无缓存），且把 loader 的返回值原样返回（包括 null 时不报错）。
- `application.yml` 追加后仍可被 Spring Boot 正常解析：启动应用不报配置绑定错误，`mes.cache.memcached.enabled` 与 `mes.datasource.read-write-routing.enabled` 均为 `false`。
- `common/datasource/` 与 `common/cache/` 下的任何文件都不 import `com.badminton.mes.module.*`。
- 新增类均有类级 Javadoc 说明职责，公开方法均有方法级 Javadoc（符合项目注释规约）。
