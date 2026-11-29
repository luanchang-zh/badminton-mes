-- ============================================================================
-- MySQL 主库首次初始化脚本：创建复制账号
--
-- 挂载点：/docker-entrypoint-initdb.d/01-replication.sql
-- 只挂给 mysql-master 容器。从库不挂这个目录：它不需要创建复制账号，
-- 表结构通过 binlog 重放获得。
--
-- 重要：/docker-entrypoint-initdb.d 下的脚本**只在数据目录为空时执行一次**。
-- 如果 mysql-master-data 卷已存在，改了这个文件也不会重新执行。排查命令：
--   docker compose exec mysql-master mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
--     -e "SELECT user, host FROM mysql.user WHERE user='repl';"
-- 若无输出，说明脚本没执行过，需要删除数据卷后重新启动。
-- ============================================================================

-- 复制账号。
-- host 用 '%' 而不是具体网段：Docker 自定义网络的地址段由守护进程分配，
-- 宿主机已有多个网桥时可能落到 172.17 以外的段，写死网段会导致
-- 从库报 "Access denied for user 'repl'@'192.168.x.x'" 且难以排查。
--
-- 生产环境应把 host 收窄到实际网段并轮换密码；课设环境用强密码即可。
CREATE USER IF NOT EXISTS 'repl'@'%' IDENTIFIED BY 'repl-change-me';

-- 复制账号只需要 REPLICATION SLAVE；不要授予 ALL，避免账号泄露时能改数据。
GRANT REPLICATION SLAVE ON *.* TO 'repl'@'%';

FLUSH PRIVILEGES;
