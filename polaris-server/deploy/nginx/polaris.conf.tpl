# Polarís 生产 Nginx 配置（模板）
# 生成：envsubst '${DOMAIN}' < polaris.conf.tpl > /etc/nginx/conf.d/polaris.conf
# 依赖：/etc/nginx/snippets/polaris-api.inc（api-proxy.inc 上传后改名）
# 证书：每个域名单独一张（腾讯云签发），已解压到 /etc/nginx/certs/<域名>/<域名>_nginx/

upstream polaris_gateway {
    server 127.0.0.1:9080;
    keepalive 16;
}

# 所有站点统一继承安全响应头；always 确保错误响应同样携带。
add_header X-Frame-Options "DENY" always;
add_header X-Content-Type-Options "nosniff" always;
add_header Referrer-Policy "strict-origin-when-cross-origin" always;
add_header Content-Security-Policy "object-src 'none'; base-uri 'self'; frame-ancestors 'none'" always;
add_header Strict-Transport-Security "max-age=31536000" always;

server {
    listen 80;
    server_name
        polaris-sso.${DOMAIN}
        polaris-ehr.${DOMAIN}
        polaris-cms.${DOMAIN}
        polaris-settings.${DOMAIN}
        polaris-job.${DOMAIN}
        polaris-portal.${DOMAIN}
        polaris-forum.${DOMAIN}
        polaris-file.${DOMAIN}
        polaris-audit.${DOMAIN}
        polaris-service.${DOMAIN}
        polaris-asset.${DOMAIN}
        polaris-ai.${DOMAIN}
        poraris-meeting.${DOMAIN}
        polaris.${DOMAIN};
    return 301 https://$host$request_uri;
}

# ============ 静态站点（8 个）============

server {
    listen 443 ssl;
    server_name polaris-sso.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-sso.${DOMAIN}/polaris-sso.${DOMAIN}_nginx/polaris-sso.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-sso.${DOMAIN}/polaris-sso.${DOMAIN}_nginx/polaris-sso.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/sso;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    # 公开只读：推广页从线上获取 App 版本号（免登录、允许跨域、禁缓存）
    location = /api/settings/app/version/public {
        limit_req zone=api_limit burst=30 nodelay;
        limit_req_status 429;
        add_header X-Frame-Options "DENY" always;
        add_header X-Content-Type-Options "nosniff" always;
        add_header Referrer-Policy "strict-origin-when-cross-origin" always;
        add_header Content-Security-Policy "object-src 'none'; base-uri 'self'; frame-ancestors 'none'" always;
        add_header Strict-Transport-Security "max-age=31536000" always;
        add_header Access-Control-Allow-Origin "*" always;
        add_header Cache-Control "no-store, no-cache, must-revalidate, max-age=0" always;
        proxy_pass http://polaris_gateway;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 60s;
    }

    # 公开演示预约：允许推广页跨域提交（OPTIONS 预检直接 204）
    location = /api/cms/public/demo-bookings {
        limit_req zone=api_limit burst=30 nodelay;
        limit_req_status 429;
        if ($request_method = OPTIONS) {
            add_header Access-Control-Allow-Origin "*" always;
            add_header Access-Control-Allow-Methods "POST, OPTIONS" always;
            add_header Access-Control-Allow-Headers "Content-Type, Accept, Origin" always;
            add_header Access-Control-Max-Age 3600 always;
            return 204;
        }
        add_header Access-Control-Allow-Origin "*" always;
        add_header Cache-Control "no-store, no-cache, must-revalidate, max-age=0" always;
        proxy_pass http://polaris_gateway;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 60s;
    }

    # 移动 App 固定下载地址：无需登录，直接下载当前线上最新版 APK（发版时覆盖同名文件）
    location = /download/polaris.apk {
        default_type application/vnd.android.package-archive;
        add_header Content-Disposition 'attachment; filename="polaris.apk"' always;
        add_header Cache-Control "no-store, no-cache, must-revalidate, max-age=0" always;
        add_header Pragma "no-cache" always;
        add_header Expires "0" always;
        try_files $uri =404;
    }
    # 其余 /download/* 路径直接 404，避免 SPA 兜底返回登录页
    location ^~ /download/ { return 404; }

    # 默认经雷池 tengine(8443)；回滚时用 polaris-direct.inc 覆盖对应片段（直连静态）
    location / {
        include /etc/nginx/snippets/polaris-batch2-root.inc;
    }
}

server {
    listen 443 ssl;
    server_name polaris-ehr.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-ehr.${DOMAIN}/polaris-ehr.${DOMAIN}_nginx/polaris-ehr.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-ehr.${DOMAIN}/polaris-ehr.${DOMAIN}_nginx/polaris-ehr.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/ehr;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location /uploads/ {
        proxy_pass http://127.0.0.1:9080;
        proxy_set_header Host $host;
    }

    # 默认经雷池 tengine(8443)；回滚时用 polaris-direct.inc 覆盖对应片段（直连静态）
    location / {
        include /etc/nginx/snippets/polaris-batch2-root.inc;
    }
}

server {
    listen 443 ssl;
    server_name polaris-cms.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-cms.${DOMAIN}/polaris-cms.${DOMAIN}_nginx/polaris-cms.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-cms.${DOMAIN}/polaris-cms.${DOMAIN}_nginx/polaris-cms.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/cms;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location /uploads/ {
        proxy_pass http://127.0.0.1:9080;
        proxy_set_header Host $host;
    }

    # 门户前台已并入 CMS 域名 /portal/ 子路径（原独立域名 polaris-portal 已下线）
    location = /portal { return 301 /portal/; }
    location /portal/ {
        # 后台「门户设置」iframe 预览：放开同源嵌入（见 polaris-portal-preview-frame.inc）
        include /etc/nginx/snippets/polaris-portal-preview-frame.inc;
        root /opt/polaris/www;
        try_files $uri $uri/ /portal/index.html;
    }

    # 默认经雷池 tengine(8443)；回滚时用 polaris-direct.inc 覆盖对应片段（直连静态）
    location / {
        include /etc/nginx/snippets/polaris-cms-root.inc;
    }
}

server {
    listen 443 ssl;
    server_name polaris-settings.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-settings.${DOMAIN}/polaris-settings.${DOMAIN}_nginx/polaris-settings.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-settings.${DOMAIN}/polaris-settings.${DOMAIN}_nginx/polaris-settings.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/settings;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    # 默认经雷池 tengine(8443)；回滚时用 polaris-direct.inc 覆盖对应片段（直连静态）
    location / {
        include /etc/nginx/snippets/polaris-batch1-root.inc;
    }
}

server {
    listen 443 ssl;
    server_name polaris-job.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-job.${DOMAIN}/polaris-job.${DOMAIN}_nginx/polaris-job.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-job.${DOMAIN}/polaris-job.${DOMAIN}_nginx/polaris-job.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/job;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    # 默认经雷池 tengine(8443)；回滚时用 polaris-direct.inc 覆盖对应片段（直连静态）
    location / {
        include /etc/nginx/snippets/polaris-batch2-root.inc;
    }
}

server {
    listen 443 ssl;
    server_name polaris-portal.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-portal.${DOMAIN}/polaris-portal.${DOMAIN}_nginx/polaris-portal.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-portal.${DOMAIN}/polaris-portal.${DOMAIN}_nginx/polaris-portal.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/portal;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location /uploads/ {
        proxy_pass http://127.0.0.1:9080;
        proxy_set_header Host $host;
    }

    # 默认经雷池 tengine(8443)；回滚时用 polaris-direct.inc 覆盖对应片段（直连静态）
    location / {
        include /etc/nginx/snippets/polaris-batch1-root.inc;
    }
}



# 社区论坛：用户端使用 /，管理端使用 /admin，OAuth 回调分别为 /auth/callback 和 /admin/callback
server {
    listen 443 ssl;
    server_name polaris-forum.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-forum.${DOMAIN}/polaris-forum.${DOMAIN}_nginx/polaris-forum.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-forum.${DOMAIN}/polaris-forum.${DOMAIN}_nginx/polaris-forum.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 50m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    include /etc/nginx/snippets/polaris-api.inc;

    location = /admin { return 301 /admin/; }
    location /admin/ {
        root /opt/polaris/www;
        try_files $uri $uri/ /admin/index.html;
    }

    location / {
        root /opt/polaris/www/forum;
        index index.html;
        try_files $uri $uri/ /index.html;
    }
}

# ============ 统一文件服务 / 统一审计中心 ============
server {
    listen 443 ssl;
    server_name polaris-file.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-file.${DOMAIN}/polaris-file.${DOMAIN}_nginx/polaris-file.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-file.${DOMAIN}/polaris-file.${DOMAIN}_nginx/polaris-file.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 100m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/file;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;
    # 内联预览端点放开同源 iframe（PDF 预览用）：见 polaris-file-view-frame.inc
    include /etc/nginx/snippets/polaris-file-view-frame.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

server {
    listen 443 ssl;
    server_name polaris-audit.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-audit.${DOMAIN}/polaris-audit.${DOMAIN}_nginx/polaris-audit.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-audit.${DOMAIN}/polaris-audit.${DOMAIN}_nginx/polaris-audit.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/audit;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

# 知识库（北极星知）：与 file/audit 一致直连，不走雷池片段
server {
    listen 443 ssl;
    server_name polaris-wiki.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-wiki.${DOMAIN}/polaris-wiki.${DOMAIN}_nginx/polaris-wiki.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-wiki.${DOMAIN}/polaris-wiki.${DOMAIN}_nginx/polaris-wiki.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 50m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/wiki;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

# 服务台（北极星驿）：与 file/audit/wiki 一致直连，不走雷池片段
server {
    listen 443 ssl;
    server_name polaris-service.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-service.${DOMAIN}/polaris-service.${DOMAIN}_nginx/polaris-service.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-service.${DOMAIN}/polaris-service.${DOMAIN}_nginx/polaris-service.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/service;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

# 资产中心（北极星仓）：与 file/audit/wiki 一致直连，不走雷池片段
server {
    listen 443 ssl;
    server_name polaris-asset.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-asset.${DOMAIN}/polaris-asset.${DOMAIN}_nginx/polaris-asset.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-asset.${DOMAIN}/polaris-asset.${DOMAIN}_nginx/polaris-asset.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/asset;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

# AI 助手（北极星智）：静态前端 /opt/polaris/www/ai，API 经 /api 反代网关
server {
    listen 443 ssl;
    server_name polaris-ai.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris-ai.${DOMAIN}/polaris-ai.${DOMAIN}_nginx/polaris-ai.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris-ai.${DOMAIN}/polaris-ai.${DOMAIN}_nginx/polaris-ai.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/ai;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

# 会议室管理（北极星会）：与 file/audit 一致直连，不走雷池片段
server {
    listen 443 ssl;
    server_name poraris-meeting.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/poraris-meeting.${DOMAIN}/poraris-meeting.${DOMAIN}_nginx/poraris-meeting.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/poraris-meeting.${DOMAIN}/poraris-meeting.${DOMAIN}_nginx/poraris-meeting.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/meeting;
    index index.html;

    include /etc/nginx/snippets/polaris-api.inc;

    location / {
        try_files $uri $uri/ /index.html;
    }
}

# 北极星推广平台（独立静态站点：预约提交与线上版本读取均同源）
server {
    listen 443 ssl;
    server_name polaris.${DOMAIN};
    ssl_certificate     /etc/nginx/certs/polaris.${DOMAIN}/polaris.${DOMAIN}_nginx/polaris.${DOMAIN}_bundle.crt;
    ssl_certificate_key /etc/nginx/certs/polaris.${DOMAIN}/polaris.${DOMAIN}_nginx/polaris.${DOMAIN}.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    client_max_body_size 20m;
    gzip on;
    gzip_types text/css application/javascript application/json image/svg+xml;

    root /opt/polaris/www/landing;
    index index.html;

    location /api/ {
        limit_req zone=api_limit burst=30 nodelay;
        limit_req_status 429;
        proxy_pass http://polaris_gateway;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 60s;
    }

    location = /index.html {
        add_header Cache-Control "no-cache, no-store, must-revalidate" always;
    }
    location / {
        try_files $uri $uri/ /index.html;
    }
}


