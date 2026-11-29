# Phase 1 分布式容器编排与跨进程契约底座

本目录由 **成员 A**（编排与脚本）与 **成员 B**（`mysql/`、`nginx/`）按子目录隔离协作：

| 路径 | 归属 | 说明 |
| :--- | :--- | :--- |
| `docker-compose.phase1.yml` | **成员 A 独占** | 15 容器统一编排（5 业务进程 + Tomcat/Nginx/Frontend + 中间件） |
| `start-phase1.sh` / `stop-phase1.sh` | **成员 A 独占** | Ubuntu 环境按主从→Flyway→复制→多实例顺序一键启停 |
| `mysql/`（`master/`、`slave/`、`init/`） | **成员 B 独占** | MySQL 主从分目录配置与复制账号初始化脚本 |
| `nginx/`（`lb-*.conf`、`lb-common.inc`、`conf.d/`） | **成员 B 独占** | 三套负载均衡算法模板与运行时 `conf.d/active.conf` 挂载目录 |

---

## 一、与成员 B 前置（`feat/phase1-g2-b-config`）对齐的目录级挂载约定

1. **`mysql-master`**：
   - `./mysql/master:/etc/mysql/conf.d:ro`（`server-id = 1`、GTID + ROW Binlog）
   - `./mysql/init:/docker-entrypoint-initdb.d:ro`（仅主库创建 `repl` 复制账号）
2. **`mysql-slave`**：
   - `./mysql/slave:/etc/mysql/conf.d:ro`（`server-id = 2`、`read_only = 1`、不挂载 `init/`）
   - **从库不跑 Flyway**：连从库的进程均设置 `SPRING_FLYWAY_ENABLED=false`，避免产生本地 GTID 破坏复制一致性。
3. **`nginx-lb`**：
   - `./nginx:/etc/nginx/templates:ro`（供三套模板 `include /etc/nginx/templates/lb-common.inc;`）
   - `./nginx/conf.d:/etc/nginx/conf.d`（运行期存放生效的 `active.conf`）
   - **联调备注**：当前 `lb-common.inc` 代理 `/api/` 并支持 WebSocket 升级头；若后续需经 `18080` 直接代理 `/ws/dashboard`，由成员 B 在 `lb-common.inc` 补充 `location /ws/` 代理块即可，无需修改 `docker-compose.phase1.yml`。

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
| `report-service` | `127.0.0.1:18093` | `8080` | 支持 `MES_MAIN_CLASS`（`MES_REPORT_MAIN_CLASS` 覆盖）、`SPRING_PROFILES_ACTIVE`、`SPRING_FLYWAY_ENABLED=false`、`MES_DB_URL` 直连 `mysql-slave:3306`、`MES_DASHBOARD_MQ_CONSUMER_ENABLED=true`、`MES_ANDON_TIMEOUT_SCAN_ENABLED=false` |
| `rag-service` | `127.0.0.1:18094` | `8080` | 支持 `MES_MAIN_CLASS`（`MES_RAG_MAIN_CLASS` 覆盖）、`MES_DB_URL` 连 `mysql-master:3306`、`MES_DASHBOARD_MQ_CONSUMER_ENABLED=false`、`MES_ANDON_TIMEOUT_SCAN_ENABLED=false` |
| `rmi-service` | `127.0.0.1:11099` | `1099` | `profile: rmi`；`RMI_SERVER_HOST=rmi-service`、直连 `mysql-master:3306` 查计件规则 |
| `tomcat-1` | `127.0.0.1:18081` | `8080` | 挂载 `../../webservice-tomcat/target:/opt/mes-ws-dist:ro`，`MES_BACKEND_API_BASE=http://backend-1:8080` |
| `tomcat-2` | `127.0.0.1:18082` | `8080` | 挂载 `../../webservice-tomcat/target:/opt/mes-ws-dist:ro`，`MES_BACKEND_API_BASE=http://backend-2:8080` |
| `nginx-lb` | `127.0.0.1:18080` | `80` | 默认拷贝 `lb-round-robin.conf` 至 `conf.d/active.conf` |
| `frontend` | `0.0.0.0:80` | `80` | Vue 前端容器，通过网络别名 `backend` 访问 `backend-1:8080` |
| `neo4j` | `127.0.0.1:7474` / `7687` | `7474` / `7687` | `profile: neo4j`（选做按需启用） |

---

## 三、快速启停

```bash
cd deploy/phase1
./start-phase1.sh          # 按顺序启动基础设施 + 初始化主从复制 + 启动应用与代理
./stop-phase1.sh           # 停止并清理容器（保留数据卷）
./stop-phase1.sh --volumes # 停止并清空数据卷（重做主从初始化时使用）
```

---

## 四、面向成员 B 的联调协同约定（避免重复开发）

1. **大屏 MQ 消费端已就位**：`module/report/dashboard/DashboardRefreshMqListener` 已实现并挂载 `@ConditionalOnExpression("${mes.mq.enabled:false} and ${mes.report.dashboard.mq-consumer-enabled:false}")`，拆分 `ReportServiceApplication` 后会自动扫描启用，**成员 B 无需再在 `report` 模块重复声明第二个 `dashboard.refresh` 监听器**。
2. **`MES_REPORT_MAIN_CLASS` 切换启动类**：`backend-java/Dockerfile` 已支持通过环境变量 `MES_MAIN_CLASS` 切换入口类；B 完成 `ReportServiceApplication` 后，只需配置 `MES_REPORT_MAIN_CLASS=com.badminton.mes.ReportServiceApplication` 与 `MES_REPORT_PROFILES=report` 即可运行独立只读进程。
3. **健康检查与只读保护**：`report-service` / `rag-service` 健康检查兼容 `200` 与 `401`，且在未拆分前已通过 `MES_ANDON_TIMEOUT_SCAN_ENABLED=false` 屏蔽从库写入。
