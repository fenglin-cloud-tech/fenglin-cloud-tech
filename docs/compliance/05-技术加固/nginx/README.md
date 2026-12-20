# 私有化部署 Nginx TLS 与安全响应头

本目录提供**可直接落地**的反向代理基线，用于替代仓库中仅面向本地开发的 `deploy/nginx.conf`（明文 5173/5174/5175）。

## 1. 文件

| 文件 | 用途 |
| --- | --- |
| `nginx-fenglin-tls.conf` | 完整站点模板：HTTP→HTTPS、TLS 1.2/1.3、HSTS、CSP、限速、微应用同源化 |
| `fenglin-proxy.conf` | location 级公共代理头与超时，安装到 `/etc/nginx/snippets/fenglin-proxy.conf` |

## 2. 前置条件

1. 域名：`FL_PUBLIC_HOST`（如 `hub.example.com`）、`FL_ADMIN_HOST`（如 `admin.example.com`）。
2. 证书：公网用受信任 CA；私有化离线用客户内部 CA，并把根证书下发到客户端信任库。
   - 用户端：`fullchain.pem` / `privkey.pem`
   - 管理端：`admin-fullchain.pem` / `admin-privkey.pem`（建议独立证书，便于单独吊销）
3. 微应用改为同源加载（否则 `script-src 'self'` 会阻断动态 import）：
   ```bash
   # web 构建时设置，而非 http://host:5175/expense-app.js
   VITE_EXPENSE_APP_URL=/micro/expense/expense-app.js
   VITE_FIN_APP_URL=/micro/fin/fin-app.js
   VITE_OAC_APP_URL=/micro/oac/oac-app.js
   VITE_SCM_APP_URL=/micro/scm/scm-app.js
   VITE_CRM_APP_URL=/micro/crm/crm-app.js
   VITE_PM_APP_URL=/micro/pm/pm-app.js
   VITE_AI_APP_URL=/micro/ai/ai-app.js
   ```

## 3. 安装步骤

```bash
# 1) 变量
export FL_PUBLIC_HOST=hub.example.com
export FL_ADMIN_HOST=admin.example.com
export FL_TLS_DIR=/etc/nginx/tls/fenglin
export FL_GATEWAY_UPSTREAM=http://127.0.0.1:8080
export FL_ADMIN_GATEWAY_UPSTREAM=http://127.0.0.1:8090
export FL_WEB_ROOT=/usr/share/nginx/html

# 2) 渲染模板（只替换列出的变量，避免误伤 Nginx 的 $host 等变量）
envsubst '${FL_PUBLIC_HOST} ${FL_ADMIN_HOST} ${FL_TLS_DIR} ${FL_GATEWAY_UPSTREAM} ${FL_ADMIN_GATEWAY_UPSTREAM} ${FL_WEB_ROOT}' \
  < docs/compliance/05-技术加固/nginx/nginx-fenglin-tls.conf \
  > /etc/nginx/conf.d/fenglin.conf

install -D -m 0644 docs/compliance/05-技术加固/nginx/fenglin-proxy.conf \
  /etc/nginx/snippets/fenglin-proxy.conf

# 3) 证书权限（仅 root 可读私钥）
chown root:root /etc/nginx/tls/fenglin/*.pem
chmod 600 /etc/nginx/tls/fenglin/*privkey*.pem
chmod 644 /etc/nginx/tls/fenglin/*fullchain*.pem /etc/nginx/tls/fenglin/chain.pem

# 4) 校验并重载
nginx -t && nginx -s reload
```

## 4. 验收命令（可直接作为测评证据）

```bash
# TLS 协议与套件（期望：TLS1.0/1.1 失败，1.2/1.3 成功，评分 A 及以上）
testssl.sh --severity HIGH --protocols --headers https://hub.example.com

# 安全响应头
curl -sSI https://hub.example.com/ | grep -Ei 'strict-transport|content-security|x-frame|x-content-type|referrer-policy|permissions-policy'

# 禁止明文跳转
curl -sSI http://hub.example.com/ | head -n 3   # 期望 301 https://...

# 登录限速（期望第 6 次后出现 429）
for i in $(seq 1 12); do
  curl -s -o /dev/null -w '%{http_code}\n' -X POST https://hub.example.com/api/auth/login \
    -H 'Content-Type: application/json' -d '{"username":"x","password":"y"}'
done | sort | uniq -c

# CORS 不允许通配（期望无 Access-Control-Allow-Origin 或仅回显允许源）
curl -sSI https://hub.example.com/micro/expense/expense-app.js -H 'Origin: https://evil.example' | grep -i access-control || echo "OK: 未回显跨域头"
```

## 5. 与等保控制项的对应

| 能力 | 控制点 |
| --- | --- |
| TLS 1.2/1.3、禁用弱套件、证书管理 | CN-04、CE-23 |
| HSTS / CSP / X-Frame-Options / nosniff / Referrer / Permissions-Policy | AB-03、CE-16 |
| HTTP→HTTPS 强制跳转、管理端独立证书 | CN-03、CN-04 |
| 登录限速、API 限速 | CE-04、AB-03 |
| 微应用同源化、移除 `*` CORS | AB-01、CE-30 |

## 6. 注意事项

- `add_header` 在 Nginx 中存在继承覆盖：若某个 `location` 内再写 `add_header`，server 级安全头会失效。本模板仅在静态微应用 location 内单独声明 CORS 与静态资源所需头（`nosniff`/`CORP`），其余 location 不再声明，保持继承。
- HSTS 首次上线建议 `max-age=86400` 观察一周，再调整为 1 年；确认全站 HTTPS 后再考虑 `preload`。
- CSP 若因历史页面内联脚本报错，优先改造页面，不要直接加 `unsafe-inline`；临时排障可用 Report-Only 模式收集。
- 模板中的 `http2 on;` 需要 Nginx ≥ 1.25.1；旧版本改为 `listen 443 ssl http2;`。
- 本模板不替代 WAF。边界防护（AB-01/AB-03）仍需 WAF/云防护接入，见整改清单 P1-06。
