# P46 · P2 阶段收尾报告（DAI-04 智能预测与 AI 应用 + P2 全部 18 单元交付）

- 交付日期：2026-12-19
- 基线：`3a721e8e`（分支 `p2-batch4-common`，P2 批次四前半：HCM-06 / EAM-02 / OAC-03）
- 收尾分支 / 标签：`p2-complete`（未 push）
- 范围：合并 DAI-04「智能预测与 AI 应用」后端与前端两个交付包，完成契约对齐、平台接入、全量验证与 P2 阶段总收尾

## 1. 交付摘要

| 项目 | 结果 |
| --- | --- |
| 新增后端服务 | `fl-biz-ai`（8099、库 `fl_ai`、21 个接口、15 张业务表 + 2 张事件表、5 类事件） |
| 新增微应用 | `web/ai-app`（ESM，5187，预测 / 风险 / 审单 / 问答四个页签） |
| 工作台入口 | `fl-ai`、`fl-ai-risk`、`fl-ai-audit`、`fl-ai-assistant` 四入口，统一深链 `/apps/ai?tab=…` |
| 契约事实源 | `ecosystem/contracts/openapi/ai.yaml`（21 paths） |
| 后端单测 | `mvn -B test` 23 模块 **584 用例全绿**（`fl-biz-ai` 39 个） |
| 前端单测 | 工作台 53 + 微应用 770（含 `web/ai-app` 45）全绿 |
| 前端构建 | `npm install` + `npm run build` 全部工作区成功（`ai-app.js` 372.10 kB） |
| 冒烟 | H2 与 `postgres` profile 均 **388 项断言全绿** |
| 真实模式浏览器 | 预测重算 / 流失分层 / 异常检测 / 审单确认 / 问答引用 五条链路走通 |
| 变更规模 | 相对 `3a721e8e`：127 文件、+19,762 / −24 行 |

## 2. 合并与校验

两个交付包分支同名（`p2-batch4-ai`）且共同基于 `4feac8d`，按「分别 fetch 到不同本地 ref」处理：

```bash
git fetch <ai-backend-bundle>  refs/heads/p2-batch4-ai:refs/heads/ai-backend-incoming
git fetch <ai-frontend-bundle> refs/heads/p2-batch4-ai:refs/heads/ai-frontend-incoming
```

| 包 | 提交 | 与 `4feac8d` 关系 | 说明 |
| --- | --- | --- | --- |
| AI 后端 | `ffbbb54` | `4feac8d` 直系后代（是否祖先：是） | `fl-biz-ai`、21 接口、15 业务表、IAM/工作台迁移与清单 |
| AI 前端 | `dd7ab23` | `4feac8d` 直系后代（是否祖先：是） | `web/ai-app` 5187、工作台四入口与路由 |

校验命令：`git merge-base --is-ancestor 4feac8d <ref>` 对两个 ref 均返回 0；`git rev-list --count 4feac8d..<ref>` 均为 1（各自单提交）。合并顺序：先后端（`a8601fb`）、再前端（`dcd185d`），均为 `--no-ff` 合并提交，保留两份交付历史。

冲突仅出现在工作台测试计数与清单覆盖：

- `WorkbenchAppTest`、`WorkbenchTenantIsolationTest`：计数取「基线 50 + AI 4」= 54 已订阅、2 未开通、56 清单项，订阅后 55。
- `web/workbench/src/constants.js`：`appendAiEntries` 与基线 `fl-eam-facility` 展开逻辑并存，合并后入口顺序 `fl-asset → fl-asset-facility → … → fl-ai`。
- `web/workbench/src/__tests__/app-manifest.spec.js`：断言补齐 `fl-asset-facility`。

## 3. Flyway 版本顺延

AI 包占用的编号与 `p2-batch4-common` 已用编号（工作台 27/28/29、IAM 32/33/34）冲突，按「脚本内容不变、仅顺延版本号」处理：

| 模块 | AI 包原编号 | 收尾后编号 | 内容 |
| --- | --- | --- | --- |
| 工作台 | `V27__ai_apps.sql` | `V30__ai_apps.sql` | 四个智能入口应用与订阅 |
| IAM | `V32__ai_permissions.sql` | `V35__ai_permissions.sql` | `ai:forecast:read/run`、`ai:risk:read`、`ai:audit:read/review`、`ai:assistant:ask` 及角色绑定 |

H2 与 postgres 双 profile 均从空库迁移至工作台 v30、IAM v35、AI v3，无校验和不一致。应用计数同步为「50+2 → 54+2，订阅后 55」，`scripts/smoke-test.py`、工作台单测与前端清单断言一致。

## 4. 契约对齐（`ai.yaml` 为事实源）

AI 前端包自带的 `backend.js` 基于 14 个自拟端点（`/forecast/overview`、`/risk/customers`、`/audit/overview`、`/assistant/sessions` 等），与后端契约不一致。本次仅改前端数据层与视图适配，后端业务逻辑未动：

| 能力 | 契约端点（真实模式） | 前端处理 |
| --- | --- | --- |
| 预测总览 | `GET /forecast/models`、`GET /forecast/runs`、`GET /forecast/runs/{id}`、`.../accuracy` | 4 请求聚合；历史实际值取 `backtest` 样本，未来值取 `points`（含上下界） |
| 预测执行 | `POST /forecast/runs`、`POST /forecast/runs/{id}/rerun` | `metric`→`targetType`、`dimension`→`subjectType:subjectId`、`periods`→`horizon` |
| 流失分层 | `GET /risk/churn`、`GET /risk/churn/{id}`、`POST /risk/churn/evaluate`、`GET /risk/alerts` | 分层、特征贡献、状态由 churn + alert 组合计算 |
| 异常检测 | `GET /risk/anomalies`、`POST /risk/anomalies/detect`、`GET /risk/alerts`、`POST /risk/alerts/{id}/ack` | 预警状态按 `sourceId` 回填；详情按列表缓存（契约无详情端点） |
| 智能审单 | `GET /audit/cases`、`GET /audit/cases/{id}`、`POST /audit/cases/{id}/review`、`GET /audit/rules` | 汇总/类型/留痕由全量单据组合；批量按单笔逐条提交 |
| 智能问答 | `GET /assistant/catalog`、`POST /assistant/questions`、`GET /assistant/questions/{id}` | 来源 + 口径映射为引用列表；每次提问为独立记录 |

视图适配要点：金额单位随 `metric.unit` 动态渲染（契约值为「元」，不再固定「万元」）；契约缺失字段（同比、RMSE、区间覆盖率、ARR、负责人、健康分、NPS、命中明细）统一显示「—」或「命中待查」，不以 0 或虚构值占位；异常详情在无序列数据时以「实际 / 期望 / Z 分数」单点对比替代折线；审单建议无动作枚举时回退为「待人工复核」；问答返回本次记录并刷新会话标题。

`web/ai-app/src/__tests__/backend.spec.js` 全量重写为契约样例测试（6 组 30+ 断言）。

## 5. 权限点

IAM `V35__ai_permissions.sql` 下发与契约、前端声明完全一致：

| 权限点 | 使用方 | 角色 |
| --- | --- | --- |
| `ai:forecast:read` | 预测页签与模型/批次查询 | 租户管理员、财务、管理层 |
| `ai:forecast:run` | 「手动重算」 | 租户管理员、数据运营 |
| `ai:risk:read` | 风险页签、异常检测、预警确认 | 租户管理员、销售管理 |
| `ai:audit:read` | 审单队列与详情 | 租户管理员、财务、内控 |
| `ai:audit:review` | 通过 / 退回 / 转人工 | 租户管理员、内控复核 |
| `ai:assistant:ask` | 智能问答 | 全体员工 |

冒烟以 `tenantadmin` 覆盖全部权限点；跨租户用例 `tenantadmin2 / tnt_second` 验证流失评分隔离（`cus_demo_001` 不可见、`cus_second_001` 可见）。

## 6. 平台接入

AI 包未包含平台侧接线，本次补齐（不改业务逻辑）：

| 位置 | 变更 |
| --- | --- |
| `platform/gateway/application.yml` | 新增路由 `ai`：`Path=/api/ai/**` → `${FL_AI_URI:http://localhost:8099}` |
| `deploy/docker-compose.yml` | 新增 `fl-biz-ai`（`MODULE: domains/ai`、postgres profile、`FL_DB_HOST=postgres`、审计与事件下游），网关注入 `FL_AI_URI` |
| `deploy/postgres/init.sql` | 新增 `CREATE DATABASE fl_ai;` |
| `scripts/start-local.sh` | 启动 `fl-biz-ai`（8099）与 `fl-ai-app`（5187）、健康检查、网关 URI 与横幅 |
| `.env.example` | 新增 `FL_AI_URI` |

## 7. 验证记录

| 验证项 | 命令 | 结果 |
| --- | --- | --- |
| 后端单测 | `mvn -B test` | BUILD SUCCESS，23 模块 584 用例 0 失败（`fl-biz-ai` 39） |
| 前端安装构建 | `npm install` / `npm run build` | 全部工作区构建成功 |
| 前端单测 | `npm run test -w @fl/workbench`、`npm run test:ai` 等 | 53 + 770 全绿 |
| 冒烟（H2） | `FL_HCM_HEALTH_URL=… FL_FIN_HEALTH_URL=… python3 scripts/smoke-test.py` | 388/388 通过 |
| 冒烟（postgres） | 同上，`SPRING_PROFILES_ACTIVE=postgres` | 388/388 通过 |
| 浏览器走查 | `http://localhost:5173/apps/ai?tab=…`（`tenantadmin` / `tnt_demo`，真实接口） | 五条链路通过 |

浏览器走查证据（真实接口 `/api/ai/**`）：

1. **预测**：华东 · 销售收入 · 线性回归；「手动重算」后批次期数由 3 变 6，预测明细出现 2026-12～2027-05 的预测值与置信区间（如 2026-12 预测 1,299,636.4，区间 1,270,404.6～1,328,868.1），回测准确率 99.272%、MAPE 0.728%、3 期回测实际/拟合对照。
2. **流失分层**：高风险 2 家（占比 50%、平均 82.5）、中风险 1 家、低风险 1 家；四类特征贡献条；名单 4 家按分数降序，状态「待跟进 / 跟进中」由预警状态回填。
3. **异常检测**：4 个事件（营业收入 P1、回款 P1、库存 P1、成本 P2），已确认 1 / 待确认 3；详情展示实际 620000 元、期望 1138333.33 元、Z 分数 -11.11 与归因文案。
4. **审单**：待审 3 单合计 ¥103.2 万、高风险 ¥78.0 万；抽屉展示 2 条命中规则（级别、证据 JSON）与建议动作；点击「通过」后单据出队，审计留痕新增本次复核。
5. **问答**：提问「华东区域下一季度销售预测是多少？」返回 6 期预测值、MAPE/偏差率/准确率，并附「数据来源与口径 · 3 项」（预测批次、数据序列、销售预测口径）；「华辰制造为什么会流失？」返回分层结论与 3 项来源；未知主体返回 `NO_DATA` 且无引用。

## 8. P2 阶段总收尾

P2 共 18 个单元全部并入 `p2-complete`，明细（正式名、业务域、完成版本、后端服务、前端入口）见 README「16. P2 交付总览」。汇总：

| 批次 | 单元数 | 单元 |
| --- | --- | --- |
| 一 · 制造 | 5 | MOM-05 工艺与 BOM、MOM-01 生产计划与排程、MOM-02 生产执行、MOM-03 质量管理、MOM-04 设备与 TPM |
| 二 · 财务与合同 | 5 | FIN-02 商旅与差旅、FIN-06 资金与银企、FIN-09 集团合并、GRC-02 法务与诉讼、GRC-03 内控与审计 |
| 三 · 供应链与客户 | 4 | SCM-04 物流与运输、SCM-05 需求计划与补货、CRM-05 售后服务与工单、CRM-06 渠道与经销 |
| 四 · 通用智能 | 4 | HCM-06 培训与学习、EAM-02 设施与空间、OAC-03 行政服务、DAI-04 智能预测与 AI 应用 |

P0 8 + P1 21 + P2 18 = **47 个单元产品矩阵全部落地**：20 个后端服务、15 个前端入口（工作台 + 管理端 + 13 个微应用）、15 份 OpenAPI 契约。

## 9. 交付产物

| 文件 | 用途 |
| --- | --- |
| `fenglin-cloud-hub-p2-complete-full.bundle` | 完整 bundle（`main`、`p2-batch4-common`、`p2-complete` 与标签） |
| `fenglin-cloud-hub-p2-complete-from-3a721e8e.bundle` | 增量 bundle（prerequisite `3a721e8e`、`4feac8d`） |
| `p2-complete-from-3a721e8e.patch` | 基于 `3a721e8e` 的完整补丁（`git format-patch --stdout`） |
| `P46-P2-COMPLETE-REPORT.md` | 本报告 |

使用方式：

```bash
# 完整
git clone --branch p2-complete <full.bundle> repo
# 增量（仓库已在 3a721e8e）
git fetch <incremental.bundle> refs/heads/p2-complete:refs/heads/p2-complete \
  refs/tags/p2-complete:refs/tags/p2-complete
# 补丁（含 docs/screenshots 二进制差异，需 --binary）
git apply p2-complete-from-3a721e8e.patch
```

`4feac8d` 是 AI 两包共同基点、同时是 `3a721e8e` 的祖先，增量 bundle 会将其记录为第二个 prerequisite，随基线一并满足（已在仅含 `3a721e8e` 历史的临时仓库实测可正常 fetch）。

校验和见同目录 `SHA256SUMS.txt`（在产物生成后统一计算，避免自引用）。

## 10. 已知缺口与风险

| 优先级 | 缺口 | 影响与建议 |
| --- | --- | --- |
| P1 | 契约无风险跟进写入端点 | 真实模式「记录跟进」禁用，跟进回到 CRM 客户成功流程；建议后端补 `POST /risk/churn/{id}/follow-ups` |
| P1 | 契约无异常事件详情/观测序列端点 | 详情仅单点对比，无历史曲线；建议补 `GET /risk/anomalies/{id}/series` |
| P1 | 契约无审单批量复核端点 | 批量逐条提交，请求数随勾选线性增长 |
| P1 | 审单列表不返回命中规则明细 | 列表显示「命中待查」，需进详情 |
| P2 | 流失契约缺 ARR、负责人、合约到期、健康分、NPS | 对应列显示「—」，以订单频次/金额/投诉工单替代 |
| P2 | 问答无多轮会话上下文 | 每次提问独立记录，历史会话按单条回放 |
| P2 | 预测无同比、RMSE、区间覆盖率 | 前端显示「—」，不虚构 |
| P2 | 冒烟脚本重复执行会因计数与状态断言累积失败 | 需每次重建库；建议脚本内置清理或按增量校验 |
| P2 | `fl-ai-app` 仅以 ESM 形式由工作台装载 | Docker web 镜像未纳入该微应用，独立访问需本地 dev/静态服务（5187） |

## 11. 后续建议

1. 推动后端补齐 10 章 P1 缺口端点，前端适配层已按「缺失即降级」设计，补端点只需替换对应请求。
2. 将智能域五条链路纳入 CI 真实模式回归（当前依赖手工走查与 H2/PG 冒烟）。
3. 预测与流失模型增加口径版本回溯（`ai_metric_projection` 已具备事件消费能力），支撑等保三级审计追溯。
