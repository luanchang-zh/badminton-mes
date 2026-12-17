# 快照与 WebSocket 会话都在消费 dashboard.refresh 的报表进程中。
location ~ ^/(api/report/dashboard/|ws/dashboard$) {
    resolver 127.0.0.11 valid=10s ipv6=off;
    set $dashboard_upstream report-service:8080;
    proxy_pass http://$dashboard_upstream;
    proxy_http_version 1.1;
    proxy_set_header Host $http_host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection $connection_upgrade;
    proxy_buffering off;
    proxy_read_timeout 3600s;
    add_header X-Upstream-Addr $upstream_addr always;
    access_log off;

    gzip on;
    gzip_vary on;
    gzip_proxied any;
    gzip_min_length 256;
    gzip_types application/json;
}
