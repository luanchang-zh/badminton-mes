# Nginx 负载均衡配置

三套算法模板共用同一份 `server` 块定义（`lb-common.inc`），只切换 `upstream` 的算法行。

## 文件说明

| 文件 | 作用 |
| :--- | :--- |
| `lb-round-robin.conf` | 轮询（Nginx 默认算法，可加权） |
| `lb-least-conn.conf` | 最少连接数 |
| `lb-ip-hash.conf` | IP 哈希 |
| `lb-common.inc` | 三套共用的 `server` 块（代理头、超时、WebSocket 升级） |
| `conf.d/` | 挂载点，运行时存放当前生效的 `active.conf` |

## 切换算法

```bash
cd deploy/phase1

# 以轮询为例，其余两套换成对应文件名
docker compose -f docker-compose.phase1.yml exec nginx-lb \
  sh -c 'cp /etc/nginx/templates/lb-round-robin.conf /etc/nginx/conf.d/active.conf && nginx -s reload'
```

compose 需要把本目录挂到容器的 `/etc/nginx/templates`（只读）：

```yaml
  nginx-lb:
    volumes:
      - ./nginx:/etc/nginx/templates:ro
      - ./nginx/conf.d:/etc/nginx/conf.d
```

## 验证分发效果

`lb-common.inc` 已注入 `X-Upstream-Addr` 响应头，直接看这个头即可：

```bash
for i in $(seq 6); do
  curl -s -o /dev/null -D - http://localhost:18080/lb-health \
    | grep -i "X-Upstream-Addr"
done
```

三种算法的预期差异：

| 算法 | 预期输出特征 |
| :--- | :--- |
| 轮询 | 两个节点交替出现，如 `A B A B A B` |
| 最少连接数 | 空闲时可能交替；并发压力下向连接少的节点倾斜 |
| IP 哈希 | 同一客户端固定同一节点，6 次全相同 |

> `lb-health` 只由 Nginx 本地返回（`return 200`），不会带上 `X-Upstream-Addr`。
> 要观察分发必须请求会转发到后端的路径，例如 `/api/system/auth/registration_roles`。

```bash
for i in $(seq 6); do
  curl -s -o /dev/null -D - http://localhost:18080/api/system/auth/registration_roles \
    | grep -i "X-Upstream-Addr"
done
```

## 注意事项

1. **不要修改 `frontend-web/nginx.conf`**。那个文件负责单实例反代 + gzip，用的是 `resolver 127.0.0.11` 动态解析单个服务别名；一旦指向 `upstream` 块，动态解析会失效。两个入口职责不同，见主规划 3.3 节。

2. **WebSocket 必须带升级头**。`lb-common.inc` 已配置 `proxy_http_version 1.1` + `Upgrade` + `Connection` 三行，缺任一都会让大屏握手返回 400 / 426。

3. **`keepalive 32` 依赖 `proxy_http_version 1.1`**。若删掉版本声明，长连接配置不生效，压测 QPS 会明显偏低。


---

## 实测注意事项（本机踩坑记录）

以下是在 Windows + Docker Desktop 环境实测时遇到的现象，Linux 部署机上未必复现，
但值得先看一眼，能省掉大量排查时间。

### 1. 轮询看似「不生效」，全部落在同一节点

**现象**：连续请求 20 次，`X-Upstream-Addr` 全是同一个 IP。

三个真实原因，按出现频率排序：

1. **后端还没启动完就开始压测**
   Spring Boot 冷启动约 45~60 秒。若在 `docker compose up` 后立刻开始请求，
   未就绪的节点会被 Nginx 记为失败（默认 `max_fails=1`）并摘除 10 秒，
   期间所有请求都落到剩下那个节点。
   **排查**：`docker logs <容器名> | grep "Started MesApplication"` 确认启动时间。

2. **用错健康检查路径，把健康节点误判为失败**
   `/lb-health` 是 **Nginx 自己的端点**（`return 200`），后端并没有这个路径。
   若用它探测后端（如 `curl http://backend-2:8080/lb-health`），会拿到 500，
   Nginx 随即把该节点摘除。
   **正确做法**：探测后端请用 `/api/system/auth/registration_roles`。

3. **`keepalive` 连接池导致请求「粘」在一个节点**
   upstream 开启 `keepalive 32` 时，Nginx 会复用已建立的上游连接。
   单个客户端的连续请求在连接可复用的情况下会倾向同一节点，
   统计上表现为严重失衡（实测出现 18:2 甚至 20:0）。
   **演示时**：注释掉 `keepalive` 那行再跑验证脚本。

### 2. 正确的验证顺序

```bash
# 1. 起环境
docker compose -f compose.lb-test.yml up -d

# 2. 等两个后端都启动完成（关键，别省）
docker logs lb-backend-1 | grep -c "Started MesApplication"
docker logs lb-backend-2 | grep -c "Started MesApplication"
# 两个都返回 1 才继续

# 3. 确认网关后面两个节点都健康（用后端真实路径，不是 /lb-health）
docker exec lb-nginx wget -q -O /dev/null http://backend-1:8080/api/system/auth/registration_roles && echo "b1 ok"
docker exec lb-nginx wget -q -O /dev/null http://backend-2:8080/api/system/auth/registration_roles && echo "b2 ok"

# 4. 跑验证脚本
./lb-verify.sh 20
```

### 3. 三种算法的预期现象

| 算法 | 预期 | 若不符合 |
| :--- | :--- | :--- |
| 轮询 | 两节点次数接近相等 | 见上面三个原因 |
| 最少连接 | 空闲时可能交替；并发时向连接少的倾斜 | 单客户端串行请求差异不明显，属正常 |
| IP 哈希 | 同一客户端 IP **全部**落在同一节点 | 若出现交替，检查客户端是否换了出口 IP |

> `ip_hash` 依据的是 **TCP 源 IP**，不是 `X-Forwarded-For`。
> 同一台机器上并发测试，源 IP 相同，因此结果必然是单节点——
> 这正是「哈希」的正确表现，不是配置错误。
