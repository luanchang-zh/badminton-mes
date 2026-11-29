# MySQL 主从复制配置

## 目录结构

```text
mysql/
├── master/master.cnf        # 只挂给 mysql-master 的 /etc/mysql/conf.d
├── slave/slave.cnf          # 只挂给 mysql-slave 的 /etc/mysql/conf.d
├── init/01-replication.sql  # 只挂给 mysql-master 的 /docker-entrypoint-initdb.d
└── README.md
```

**为什么分目录**：MySQL 会按文件名字母序加载 `/etc/mysql/conf.d/*.cnf`。若把 `master.cnf` 与 `slave.cnf` 平铺在同一目录再整目录挂给两个容器，`slave.cnf` 字母序在后会覆盖 `master.cnf`，导致**两个容器都是 `server-id = 2`**，复制直接失败且报错不直观。分目录后每个容器只看到自己那份，从根上避免。

## 挂载方式（A 的 compose 按此写）

```yaml
  mysql-master:
    volumes:
      - mysql-master-data:/var/lib/mysql
      - ./mysql/master:/etc/mysql/conf.d:ro
      - ./mysql/init:/docker-entrypoint-initdb.d:ro

  mysql-slave:
    volumes:
      - mysql-slave-data:/var/lib/mysql
      - ./mysql/slave:/etc/mysql/conf.d:ro
      # 从库不挂 init：它不建 repl 账号，表结构靠 binlog 重放获得
```

## 关键决策：从库不跑 Flyway

| 角色 | Flyway | 表结构来源 |
| :--- | :--- | :--- |
| `mysql-master` | 执行 `db/migration` | 自己建，DDL 写入 binlog |
| `mysql-slave` | **`spring.flyway.enabled=false`** | binlog 重放获得 |

**原因**：从库若自己执行 Flyway 的 DDL，会产生主库没有的**本地 GTID**。用 `SOURCE_AUTO_POSITION=1` 启动复制时 GTID 集合不一致，复制会报错或静默跳过事务。

**附带收益**：从库不需要 DDL 权限，不需要为它配独立的 Flyway profile。

## 启动顺序（有依赖，不能乱）

```text
1. mysql-master 启动 → 等 healthy
2. 主库应用开始连主库，Flyway 建表（DDL 进 binlog）
3. mysql-slave 启动 → exec 执行 CHANGE REPLICATION SOURCE + START REPLICA
4. 等复制追上（从库表结构与数据就绪）
5. report-service / webservice-tomcat 才可启动（它们连从库）
```

compose 用 `depends_on` + `healthcheck` 串起来，第 3 步的复制初始化建议放在 `start-phase1.sh`。

## 初始化复制

主库首次启动后，在从库执行：

```bash
docker compose -f deploy/phase1/docker-compose.phase1.yml exec mysql-slave \
  mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<'SQL'
CHANGE REPLICATION SOURCE TO
  SOURCE_HOST='mysql-master',
  SOURCE_USER='repl',
  SOURCE_PASSWORD='repl-change-me',
  SOURCE_AUTO_POSITION=1;
START REPLICA;
SQL
```

## 验证

```bash
# 1. 复制线程状态
docker compose -f deploy/phase1/docker-compose.phase1.yml exec mysql-slave \
  mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "SHOW REPLICA STATUS\G" \
  | grep -E "Replica_IO_Running|Replica_SQL_Running|Seconds_Behind_Source"
# 期望：两个 Running 都是 Yes，延迟接近 0

# 2. server-id 必须不同（分目录的根本目的）
docker compose exec mysql-master mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "SELECT @@server_id, @@log_bin, @@gtid_mode;"
# 期望：1, 1, ON
docker compose exec mysql-slave mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "SELECT @@server_id, @@read_only;"
# 期望：2, 1

# 3. 主从同步实测
docker compose exec mysql-master mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "INSERT INTO badminton_mes.replication_probe VALUES (1,'probe');"
sleep 1
docker compose exec mysql-slave mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "SELECT * FROM badminton_mes.replication_probe;"
# 期望：能查到那一行
```

## 三个已知坑

**1. `init/` 脚本只在数据目录为空时执行一次**

`/docker-entrypoint-initdb.d` 的脚本仅首次初始化运行。如果 `mysql-master-data` 卷已存在，改了 `01-replication.sql` 也不会重新执行。

排查：

```bash
docker compose exec mysql-master mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "SELECT user, host FROM mysql.user WHERE user='repl';"
# 无输出 = 脚本没跑过
```

修复：删卷重建。

```bash
docker compose -f deploy/phase1/docker-compose.phase1.yml down
docker volume rm phase1_mysql-master-data
docker compose -f deploy/phase1/docker-compose.phase1.yml up -d mysql-master
```

**2. repl 账号的 host 不能写死网段**

脚本里用的是 `'repl'@'%'`。Docker 自定义网络的地址段由守护进程分配，宿主机已有多个网桥时可能不在 `172.17` 段。写死 `'repl'@'172.%'` 会出现 `Replica_IO_Running: Connecting` + 主库日志 `Access denied for user 'repl'@'192.168.x.x'`，很难定位。

生产环境应把 host 收窄到实际网段。

**3. `read_only` 对 SUPER 账号无效**

从库配了 `read_only = 1`，但拥有 `SUPER` 或 `CONNECTION_ADMIN` 权限的账号仍可写入。业务账号不要授予 `SUPER`，否则这层保护形同虚设。

验证读写分离时临时设置 `read_only` 的做法，见 `A-B并行开发冲突清单与合入顺序.md` 的 G3 章节；**测完记得恢复 `read_only=OFF`**，否则后续手工操作会失败。
