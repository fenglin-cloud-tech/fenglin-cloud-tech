# 私有化交付验证报告（feat/private-deploy）

- 基线：`main` @ `6f1b4b37`
- 验证时间：2026-12-20
- 验证环境：Linux / Node 22 / Temurin JDK 21 / Maven 3.9.9；本地 H2 联调栈（无 Docker/K8s 守护进程）
- 结论：交付物已补齐；前端 19 个入口（工作台、管理端与 17 个微应用）、核心 API、套件安装、计费订阅→账单链路验证通过。
  真实镜像构建与 Kubernetes 安装因运行环境无 Docker/K8s 未执行，改用 Helm lint/template + kubeconform 校验。

## 1. 交付改动

| 区域 | 改动 |
| --- | --- |
| Web 镜像 | `infra/images/Dockerfile.web` 打包 19 个前端：workbench、admin、17 个微应用 |
| Nginx | `deploy/nginx.conf` 新增 `/micro/<app>/<app>-app.js` 同源路由、`/healthz`、用户/管理双入口 |
| 工作台基座 | 17 个 `*AppView.vue` 生产态统一从 `location.origin/micro/...` 装载；`VITE_*_APP_URL` 仍可覆盖 |
| Compose | 补 `fl-biz-eam`、Redis、MinIO；Kafka 默认随栈启动；新增健康检查；`fl-web` 收敛为 5173/5174 |
| Helm | 新增 `infra/manifests/helm/fenglin-cloud-hub`：22 Deployment、4 StatefulSet、26 Service、Ingress、PDB、NetworkPolicy、Secret/ConfigMap、许可挂载 |
| 离线交付 | 新增 `deploy/private/`：离线包构建、安装、升级、回滚、健康检查、验收、许可、values 生成脚本与手册 |
| 网关修复 | 删除 `backend/platform/gateway/.../application.yml` 重复的 `fl.gateway.entitlement` 键（原文件导致网关启动失败） |

## 2. 部署验证结果

### 2.1 前端（19/19）

`npm run build` 产出 19 个 dist；部署态逐一访问：

| 入口 | 结果 |
| --- | --- |
| workbench `/` | 200 |
| admin `/` | 200 |
| `/micro/expense/expense-app.js` | 200（322 KB） |
| `/micro/hcm/hcm-app.js` | 200（1.03 MB） |
| `/micro/fin/fin-app.js` | 200（1.31 MB） |
| `/micro/eam/eam-app.js` | 200（591 KB） |
| `/micro/grc/grc-app.js` | 200（621 KB） |
| `/micro/pay/pay-app.js` | 200（369 KB） |
| `/micro/oac/oac-app.js` | 200（762 KB） |
| `/micro/scm/scm-app.js` | 200（996 KB） |
| `/micro/crm/crm-app.js` | 200（1.13 MB） |
| `/micro/pm/pm-app.js` | 200（483 KB） |
| `/micro/bi/bi-app.js` | 200（378 KB） |
| `/micro/mom/mom-app.js` | 200（788 KB） |
| `/micro/ai/ai-app.js` | 200（381 KB） |
| `/micro/cln/cln-app.js` | 200（P11 纳入，构建产物复核） |
| `/micro/edu/edu-app.js` | 200（P11 纳入，构建产物复核） |
| `/micro/tms/tms-app.js` | 200（P11 纳入，构建产物复核） |
| `/micro/pos/pos-app.js` | 200（P13 纳入，构建产物复核） |

### 2.2 后端与核心 API

本地 H2 栈启动 19 个服务 + 2 个网关，`/actuator/health` 全部 200（HCM/FIN 因沙箱 8087/8088 被占用改用 18087/18088）。

| 检查 | 结果 |
| --- | --- |
| 未认证 `/api/auth/me` | 401（符合预期） |
| 登录 + 切换租户 | 200 |
| `/api/auth/me`、`/api/tenants/current`、`/api/tenants/current/entitlements` | 200 |
| `/api/workbench/summary`、`/api/workbench/apps` | 200 |
| `/api/billing/subscription`（tenantadmin） | 200，订阅 `sub_demo_pro` ACTIVE |
| 管理端 `/api/admin/suites`、`/api/admin/billing/plans` | 200 |

### 2.3 套件安装与计费链路

| 检查 | 结果 |
| --- | --- |
| 安装 `construction` | 202 受理 → `INSTALLED` |
| 安装 `professional-services` | 202 受理 → `INSTALLED` |
| 计费续订 `POST /api/admin/billing/subscriptions/sub_demo_pro/renew` | ACTIVE，周期推进至 2028-11-30 |
| 续订生成账单 | `BILL-202612-DEMO-0001`，DRAFT，342380.0000 CNY |

### 2.4 清单校验

- `helm lint`：0 failed
- `helm template`：64 个资源
- `kubeconform -strict`：64 Valid / 0 Invalid
- `docker compose config`：通过（27 个 service）
- 离线包 `--dry-run`：生成 Chart+脚本+镜像清单（25 个镜像：21 个应用 + 4 个基础设施）

## 3. 镜像与 Chart 清单

### 3.1 镜像（21 个应用镜像 + 4 个基础设施镜像）

应用镜像：

- 网关：`fl-gateway`
- 中台：`fl-mid-audit`、`fl-mid-iam`、`fl-mid-tenant`、`fl-mid-billing`、`fl-mid-authz`
- 业务域：`fl-biz-workbench`、`fl-biz-expense`、`fl-biz-hcm`、`fl-biz-fin`、`fl-biz-eam`、`fl-biz-grc`、`fl-biz-pay`、`fl-biz-oac`、`fl-biz-scm`、`fl-biz-crm`、`fl-biz-pm`、`fl-biz-bi`、`fl-biz-mom`、`fl-biz-ai`
- Web：`fl-web`（内含 19 个前端）

基础设施镜像：`postgres:16-alpine`、`redis:7-alpine`、`apache/kafka:3.7.0`、`minio/minio:RELEASE.2024-10-13T13-34-11Z`

### 3.2 Chart 资源

- Deployment 22：2 网关 + 19 服务 + fl-web
- StatefulSet 4：postgres、redis、kafka、minio
- Service 26、Ingress 1、PodDisruptionBudget 2、NetworkPolicy 4
- Secret 1、ConfigMap 3（公共配置、许可、PostgreSQL 初始化）
- 全部服务统一 `/actuator/health` 启动/存活/就绪探针；非 root、只读根文件系统、drop ALL

## 4. 未完成项与限制

1. **真实镜像构建未执行**：沙箱无 Docker 守护进程，`Dockerfile.web` / `Dockerfile.service` 以构建脚本和产物布局校验代替；需在联网构建机执行 `build-offline-bundle.sh`。
2. **真实 K8s 安装未执行**：沙箱无 kubectl/集群，Helm 以 lint/template + kubeconform 校验；需在目标集群执行 `install.sh`。
3. **许可强校验未实现**：Chart 与脚本已提供 `license.json` 注入、到期校验与挂载点，后端尚未读取并阻断；为后续接入点。
4. **Redis / MinIO 为预置依赖**：Compose/Chart 已部署并注入 `FL_REDIS_URI`、`FL_MINIO_*`，但当前 Java 服务未强依赖；需业务侧接入。
5. **Kafka 默认 `logging`**：需显式切换 `FL_EVENTS_TRANSPORT=kafka`，生产需配置 SASL_SSL。
6. **本地冒烟基线差异**：H2 初始演示租户未预置权益单元，`scripts/ci/smoke-test.py` 在套件安装前会因 `P0-*` 未订阅返回 403，且期望 54 个应用与当前种子不一致；套件安装与计费链路已单独验证通过。
7. **网关重复键修复**：原 `application.yml` 的重复 `entitlement` 键会使 Spring Boot 3.3 启动失败，已删除较早的重复段。
