# rmi-service（计件核算 Java RMI 远程服务模块）

本目录为独立 Gradle 模块（JDK 21），实现计件单价核算远程对象服务化：

- `api/`：远程接口 `WageCalculationRemoteService`（继承 `java.rmi.Remote`）及 `Serializable` DTO，供服务端与消费方共享。
- `server/`：`UnicastRemoteObject` 服务端实现与 RMI Registry 启动入口，默认监听端口 `11099`。
- `client/`：RMI 调用客户端示例与 `RmiInvocationMonitor` 动态代理监控（`Proxy.newProxyInstance`）。

## 关键设计约束

- **数据源直连 MySQL 主库**：只读查询 `wage_piece_rate_rule` 时直接连主库，避免主从延迟导致同一批报工在不同时刻算出不同工资金额。
- **容器内回调地址**：Docker 启动参数必须显式指定 `-Djava.rmi.server.hostname=${RMI_SERVER_HOST}`。
