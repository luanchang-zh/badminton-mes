# webservice-tomcat（ERP 工单接入 JAX-WS Web Service 模块）

本目录为独立 Maven WAR 模块（`<packaging>war</packaging>`），构建 `target/mes-ws.war` 并部署至外置 `tomcat:10.1-jdk21` 容器（端口 `18081` / `18082`）：

- `com.badminton.mes.ws.MesWorkOrderWebService`：`@WebService`（`jakarta.jws.*`），暴露 `queryWorkOrderStatus`（只读查询从库 `prod_work_order`）与 `createWorkOrder`。
- `com.badminton.mes.ws.client.BackendApiClient`：基于 JDK `HttpClient`，将 SOAP `createWorkOrder` 协议适配转发至 `backend-api` 的 `POST /api/integration/work_orders`。
- `src/main/java/com/badminton/mes/ws/MesWsCxfServlet.java` + `src/main/webapp/WEB-INF/web.xml`：通过 Apache CXF 4.1 发布 `/mes-ws/services/workOrder?wsdl`。

## 构建 WAR 包

```bash
# 如宿主机未安装 Maven，可直接使用 Docker Maven 镜像构建：
docker run --rm -v "$(pwd)":/usr/src/app -w /usr/src/app \
  ${MES_DOCKER_MIRROR:-docker.m.daocloud.io/library}/maven:3.9-eclipse-temurin-21 \
  mvn clean package
```

构建完成后产出 `target/mes-ws.war`，`deploy/phase1/docker-compose.phase1.yml` 中的 `tomcat-1` 与 `tomcat-2` 会自动挂载部署。
