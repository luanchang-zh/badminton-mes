# MySQL 主从复制配置

## 目录结构

```text
mysql/
├── init/01-replication.sql  # 只在主库首次初始化时执行：创建 repl 复制账号
└── README.md
```

## 为什么用 `command` 传参，而不是挂载 cnf 文件

**这是本项目踩过的一个大坑，务必先读。**

最初的做法是为每个容器写一份 `master.cnf` / `slave.cnf`，挂载到
`/etc/mysql/conf.d/`。在本机（Windows + Docker Desktop）实测**完全失效**：
从库的 `server-id` 实际值仍是 1，与主库冲突，复制起不来，而且**没有明显报错**。

排查过程：

1. 容器内 `cat /etc/mysql/conf.d/slave.cnf` —— 内容正确
2. 怀疑 Windows 换行符（CRLF） —— 转成 LF 后仍然无效
3. 查 `docker logs` —— 找到关键行：

```text
mysqld: [Warning] World-writable config file '/etc/mysql/conf.d/slave.cnf' is ignored.
```

**根因**：Docker Desktop 在 Windows 上的 bind mount 会把文件呈现为 777 权限。
MySQL 出于安全考虑，**会静默忽略任何 world-writable 的配置文件**。
文件内容完全正确，但 MySQL 根本没读它。

**修复**：改用 `command` 直接传 mysqld 参数，绕开文件权限问题：

```yaml
  mysql-master:
    command:
      - mysqld
      - --server-id=1
      - --log-bin=mysql-bin
      - --binlog-format=ROW
      - --gtid-mode=ON
      - --enforce-gtid-consistency=ON
      # ...

  mysql-slave:
    command:
      - mysqld
      - --server-id=2
      - --relay-log=relay-bin
      - --read-only=1
      # ...
```

这样参数直接进进程的命令行，不受文件系统权限影响，在 Linux 与 Windows 上行为一致。

## 关键决策：从库不建库不建用户

从库**刻意不设置** `MYSQL_DATABASE` 和 `MYSQL_USER` 环境变量。

**原因**：官方镜像会按这两个变量在初始化时建库建用户，这些 DDL 会写入
**从库自己的本地 binlog**。等它重放主库的 `CREATE USER 'mes'@'%'` 时，
就会撞上已存在的同名用户，复制报 `errno 1396` 并中断（`Replica_SQL_Running: No`）。

从库保持空实例：库、用户、表结构全部通过 binlog 重放获得。
这也顺带避免了 GTID 集合不一致的问题。

## 关键决策：从库不跑 Flyway

| 角色 | Flyway | 表结构来源 |
| :--- | :--- | :--- |
| `mysql-master` | 执行 `db/migration` | 自己建，DDL 写入 binlog |
| `mysql-slave` | **`spring.flyway.enabled=false`** | binlog 重放获得 |

从库若自己执行 Flyway 的 DDL，会产生主库没有的**本地 GTID**。
用 `SOURCE_AUTO_POSITION=1` 启动复制时 GTID 集合不一致，复制会报错或静默跳过事务。

## 启动顺序（有依赖，不能乱）

```text
1. mysql-master 启动 → 等 healthy
2. 后端连主库，Flyway 建表（DDL 进 binlog）
3. mysql-slave 启动 → 配置并启动复制
4. 等复制追上（从库表结构与数据就绪）
5. 读写分离开启后，只读查询才会走到从库
```

## 初始化复制

```bash
docker exec phase1-mysql-slave-1 mysql -uroot -pchange-me-root -e "
CHANGE REPLICATION SOURCE TO
  SOURCE_HOST='mysql-master',
  SOURCE_USER='repl',
  SOURCE_PASSWORD='repl-change-me',
  SOURCE_AUTO_POSITION=1,
  SOURCE_SSL=1,
  SOURCE_SSL_VERIFY_SERVER_CERT=0;
START REPLICA;"
```

**为什么必须带 SSL 两项**：MySQL 8 默认认证插件是 `caching_sha2_password`，
它要求复制通道使用加密连接。不加这两项会看到
`Replica_IO_Running: Connecting`，主库日志报
`Authentication requires secure connection`。

## 验证

```bash
# 1. 复制线程状态
docker exec phase1-mysql-slave-1 mysql -uroot -pchange-me-root -e "SHOW REPLICA STATUS\G"   | grep -E "Replica_IO_Running|Replica_SQL_Running|Seconds_Behind_Source"
# 期望：两个 Running 都是 Yes，延迟接近 0

# 2. server-id 必须不同（本配置的根本目的）
docker exec phase1-mysql-master-1 mysql -uroot -pchange-me-root   -e "SELECT @@server_id, @@log_bin, @@gtid_mode;"
# 期望：1, 1, ON
docker exec phase1-mysql-slave-1 mysql -uroot -pchange-me-root   -e "SELECT @@server_id, @@read_only;"
# 期望：2, 1

# 3. 主从同步实测（用真实业务表，不要用不存在的 replication_probe）
docker exec phase1-mysql-master-1 mysql -uroot -pchange-me-root   -e "SELECT COUNT(*) FROM badminton_mes.production_product;"
docker exec phase1-mysql-slave-1 mysql -uroot -pchange-me-root   -e "SELECT COUNT(*) FROM badminton_mes.production_product;"
# 期望：两个数字相同
```

## 两个已知坑

**1. `init/` 脚本只在数据目录为空时执行一次**

`/docker-entrypoint-initdb.d` 的脚本仅首次初始化运行。
如果 `mysql-master-data` 卷已存在，改了 `01-replication.sql` 也不会重新执行。

排查：

```bash
docker exec phase1-mysql-master-1 mysql -uroot -pchange-me-root   -e "SELECT user, host FROM mysql.user WHERE user='repl';"
# 无输出 = 脚本没跑过
```

修复：删卷重建。

```bash
docker compose -f docker-compose.phase1.yml down
docker volume rm phase1_mysql-master-data
docker compose -f docker-compose.phase1.yml up -d mysql-master
```

**2. `read_only` 对 SUPER 账号无效**

从库配了 `read_only=1`，但拥有 `SUPER` 或 `CONNECTION_ADMIN` 权限的账号仍可写入。
业务账号不要授予 `SUPER`，否则这层保护形同虚设。

验证读写分离时如需临时关闭 `read_only`，**测完记得恢复**，否则后续手工操作会失败。
