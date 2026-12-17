# Phase 1 分布式容器编排与跨进程契约底座

本目录由 **成员 A**（编排与脚本）与 **成员 B**（`mysql/`、`nginx/`）按子目录隔离协作：

| 路径 | 归属 | 说明 |
| :--- | :--- | :--- |
| `docker-compose.phase1.yml` | **成员 A 独占** | 15 容器统一编排（5 业务进程 + Tomcat/Nginx/Frontend + 中间件） |
| `start-phase1.sh` / `stop-phase1.sh` | **成员 A 独占** | Ubuntu 环境按主从→Flyway→复制→多实例顺序一键启停 |
| `mysql/init/` | **成员 B 独占** | 复制账号初始化脚本（主从参数已改由 compose 的 `command` 传入，见下） |
| `nginx/`（`lb-*.conf`、`lb-common.inc`、`conf.d/`） | **成员 B 独占** | 三套负载均衡算法模板与运行时 `conf.d/active.conf` 挂载目录 |

---

## 一、与成员 B 前置（`feat/phase1-g2-b-config`）对齐的目录级挂载约定

1. **`mysql-master`**：
   - 主从参数通过 compose 的 `command` 直接传给 `mysqld`（`--server-id=1`、`--gtid-mode=ON` 等），
     **不再挂载 `master.cnf`**
   - `./mysql/init:/docker-entrypoint-initdb.d:ro`（仅主库创建 `repl` 复制账号）
2. **`mysql-slave`**：
   - 参数同样通过 `command` 传入（`--server-id=2`、`--read-only=1`），不挂载 `init/`
   - **刻意不设 `MYSQL_DATABASE` / `MYSQL_USER`**：否则镜像会在从库本地建库建用户，
     DDL 写入本地 binlog，重放主库同名 `CREATE USER` 时报 `errno 1396` 中断复制
   - **从库不跑 Flyway**：连从库的进程均设置 `SPRING_FLYWAY_ENABLED=false`，避免产生本地 GTID 破坏复制一致性。

> **为什么放弃 cnf 挂载**：Windows + Docker Desktop 的 bind mount 会把文件
> 呈现为 777 权限，MySQL 出于安全会**静默忽略 world-writable 的配置文件**
> （日志只有一行 `World-writable config file ... is ignored`）。
> 表现为从库 `server-id` 仍是 1、复制起不来且无明确报错。
> 详细排查过程见 `mysql/README.md`。


3. **`nginx-lb`**：
   - `./nginx:/etc/nginx/templates:ro`（供三套模板 `include /etc/nginx/templates/lb-common.inc;`）
   - `./nginx/conf.d:/etc/nginx/conf.d`（运行期存放生效的 `active.conf`）
   - `lb-common.inc` 已同时代理 `/api/` 与 `/ws/`：前者用于业务接口，后者专供大屏 WebSocket
     （独立 `proxy_buffering off` + 3600s 长超时，不能用 `/api/` 的 240s）。无需修改 `docker-compose.phase1.yml`。

---

## 二、15 容器端口与跨进程环境变量约定表

| 容器服务 | 宿主机映射 | 容器端口 | 关键环境变量约定（A/B 契约） |
| :--- | :--- | :--- | :--- |
| `mysql-master` | `127.0.0.1:13307` | `3306` | `MYSQL_DATABASE=badminton_mes`, `MYSQL_ROOT_PASSWORD`, `MYSQL_USER=mes`, `MYSQL_PASSWORD` |
| `mysql-slave` | `127.0.0.1:13308` | `3306` | 依赖 `mysql-master` 健康后，由 `start-phase1.sh` 幂等初始化 GTID 复制 |
| `redis` | `127.0.0.1:16379` | `6379` | `MES_REDIS_HOST=redis`, `MES_REDIS_PORT=6379` |
| `memcached` | `127.0.0.1:11211` | `11211` | `MES_MEMCACHED_SERVERS=memcached:11211`, `MES_CACHE_MEMCACHED_ENABLED=false` |
| `rabbitmq` | `127.0.0.1:5672` / `15672` | `5672` / `15672` | `MES_MQ_HOST=rabbitmq`, `MES_MQ_PORT=5672`, `MES_MQ_USERNAME=mes`, `MES_MQ_PASSWORD` |
| `backend-1` | `127.0.0.1:18091` | `8080` | 连 `mysql-master` 执行 Flyway；附带 `MES_DB_SLAVE_URL`、`MES_DB_SLAVE_USERNAME/PASSWORD`、`MES_DATASOURCE_RW_ENABLED`、`MES_MQ_ENABLED`、`MES_DASHBOARD_MQ_CONSUMER_ENABLED=false`；网络别名 `backend` |
| `backend-2` | `127.0.0.1:18092` | `8080` | `SPRING_FLYWAY_ENABLED=false`、`MES_DASHBOARD_MQ_CONSUMER_ENABLED=false`（等待 `backend-1` 健康后启动） |
| `report-service` | `127.0.0.1:18093` | `8080` | 启动 `ReportServiceApplication`，使用 `report` 配置和 `MES_DB_SLAVE_URL`；可用 `compose.report-service.yml` 挂载独立 jar 验证 |
| `rag-service` | `127.0.0.1:18094` | `8080` | 支持 `MES_MAIN_CLASS`（`MES_RAG_MAIN_CLASS` 覆盖）、`MES_DB_URL` 连 `mysql-master:3306`、`MES_DASHBOARD_MQ_CONSUMER_ENABLED=false`、`MES_ANDON_TIMEOUT_SCAN_ENABLED=false` |
| `rmi-service` | `127.0.0.1:11099` | `1099` | `profile: rmi`；`RMI_SERVER_HOST=rmi-service`、直连 `mysql-master:3306` 查计件规则 |
| `tomcat-1` | `127.0.0.1:18081` | `8080` | 挂载 `../../webservice-tomcat/target:/opt/mes-ws-dist:ro`，`MES_BACKEND_API_BASE=http://backend-1:8080` |
| `tomcat-2` | `127.0.0.1:18082` | `8080` | 挂载 `../../webservice-tomcat/target:/opt/mes-ws-dist:ro`，`MES_BACKEND_API_BASE=http://backend-2:8080` |
| `nginx-lb` | `127.0.0.1:18080` | `80` | 默认拷贝 `lb-round-robin.conf` 至 `conf.d/active.conf` |
| `frontend` | `0.0.0.0:80` | `80` | 大屏 REST 与 WebSocket 由 `report-service:8080` 提供，其余 API 经网络别名 `backend` 访问 `backend-1:8080` |
| `neo4j` | `127.0.0.1:7474` / `7687` | `7474` / `7687` | `profile: neo4j`（选做按需启用） |

> 完整编排使用后端镜像中的独立报表启动类。本地可以构建报表 jar，由 `compose.report-service.yml` 挂载验证。
>
> ```bash
> cd backend-java && ./gradlew bootReportJar -x test
> # 产物：build/libs/badminton-mes-report-1.0.0.jar
> ```
>
> 报表进程只扫描 `common` 和 `module.report`，使用只读连接池查询从库。

---

## 三、快速启停

```bash
cd deploy/phase1
./start-phase1.sh          # 按顺序启动基础设施 + 初始化主从复制 + 启动应用与代理
./stop-phase1.sh           # 停止并清理容器（保留数据卷）
./stop-phase1.sh --volumes # 停止并清空数据卷（重做主从初始化时使用）
```

---

## 四、大屏压缩与消息联调

1. 用 `MES_MQ_ENABLED=true ./start-phase1.sh` 开启报工审核事件的发布与消费。`dashboard.refresh` 由 `report-service` 消费，刷新成功后按 `eventId` 去重。
2. 从前端入口访问 `/api/report/dashboard/overview`，并连接同源 `/ws/dashboard`。审批报工后，查看带有 `triggerSource=MQ_REPORT_APPROVED` 的 WebSocket 消息。
3. 在浏览器网络面板检查首页、JS、CSS 或大屏 JSON 响应的 `Content-Encoding: gzip`。大屏 WebSocket 首次发送全量快照，后续发送发生变化的数据分区。

### 本地单库环境只联调大屏

在项目根目录使用 `docker-compose.yml`，并在现有 Compose 文件之后追加 `-f compose.dashboard-mq.yml`。为该项目配置独立的 `MES_MQ_PASSWORD`，通过本地环境文件传入。首次启动需要构建包含报工发布端的后端镜像。勿对同一个项目同时使用这份单库覆盖文件和 Phase 1 主从编排。

业务后端发布消息，只有 `screen-report` 消费大屏队列。前端把 `/api/report/dashboard/` 和 `/ws/dashboard` 同时转给它。RabbitMQ 只在 Compose 内网提供服务。独立 Vite 开发时可用 `MES_DASHBOARD_UPSTREAM=127.0.0.1:18093` 指定已映射到宿主机的报表地址，未设置时两个入口均访问本机 8080。

使用 Node 22 及以上版本，将本地登录令牌放入当前终端的 `MES_SCREEN_TOKEN` 环境变量，在项目根目录运行下列命令。地址和容器名按实际环境替换。

```sh
node tests/dashboard-mq.integration.mjs http://127.0.0.1:18083 badminton-main-screen-rabbitmq-1
```

脚本检查 HTML、JS、CSS、JSON 的 gzip，以及 WebSocket 首帧、MQ 刷新和重复投递。两次投递使用同一事件 ID，通过默认交换机直接发到 `dashboard.refresh`，不会写入报工或工资记录。验证完整发布链路时，另在测试库提交一笔报工，检查 `mes.report.approved` 路由及大屏顶部的“最近报工推送”时间。
