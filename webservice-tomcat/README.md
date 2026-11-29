# webservice-tomcat（ERP 工单接入 JAX-WS Web Service 模块）

本目录为独立 Maven WAR 模块（`<packaging>war</packaging>`），构建 `mes-ws.war` 并部署至外置 `tomcat:10.1-jdk21` 容器（端口 `18081` / `18082`）：

- `com.badminton.mes.ws`：`@WebService` 服务端契约与实现，暴露 `queryWorkOrderStatus`（只读查询从库工单状态）与 `createWorkOrder`。
- `com.badminton.mes.ws.client`：`BackendApiClient`（基于 JDK `HttpClient`），将 SOAP `createWorkOrder` 协议适配转发至 `backend-api` 的 `POST /api/integration/work_orders`。
- `src/main/webapp/WEB-INF/`：WAR 部署描述文件（`web.xml` 与 JAX-WS/CXF 端点配置）。

## 关键设计约束

- **Jakarta EE 命名空间**：Tomcat 10.1 + JDK 21 环境必须使用 `jakarta.jws.*`（而非 `javax.jws.*`）。
- **协议适配定位**：不复制 `backend-api` 的幂等写入与审计逻辑，仅作为 SOAP→HTTP 协议适配层，保障本地事务与 `uk_external_source_order` 唯一约束一致。
