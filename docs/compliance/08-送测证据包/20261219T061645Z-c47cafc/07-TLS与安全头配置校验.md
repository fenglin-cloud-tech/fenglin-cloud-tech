# TLS 与安全头配置校验

- 时间(UTC)：2026-12-19T06:29:49Z
- 校验对象：`deploy/nginx/fenglin-tls.conf.template`、`deploy/nginx/fenglin-proxy.conf`、`backend/platform/gateway/src/main/resources/application.yml`、`infra/manifests/k8s/05-ingress-tls.yaml`

| 检查项 | 结果 | 证据 |
| --- | --- | --- |
| 仅启用 TLS1.2/1.3 | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| 无 TLS1.0/1.1/SSLv 残留 | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| AEAD 套件（GCM/CHACHA20） | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| 会话缓存/票据配置 | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| HTTP→HTTPS 301 | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| HSTS | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| CSP | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| X-Frame-Options | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| X-Content-Type-Options | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| Referrer-Policy | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| Permissions-Policy | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| 管理端独立证书 | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| 登录限速 | 是 | `deploy/nginx/fenglin-tls.conf.template` |
| 网关 TLS 参数化（FL_TLS_*） | 是 | `backend/platform/gateway/src/main/resources/application.yml` |
| 缺证书启动失败（TlsConfigurationGuard） | 是 | `backend/platform/gateway/src/main/java/com/fenglin/cloud/gateway/TlsConfigurationGuard.java` |
| K8s Ingress TLS | 是 | `infra/manifests/k8s/05-ingress-tls.yaml` |

> 说明：本表为配置静态校验，不能替代 `testssl.sh`/`nmap --script ssl-enum-ciphers` 对上线域名的实测；上线后需补一份外部扫描报告。
