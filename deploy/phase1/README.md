# Phase 1 分布式容器编排入口

本目录归属成员 A（容器编排基座），负责第一阶段 15 容器的统一编排与一键启停脚本：

- `docker-compose.phase1.yml`：5 个自有业务进程 + 10 类中间件（合计 15 容器）统一编排。
- `start-phase1.sh` / `stop-phase1.sh`：Ubuntu 环境一键启动、健康检查与停止脚本。

## 端口与挂载约定

- 业务进程端口：`backend-1` (`18091`)、`backend-2` (`18092`)、`report-service` (`18093`)、`rag-service` (`18094`)、`rmi-service` (`11099`)、`tomcat-1` (`18081`)、`tomcat-2` (`18082`)、`nginx-lb` (`18080`)、`frontend` (`80`)。
- 中间件端口：`mysql-master` (`13307`)、`mysql-slave` (`13308`)、`redis` (`16379`)、`memcached` (`11211`)、`rabbitmq` (`5672`/`15672`)、`neo4j` (`7474`/`7687`)。
- 面向成员 B 的目录级挂载约定（禁止单文件挂载）：
  - MySQL 主从配置目录：`./mysql:/etc/mysql/conf.d:ro`
  - Nginx 负载均衡配置目录：`./nginx/conf.d:/etc/nginx/conf.d:ro`
