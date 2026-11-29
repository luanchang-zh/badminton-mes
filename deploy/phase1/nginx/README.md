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
