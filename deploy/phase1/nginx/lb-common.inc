# ==============================================================================
# 三套负载均衡配置共用的 server 块内容
#
# 本文件不是完整配置，只被 lb-round-robin.conf / lb-least-conn.conf /
# lb-ip-hash.conf 通过 include 引入。这样三种算法只需换 upstream 算法行，
# server 块的代理细节（超时、请求头、WebSocket 升级）保持完全一致。
# ==============================================================================

server {
    listen 80;
    server_name _;

    # 只有完整编排才挂载独立报表路由，双节点压测环境沿用原有上游。
    include /etc/nginx/mes-dashboard/*.inc;

    # ---- 业务 API ----
    location /api/ {
        proxy_pass http://mes_backend;
        proxy_http_version 1.1;

        proxy_set_header Host $http_host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;

        # 大屏 WebSocket 必须的三行配置，否则握手返回 400 / 426。
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;

        # 把本次请求实际命中的上游节点写进响应头。
        # 演示三种算法时，连续刷新页面观察这个头的变化即可证明分发生效，
        # 不需要去翻容器日志。
        add_header X-Upstream-Addr $upstream_addr always;
        add_header X-Upstream-Status $upstream_status always;

        # 人脸照片上传：与 Spring 的 max-request-size 保持一致。
        client_max_body_size 32m;

        # 问答流式接口可能长时间无数据返回，读超时给足。
        proxy_read_timeout 240s;
        proxy_send_timeout 240s;
    }

    # ---- 大屏 WebSocket ----
    #
    # 必须单独一条 location：WebSocket 握手需要 Upgrade/Connection 头，
    # 且不能开 buffering，否则大屏推送会被 Nginx 缓冲而延迟可见。
    # 独立于 /api/ 是为了避免 API 的缓存与缓冲策略影响长连接。
    location /ws/ {
        proxy_pass http://mes_backend;
        proxy_http_version 1.1;

        proxy_set_header Host $http_host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;

        # 升级为 WebSocket 的必要三行
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;

        # 长连接不能被缓冲，也不能被默认的 60s 读超时掐断
        proxy_buffering off;
        proxy_read_timeout 3600s;
        proxy_send_timeout 3600s;

        add_header X-Upstream-Addr $upstream_addr always;
    }

    # ---- 健康检查端点：演示时先用它确认后端存活 ----
    location = /lb-health {
        access_log off;
        add_header Content-Type text/plain;
        return 200 "nginx-lb ok\n";
    }
}
