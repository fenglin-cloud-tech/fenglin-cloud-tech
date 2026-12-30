# 丰麟云枢私有化交付与运维手册

本目录提供公有云 SaaS 之外的**私有化 / 混合部署**交付物：离线安装包、Helm Chart、Compose 编排、初始化、升级回滚、健康检查、许可配置与部署态验收。

## 1. 交付内容

| 交付物 | 路径 | 说明 |
| --- | --- | --- |
| Web 镜像 | `infra/images/Dockerfile.web` + `deploy/nginx.conf` | 内置 18 个前端：工作台、管理端、16 个微应用 |
| 服务镜像 | `infra/images/Dockerfile.service` | 19 个后端服务（5 中台 + 14 业务域含工作台）+ 2 个网关入口 |
| Helm Chart | `infra/manifests/helm/fenglin-cloud-hub` | 网关、中台、业务域、计费、PostgreSQL、Redis、Kafka、MinIO、Web、Ingress、NetworkPolicy |
| Compose | `deploy/docker-compose.yml` | 同口径单机编排（含 Redis / MinIO / Kafka） |
| 离线包构建 | `deploy/private/build-offline-bundle.sh` | 构建/导出镜像、Chart、脚本、校验和 |
| 安装 | `deploy/private/install.sh` | 导入镜像、生成/校验 Secret、helm upgrade --install、健康检查 |
| 升级/回滚 | `upgrade.sh` / `rollback.sh` | `helm upgrade --atomic` / `helm rollback` |
| 健康检查 | `healthcheck.sh` | 工作负载、基础设施、入口、18 个前端 |
| 部署验收 | `verify.sh` | 前端入口、核心 API、套件安装、计费链路 |
| 许可 | `license.sh` | 生成/校验 `license.json`，由 Chart 挂载到 `/etc/fl/license/license.json` |

## 2. 前端路由约定

- 用户端：`/`（工作台，容器 5173）
- 管理端：`/`（独立端口 5174 / 独立域名，生产用 8443 或独立 Ingress Host）
- 微应用：`/micro/<app>/<app>-app.js`（同源 ESM，16 个）
  - expense、hcm、fin、eam、grc、pay、oac、scm、crm、pm、bi、mom、ai
- `/api/` 由 Web 容器反代到用户网关 `fl-gateway:8080`；管理端反代到 `fl-gateway-admin:8090`。
- 工作台通过 `VITE_*_APP_URL` 可覆盖单应用地址；默认同源 `/micro/`，与 nginx/Ingress 路由一致。

## 3. 前置条件

- Kubernetes ≥ 1.25（Helm ≥ 3.12），或 Docker Compose v2
- 默认 StorageClass（或通过 `postgresql.storageClass` 等指定）
- Ingress Controller（`ingress.className=nginx`）与 TLS 证书 Secret
- 至少 8C / 16G 可用；生产按租户规模扩容
- 节点可拉取私有镜像仓库，或使用离线 `images.tar`

## 4. 离线安装

在联网构建机：

```bash
deploy/private/build-offline-bundle.sh --tag 0.1.0 --registry registry.example.com/fenglin
# 产物：dist/offline/fenglin-cloud-hub-offline-0.1.0.tar.gz + .sha256
```

在客户环境：

```bash
tar xzf fenglin-cloud-hub-offline-0.1.0.tar.gz
cd fenglin-cloud-hub-offline-0.1.0

# 1) 生成 values（随机密钥，权限 600）
scripts/gen-values.sh --output values-offline.yaml \
  --public-host hub.customer.com --admin-host admin.customer.com --tag 0.1.0

# 2) 生成并校验许可
scripts/license.sh generate --customer "客户名称" --expires-at 2027-12-31 \
  --tenant-limit 50 --seat-limit 5000 --output license.json
scripts/license.sh validate license.json

# 3) 安装
sudo scripts/install.sh --bundle "$PWD" --namespace fenglin --release fenglin \
  --values values-offline.yaml --license license.json
```

安装完成后：

```bash
kubectl -n fenglin port-forward svc/fl-web 5173:5173
# 浏览器打开 http://127.0.0.1:5173/
```

## 5. 升级与回滚

```bash
# 升级（--atomic 失败自动回滚）
deploy/private/upgrade.sh --namespace fenglin --release fenglin \
  --chart /opt/fenglin-cloud-hub-offline-0.2.0/chart/fenglin-cloud-hub \
  --values values-offline.yaml

# 回滚到上一版本
deploy/private/rollback.sh --namespace fenglin --release fenglin

# 回滚到指定 revision
deploy/private/rollback.sh --namespace fenglin --release fenglin --revision 3
```

升级前建议备份 PostgreSQL：

```bash
kubectl -n fenglin exec statefulset/postgres -- \
  pg_dumpall -U fenglin | gzip > backup-$(date +%F).sql.gz
```

## 6. 健康检查与验收

```bash
deploy/private/healthcheck.sh --namespace fenglin
deploy/private/verify.sh --namespace fenglin \
  --user zhangsan --password '<口令>' \
  --admin-user tenantadmin --admin-password '<口令>' \
  --suite-code construction --with-write
```

`verify.sh` 覆盖：

1. 18 个前端入口（工作台、管理端、16 个微应用）；
2. 核心 API：登录、租户、权益、工作台、应用清单、计费订阅只读；
3. 管理端套件目录、计费套餐；
4. 可选 `--with-write`：套件安装受理与状态轮询。

## 7. 许可配置

- `license.sh generate` 生成 JSON，`install.sh --license` 通过 `--set-file license.content` 注入。
- Chart 渲染为 ConfigMap `<release>-license`，挂载到全部服务的 `/etc/fl/license/license.json`，并设置 `FL_LICENSE_FILE`。
- 当前后端尚未内置许可强校验；该配置为交付口径与后续接入点，校验由安装脚本与运维流程保证。
  到期前请更换许可并执行 `upgrade.sh`。

## 8. 安全基线

- 密钥不落仓库：`security.*` 为必填，缺失时 Helm 渲染失败。
- Pod 默认 `runAsNonRoot`、`readOnlyRootFilesystem`、`drop ALL`；PostgreSQL/Redis/Kafka/MinIO 使用各自运行用户。
- 默认 NetworkPolicy：拒绝全部，仅放行命名空间内互访与 DNS；入口仅暴露 `fl-web`。
- 基础设施仅 ClusterIP，不提供 NodePort；生产建议替换为云托管 PostgreSQL/Redis/Kafka/对象存储。
- 生产入口使用 `deploy/nginx/fenglin-tls.conf.template`（TLS 1.2+、HSTS、CSP、限速、80→443）。

## 9. 已知边界

- Chart/Compose 已声明 Redis 与 MinIO，但当前 Java 服务默认未强依赖它们（通过 `FL_REDIS_URI`、`FL_MINIO_*` 预留接入）。
- Kafka 默认 `FL_EVENTS_TRANSPORT=logging`；切换事件总线时改为 `kafka` 并配置 SASL_SSL。
- 单机 Compose 为交付/联调形态；生产高可用请使用 Helm + 托管中间件。
