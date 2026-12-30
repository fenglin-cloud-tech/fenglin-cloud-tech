# P9 集成报告（P8 生态控制台 + 医疗前端 / 教育 MVP / 物流 TMS MVP）

- 基线：`7c28dcf`（main，P7 集成报告提交）
- 集成分支：`feat/p9-integration`（未 push，仅本地提交）
- 提交：3 条功能提交 + 1 条补丁导出提交，补丁见 `p9-integration/patches/`
- 结论：教育 MVP、物流 TMS MVP、生态控制台与医疗前端全部合入；全仓 Maven 测试 845 项全绿；npm 16 个前端包构建成功、15 个包 941 项前端测试通过；H2 冒烟 22 项全部通过。
- 外部依赖缺口：任务指定的 `p8-integration/patches/0001–0005` 目录在共享盘不存在（见 §1），已用现有 P8 产物替代并逐项记录，需在补丁正式产出后复核。

## 1. 补丁应用与冲突处理

按「P8 → 教育 → 物流」顺序应用，逐个提交。文本冲突 0 处，但 P8 补丁集与任务描述不一致，说明如下。

| 顺序 | 补丁 | 结果 |
| --- | --- | --- |
| 1 | `ecosystem-web/patches/0001-feat-web.patch`（生态控制台：套件工厂、连接器控制台、全局搜索、待办/消息中心） | 直接应用，28 文件 |
| 2 | `healthcare-web/patches/healthcare-web.patch`（医疗前端 `web/cln`，新增 `@fl/cln-app` 工作区） | 直接应用，33 文件 |
| 3 | `healthcare-mvp/patches/0001-feat-cln-MVP.patch`（医疗后端 `domains/cln`） | **跳过重复应用**：该补丁已在 P7 集成中合入 main（P7 报告 §1 第 6 条，提交 `1d844d1`）。逐文件比对 43 个文件内容一致，唯一差异为 `application.yml` 端口 `8101`（补丁）vs `8104`（main，已避开与 `fl-mid-integration:8101` 冲突），保留 main 侧 8104 |
| 4 | `education-mvp/patches/0001-feat-edu-MVP-domains-edu.patch` | 直接应用，新增 `domains/edu` 39 文件 + 根 `pom.xml` 注册 `domains/edu` |
| 5 | `logistics-mvp/patches/0001-feat-scm-MVP-TMS.patch` | 直接应用，`domains/scm` 17 文件（含 V8 迁移与 V102 RLS） |

### 补丁缺口说明

- 任务给定的 `/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/p8-integration/patches/` 不存在，共享盘内亦无 `p8-integration` 目录。
- 实际可用的 P8（生态控制台 + 医疗）产物为 `ecosystem-web/patches/0001-feat-web.patch`、`healthcare-web/patches/healthcare-web.patch`、`healthcare-mvp/patches/0001-feat-cln-MVP.patch`，已按上表处理，未擅自改写补丁内容。
- 若后续正式导出 `p8-integration/patches/0001–0005`，需重点复核是否包含本次未覆盖的内容（路由/权益/文档等），见 §6。

### 其他调整

- 无人工解冲突；`pom.xml` 的模块插入点与 main 现状一致，一次应用成功。

## 2. 教育服务 `fl-biz-edu`（8105）接入

| 接入点 | 改动 |
| --- | --- |
| 网关路由 | `platform/gateway/src/main/resources/application.yml` 新增 `edu` 路由：`/api/edu/** → ${FL_EDU_URI:http://localhost:8105}` |
| Compose | `deploy/docker-compose.yml` 新增 `fl-biz-edu`（`MODULE: domains/edu`，注入 `FL_DB_*`、`FL_SERVICE_AUTH_*`、`FL_AUDIT_URI`、`FL_CRYPTO_SALT`、`FL_EVENTS_TRANSPORT`、`FL_KAFKA_BOOTSTRAP`，`depends_on postgres healthy`）；`fl-gateway` 增加 `FL_EDU_URI` 与 `depends_on: fl-biz-edu` |
| 数据库 | `deploy/postgres/init.sql` 新增 `CREATE DATABASE fl_edu;` |
| Helm | `values.yaml`：`postgresql.databases` 增 `fl_edu`、`domainServices` 增 `fl-biz-edu:8105`；`templates/configmap-common.yaml` 增 `FL_EDU_URI: http://fl-biz-edu:8105` |
| 健康检查 | Helm 按 `domainServices` 统一渲染 startup/liveness/readiness（`/actuator/health`、`/actuator/health/liveness`、`/actuator/health/readiness`）；`scripts/start-local.sh` 增 `start_service fl-biz-edu 8105` 与 `wait_health fl-biz-edu`（`/actuator/health`） |
| 本地环境 | `.env.example` 增 `FL_EDU_URI=http://localhost:8105` |

未接入项（见 §6）：网关权益白名单 `fl.gateway.entitlement.routes` 未登记 `/api/edu`（平台单元目录 `platform-units.txt` 无教育单元号，需产品/架构给出 unit code 后再挂），当前鉴权由域内 `@RequirePermission("edu:*")` 承担。

## 3. 迁移号复核（物流新增 vs SCM 既有）

| 模块 | 既有 | 新增 | 结论 |
| --- | --- | --- | --- |
| scm（业务） | `V1__init` … `V7__cross_domain` | `V8__tms_freight.sql` | 序号连续、无重号 |
| scm（RLS） | `V100__scm_rls`、`V101__scm_logistics_replenishment_rls` | `V102__scm_tms_freight_rls.sql` | 序号连续、无重号 |
| cln（医疗，P7 已合入） | `V1`–`V8`、`V100` | 无 | 未变更 |
| edu（教育，新增） | 无 | `V1`–`V5`、`V100__edu_rls` | 新模块独立库，无跨模块冲突 |

补充：`V8__tms_freight.sql` 新建 21 张 `scm_tms_*` / `scm_freight_*` 表，运单仍复用既有 `scm_shipment` 为唯一 SoR（迁移头注释明确禁止直写运单业务字段），未与 V4 物流表重名；`V102` RLS 与 V100/V101 策略口径一致（`ENABLE` + `FORCE` + `tenant_id = current_setting('app.tenant_id', true)`）。

## 4. 构建与测试

### 4.1 工具链

- 环境原无 JDK/Maven，且 `apt` 镜像（mirrors.volces.com）不可达，改用官方二进制：Temurin JDK `21.0.13.1+2`、Maven `3.9.9`（均装在 `~/toolchain`）。
- Node `v22.23.4` / npm `10.9.9`（仓库自带）。

### 4.2 全仓 Maven 测试

```
mvn -B -ntp test   → BUILD SUCCESS（29 模块，含新增 fl-biz-edu）
26 个含测试模块：Tests run 845, Failures 0, Errors 0, Skipped 0
耗时 7m46s
```

新增/受影响的 `fl-biz-edu`（5 个测试类）、`fl-biz-scm`（含 `ScmTmsMvpTest`、`ScmTmsRlsMigrationTest`）、`fl-biz-cln`、`fl-gateway` 均通过。

### 4.3 前端

```
npm ci                 → 234 packages，exit 0
npm run build          → 16 个包全部成功（含新增 @fl/cln-app）
npm run test --workspaces --if-present
                       → 15 个包、169 个测试文件、941 项全部通过，exit 0
```

覆盖：workbench 74、admin 52、hcm 110、fin 139、eam 102、grc 53、pay 20、oac 81、scm 56、crm 79、pm 26、bi 24、mom 35、ai 45、cln 45（`expense-app` 无 test 脚本）。

## 5. H2 冒烟（22/22 通过）

方式：`java -jar` 启动 `fl-biz-edu:8105`、`fl-biz-scm:8094`、`fl-biz-cln:8104`（默认 H2 内存库 + Flyway 全量迁移），以平台身份头（`X-FL-User/Tenant/Roles/Perms/Campus`）直连服务，脚本驱动真实 HTTP。

| 场景 | 步骤 | 结果 |
| --- | --- | --- |
| 教育招生报名 | 创建招生计划 → 发布 → 提交报名 → 报名列表查询 | 通过；返回报名单号 `APL20261220000001`，`total=1` |
| 物流派车与轨迹 | 承运商 → 线路 → 运输订单 → 提交 → 确认（生成 `scm_shipment`）→ 车辆 → 司机班次 → 派车单 → 指派（车+司机）→ 发车 → 轨迹上报 → 轨迹查询 | 通过；派车后运单 `shp_*` 唯一，发车状态 `IN_PROGRESS`，轨迹 `points=1` |
| 医疗入口与挂号 | 号源浏览（医疗入口）→ 患者建档 → 创建号源 → 发布号源 → 挂号 → 挂号详情 | 通过；挂号状态 `REGISTERED`、支付状态 `PAID`（窗口即时收款） |

冒烟中遇到的两次环境性失败均已定位为脚本问题而非代码问题：身份头含中文导致 `urllib` latin-1 编码失败（改为 ASCII 头）；身份证号未按校验位生成（改为按 GB 11643 权重生成合法号码）。

## 6. 未完成项与风险

1. **P8 补丁集缺失（高）**：指定 `p8-integration/patches/0001–0005` 不存在，本次以 3 个现存 P8 产物替代；若正式补丁包含额外改动（如权益路由、文档、菜单挂载），需二次集成。
2. **教育权益与目录未登记（中）**：`fl.gateway.entitlement.routes` 无 `/api/edu`，`platform-units.txt` 无教育单元号，`permission-catalog.txt` 未收录 `edu:*`；需产品/架构确认单元划分后补。
3. **教育无前端入口（中）**：本次补丁仅交付后端 `domains/edu`，无 `web/edu` 与工作台菜单挂载，用户端暂无法进入教育场景。
4. **交付物未实机验证（中）**：环境无 `docker`/`helm`，仅做 YAML 解析校验（compose、values、gateway 双文档均解析通过），未执行 `helm template` 与 `docker compose up` 全栈验证。
5. **文档未同步（低）**：`README.md` 的端口表/单元矩阵未加入 `fl-biz-edu:8105` 与 SCM TMS；沿用 P7 报告格式仅新增本报告。
6. **既有缺口与本次一致（低）**：`cln`、SCM TMS 同样未登记网关权益前缀，与现状保持一致，未在本次扩大改动范围。
