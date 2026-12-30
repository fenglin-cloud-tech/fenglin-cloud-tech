# 私有化 Kubernetes 清单（安全底座部分）

> 完整私有化部署（网关、中台、业务域、计费、PostgreSQL/Redis/Kafka/MinIO、19 个前端）请使用
> `infra/manifests/helm/fenglin-cloud-hub` 与 `deploy/private/` 离线安装脚本。本目录保留为安全底座参考清单。

本目录只覆盖**传输加密、密钥注入、入口收敛**相关对象，业务服务的 Deployment 复用同一环境变量契约
（`FL_DB_*`、`FL_JWT_*`、`FL_AUDIT_URI` 等），不在此重复维护 23 份清单。

## 1. 文件

| 文件 | 内容 |
| --- | --- |
| `00-namespace.yaml` | 命名空间与 restricted Pod 安全标准 |
| `01-secret.example.yaml` | 密钥与 TLS 证书样例（**禁止提交真实值**） |
| `02-configmap-nginx.yaml` | TLS 入口模板（TLS 1.2/1.3、HSTS、CSP、80→443、限速） |
| `03-gateway.yaml` | 用户端/管理端网关 Deployment + ClusterIP Service（网关可直连 TLS） |
| `04-nginx.yaml` | TLS 入口 Deployment + Service |
| `05-ingress-tls.yaml` | Ingress TLS、强制跳转、HSTS 等注解 |
| `06-networkpolicy.yaml` | 默认拒绝、命名空间内互访、数据库仅内网 |
| `07-postgres.yaml` | PostgreSQL StatefulSet（口令来自 Secret，无 NodePort） |

## 2. 部署顺序

```bash
kubectl apply -f infra/manifests/k8s/00-namespace.yaml
# 用 External Secrets / Vault 或手工创建真实 Secret（不要直接 apply 样例）
kubectl -n fenglin create secret generic fl-security \
  --from-literal=FL_JWT_SECRET="$(python3 -c 'import secrets;print(secrets.token_hex(32))')" \
  --from-literal=FL_CRYPTO_SALT="$(python3 -c 'import secrets;print(secrets.token_hex(16))')" \
  --from-literal=FL_DB_PASSWORD="<强口令>"
kubectl -n fenglin create secret tls fl-tls --cert=fullchain.pem --key=privkey.pem
kubectl apply -f infra/manifests/k8s/01-secret.example.yaml   # 仅用于核对字段，按需删除
kubectl apply -f infra/manifests/k8s/02-configmap-nginx.yaml
kubectl apply -f infra/manifests/k8s/03-gateway.yaml
kubectl apply -f infra/manifests/k8s/04-nginx.yaml
kubectl apply -f infra/manifests/k8s/05-ingress-tls.yaml
kubectl apply -f infra/manifests/k8s/06-networkpolicy.yaml
kubectl apply -f infra/manifests/k8s/07-postgres.yaml
```

## 3. TLS 两种模式（二选一）

1. **入口终止（默认）**：Ingress/`fl-nginx` 终止 TLS，网关在集群内 HTTP，`FL_TLS_ENABLED=false`。
2. **网关直连 TLS**：把 PKCS12 挂载到网关 Pod，设置 `FL_TLS_ENABLED=true`、`FL_TLS_KEY_STORE`、
   `FL_TLS_KEY_STORE_PASSWORD`；入口层改为 TCP 透传或直接访问网关 Service。

两种模式都不允许把明文 HTTP 暴露到集群外：`03-gateway.yaml` 仅创建 ClusterIP。

## 4. 验收

```bash
# 协议与套件（期望 TLS1.0/1.1 失败）
testssl.sh --protocols --headers https://hub.example.com
# 安全头
curl -sSI https://hub.example.com/ | grep -Ei 'strict-transport|content-security|x-frame|x-content-type|referrer-policy'
# 明文跳转
curl -sSI http://hub.example.com/ | head -n 1     # 301
# 数据库未对外
kubectl -n fenglin get svc postgres -o jsonpath='{.spec.type}'   # ClusterIP
```
