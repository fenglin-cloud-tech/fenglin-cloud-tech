# 丰麟云数据（Fenglin Cloud Data，BI 与智能应用）· 交付文档集总览

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-BI-DOC-00 |
| 文档名称 | 丰麟云数据交付文档集 · 总览（README） |
| 版本 | v1.0.0 |
| 编写日期 | 2026-12-22 |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线分支 / commit | `main` / `3bc3683`（`3bc3683f4c9570b83d88a42be95ea5618c5e7654`，2026-12-21） |
| 数据域服务 | `backend/domains/bi`（工件 `fl-biz-bi`，缺省端口 8097，库 `fl_bi`） |
| 智能域服务 | `backend/domains/ai`（工件 `fl-biz-ai`，缺省端口 8099，库 `fl_ai`） |
| 前端 | `frontend/apps/bi-app`（`@fl/bi-app`，端口 5185，微应用入口 `/apps/bi`）、`frontend/apps/ai-app`（`@fl/ai-app`，端口 5187，微应用入口 `/apps/ai`） |
| 契约 | `ecosystem/contracts/openapi/bi.yaml`（30 路径 / 41 操作）、`ecosystem/contracts/openapi/ai.yaml`（21 路径 / 25 操作）、`ecosystem/contracts/events/fl.bi.*.v1.schema.json`、`fl.ai.*.v1.schema.json` |
| 适用产品单元 | P1-18 / FL-BI-01 经营分析驾驶舱、P1-19 / FL-BI-02 自助分析与报表、P1-20 / FL-BI-03 指标与数据资产、P2-18 / DAI-04 智能预测与 AI |
| 编制 | 业务域产品经理（业务域产品矩阵口径） |
| 评审状态 | 待评审（文档交付稿） |

## 目录

1. [产品定位](#1-产品定位)
2. [覆盖产品单元（矩阵口径）](#2-覆盖产品单元矩阵口径)
3. [模块清单](#3-模块清单)
4. [系统上下文与集成关系](#4-系统上下文与集成关系)
5. [文档索引](#5-文档索引)
6. [事实来源与标注约定](#6-事实来源与标注约定)
7. [交付边界与已知限制](#7-交付边界与已知限制)
8. [变更记录](#8-变更记录)

---

## 1. 产品定位

丰麟云数据（Fenglin Cloud Data，简称 FL-BI）是「丰麟云枢（Fenglin Cloud Hub）」企业综合管理操作系统中**数据与智能业务域产品矩阵**，由两个服务、两个前端微应用构成一套「看数—查数—管数—算数」的闭环：

- `backend/domains/bi`（FL-BI）：把跨域业务数据以**只读分析快照**沉淀下来，向上提供经营分析驾驶舱、自助分析与报表、指标与数据资产治理三类产品单元；
- `backend/domains/ai`（DAI）：在**同一份租户内业务序列**上做预测、风险预警、智能审单与受限问答，只产出「预测值 / 评分 / 建议 / 答案」，不修改来源域数据。

| 维度 | 定位说明 |
| --- | --- |
| 平台归属 | 丰麟云枢「微服务中台 + 业务域产品矩阵 + 开放 API 生态」三层架构中的业务域产品矩阵成员（`docs/architecture/01-三层架构详细设计.md`） |
| 域内职责 | 指标口径与版本、数据集与语义模型、驾驶舱与报表、数据资产与质量、术语表；预测批次、流失评分、异常检测、审单建议、受限问答 |
| 数据权威性 | **不是**业务事务的 SoR。分析快照 `bi_dataset_row` 与历史序列 `ai_observation` 均为**来源域只读副本**，由 ETL / 同步任务写入（`docs/architecture/05-数据标准与事件机制.md` 规则 D1/D2/D6） |
| 上游依赖 | CRM / FIN / SCM / HCM / PM 等业务域只读数据；平台 IAM（账号与权限）、租户中台（租户上下文）、审计中台（操作留痕）、事件总线（Outbox + 投递） |
| 下游消费 | 工作台（应用入口与待办）、FIN（指标口径引用）、GRC（合规报表引用）、开放 API（`/api/bi/**`、`/api/ai/**`） |
| 部署形态 | SaaS 多租户原生；H2 内存库用于开发与测试，PostgreSQL 16 用于生产（启用 RLS）；支持公有云与私有化混合部署 |
| 安全基线 | 全表 `tenant_id` + PostgreSQL RLS（ENABLE + FORCE）双保险；等保三级安全体系；细粒度权限码 + 网关受信头二次校验 |

一句话定位：**用一套可追溯口径的指标与只读分析快照，支撑「管理层看驾驶舱、分析师自助取数、治理岗管口径」；再用同一批业务序列产出预测、风险与审单建议，所有 AI 结论均标注来源与口径，不替代人工决策。**

## 2. 覆盖产品单元（矩阵口径）

与 `docs/industry-matrix/01-unit-industry-matrix.md` 第 86–89 行一致，本域覆盖 4 个产品单元（3 个 P1 + 1 个 P2）：

| 交付码 | 官方码 | 单元名称 | 域内实现位置 | 前端页签 | 优先级 | 交付状态 |
| --- | --- | --- | --- | --- | --- | --- |
| P1-18 | FL-BI-01 | 经营分析驾驶舱 | `backend/domains/bi`（`BiDashboardService`、`BiRefreshAggregator`、`/api/bi/dashboards/**`） | 驾驶舱 · 驾驶舱列表 | P1 | 已实现（含种子数据 `cockpit_main`） |
| P1-19 | FL-BI-02 | 自助分析与报表 | `backend/domains/bi`（`BiAnalysisService`、`BiQueryEngine`、`/api/bi/datasets/**`、`/api/bi/reports/**`） | 自助分析 · 查询构建 / 已保存报表 | P1 | 已实现（含 3 个数据集、1 张样例报表） |
| P1-20 | FL-BI-03 | 指标与数据资产 | `backend/domains/bi`（`BiMetricService`、`/api/bi/metrics/**`、`/api/bi/assets/**`、`/api/bi/glossary/**`） | 指标资产 · 指标目录 / 数据资产 / 质量规则 / 业务术语表 | P1 | 已实现（含 4 个指标、6 个资产、3 条质量规则） |
| P2-18 | DAI-04 | 智能预测与 AI | `backend/domains/ai`（`AiForecastService`、`AiRiskService`、`AiAuditService`、`AiAssistantService`，`/api/ai/**`） | 智能域 · 经营预测 / 风险预警 / 智能审单 / 智能问答 | P2 | 已实现（算法为统计与规则基线，见 §7） |

> **口径说明**：`backend/domains/bi` 与 `backend/domains/ai` 是两个独立 Spring Boot 服务、两个独立数据库（`fl_bi`、`fl_ai`），**不做跨库 JOIN**；两者通过事件 `fl.bi.metric.changed.v1` 单向同步指标口径版本（`BiMetricService` 发布 → `AiEventConsumer` 投影到 `ai_metric_projection` 并回写 `ai_assistant_catalog.source_version`），再用 `FL_BI_URI` / `FL_AI_URI` 做服务发现。

### 2.1 不在本域范围的相邻能力

| 能力 | 归属 | 与本域关系 | 交接方式 |
| --- | --- | --- | --- |
| 业务单据与主数据（订单、凭证、员工、库存） | 各业务域（CRM/FIN/HCM/SCM/PM） | 本域只读其分析快照与经营序列，**不写回** | ETL/SYNC 写入 `bi_dataset_row`、`ai_observation`（仓库内无同步作业实现，见 §7） |
| 统一语义层（跨数据集建模、指标表达式引擎） | 平台数据中台（规划） | 本域只有**单数据集语义模型**（维度/度量/关系 JSON），无跨集联接与表达式解析 | `bi_semantic_model.relationships_json` 目前为空数组 |
| 实时数仓 / CDC 实时指标 | 平台数据中台（规划） | 本域为 T+? 快照与短 TTL 缓存，无流式管道 | 见 §7「未实现能力」 |
| 大规模 OLAP（ClickHouse/Doris） | 平台数据中台（规划） | 本域为行存 JSON + PostgreSQL 聚合下推，单次查询行数上限 10,000 | `BiRefreshAggregator`、`BiSnapshotCache` |
| AI 模型治理（注册、审批、漂移监控） | 平台 AI 中台（规划） | 本域模型是**参数化统计/规则基线**，无模型注册中心与效果漂移告警 | `ai_model_profile`、`ai_risk_model` 仅为配置表 |
| 报表可视化大屏制作器 | 不在本域 | 驾驶舱仅支持 KPI/LINE/BAR/PIE/TABLE 五类组件 | `BiSupport.WIDGET_TYPES` |

## 3. 模块清单

### 3.1 数据域后端（`backend/domains/bi`）

| 模块 | 主要类 | 表前缀 | 表数 | 对外操作 | 权限码 |
| --- | --- | --- | --- | --- | --- |
| 数据集与语义层 | `BiAnalysisService`、`BiQueryEngine`、`BiSnapshotCache`、`BiRepository` | `bi_dataset*`、`bi_semantic_model` | 4 | 6 | `bi:report:read`、`bi:report:write` |
| 自助分析与报表 | `BiAnalysisService`、`BiQueryEngine` | `bi_report*` | 3 | 12 | `bi:report:read`、`bi:report:write` |
| 经营分析驾驶舱 | `BiDashboardService`、`BiRefreshAggregator` | `bi_dashboard*` | 3 | 7 | `bi:dashboard:read/write/publish` |
| 指标与数据资产 | `BiMetricService` | `bi_metric*`、`bi_data_asset`、`bi_quality*`、`bi_glossary_term` | 7 | 16 | `bi:metric:read/write`、`bi:asset:read` |
| 事件与基础设施 | `BiEventController`、`BiEventConsumer`、Outbox（`backend/platform/eventbus`） | `bi_metric_projection`、`outbox_event`、`consumed_event` | 3 | 1（内部） | 服务凭据（不走用户端网关） |
| **合计** | 4 Controller、6 Service、约 3.1k 行 Java | — | **20** | **41 对外 + 1 内部** | **8 个权限码** |

> 表数核对：`bi_dataset`、`bi_dataset_field`、`bi_dataset_row`、`bi_semantic_model`、`bi_report`、`bi_report_schedule`、`bi_report_run`、`bi_dashboard`、`bi_dashboard_widget`、`bi_dashboard_version`、`bi_metric`、`bi_metric_version`、`bi_metric_lineage`、`bi_data_asset`、`bi_quality_rule`、`bi_quality_check`、`bi_glossary_term`、`bi_metric_projection` = 18 业务表；`outbox_event`、`consumed_event` = 2 基础设施表（`V1__init.sql`、`V2__outbox.sql`）。

### 3.2 智能域后端（`backend/domains/ai`）

| 模块 | 主要类 | 表前缀 | 表数 | 对外操作 | 权限码 |
| --- | --- | --- | --- | --- | --- |
| 智能预测 | `AiForecastService`、`ForecastEngine`、`ForecastAlgorithm` 三个实现 | `ai_model_profile`、`ai_observation`、`ai_forecast_*`、`ai_run_sequence` | 5 | 8 | `ai:forecast:read`、`ai:forecast:run` |
| 风险预警 | `AiRiskService`、`WeightedChurnScoringModel`、`ZScoreAnomalyDetector` | `ai_risk_model`、`ai_churn_score`、`ai_anomaly_point`、`ai_risk_alert` | 4 | 7 | `ai:risk:read` |
| 智能审单 | `AiAuditService`、`RuleBasedReviewModelAdvisor` | `ai_review_rule`、`ai_review_case`、`ai_review_finding` | 3 | 6 | `ai:audit:read`、`ai:audit:review` |
| 受限问答 | `AiAssistantService`、`RuleBasedAssistantReasoner` | `ai_assistant_catalog`、`ai_assistant_question`、`ai_assistant_answer`、`ai_metric_projection` | 4 | 4 | `ai:assistant:ask` |
| 事件与基础设施 | `AiEventController`、`AiEventConsumer`、Outbox | `outbox_event`、`consumed_event` | 2 | 1（内部） | 服务凭据 |
| **合计** | 4 Controller、4 Service、11 类推理组件、约 4.0k 行 Java | — | **18** | **25 对外 + 1 内部** | **6 个权限码** |

### 3.3 前端微应用

| 目录 / 文件 | 职责 | 关键视图 |
| --- | --- | --- |
| `frontend/apps/bi-app/src/App.vue` | 单页壳：三模块侧边导航、URL 参数（`tab`/`sub`/`dashboard`/`metric`/`dataset`/`autoquery`/`persona`）、权限裁剪、403 兜底 | — |
| `frontend/apps/bi-app/src/components/dashboard/` | 驾驶舱列表、详情、组件卡片、刷新、发布、版本查看 | `DashboardModule`、`DashboardListView`、`DashboardDetailView` |
| `frontend/apps/bi-app/src/components/analysis/` | 查询构建器（维度/度量/筛选/排序）、结果面板、保存对话框、订阅对话框、已保存报表列表 | `AnalysisModule`、`QueryBuilder`、`ResultPanel`、`SaveReportDialog`、`SubscribeDialog`、`SavedReportList` |
| `frontend/apps/bi-app/src/components/metric/` | 指标目录与详情、版本历史、血缘图、资产目录、质量规则、术语表 | `MetricModule`、`MetricCatalogView`、`MetricDetailView`、`LineageGraph`、`AssetCatalogView`、`QualityRuleView`、`GlossaryView` |
| `frontend/apps/bi-app/src/components/charts/` | 纯 SVG 图表：折线、柱状、环图、迷你趋势 | `LineChart`、`BarChart`、`DonutChart`、`Sparkline` |
| `frontend/apps/bi-app/src/permissions.js` | 权限集合（精确/域通配/全局通配）、视图模式（full/operator/readonly/denied）、动作可用性 | — |
| `frontend/apps/ai-app/src/App.vue` | 单页壳：四页签（预测/风险/审单/问答）、权限说明条、403 兜底 | — |
| `frontend/apps/ai-app/src/components/forecast/` | 实际 vs 预测同图、置信区间、模型与期间切换、手动重算 | `ForecastModule`、`ForecastChart` |
| `frontend/apps/ai-app/src/components/risk/` | 流失分层列表与特征贡献、异常点时序对比 | `RiskModule`、`ChurnView`、`AnomalyView`、`AnomalyChart` |
| `frontend/apps/ai-app/src/components/audit/` | 待审队列（按风险分排序）、命中规则与证据抽屉、单人/批量处理 | `AuditModule`、`AuditTicketDrawer` |
| `frontend/apps/ai-app/src/components/assistant/` | 问答输入、答案与来源/口径引用、历史会话 | `AssistantModule` |

### 3.4 交付物形态

| 形态 | 产物 | 说明 |
| --- | --- | --- |
| 后端服务 | `fl-biz-bi-0.1.0-SNAPSHOT.jar`、`fl-biz-ai-0.1.0-SNAPSHOT.jar` | Spring Boot 3 + JdbcTemplate + Flyway；H2（开发）/ PostgreSQL（生产 profile `postgres`） |
| 前端微应用 | `frontend/apps/bi-app/dist/bi-app.js`、`frontend/apps/ai-app/dist/ai-app.js` | Vite lib 模式 ESM，由统一工作台动态装载 |
| 数据库 | `fl_bi`（20 张表）、`fl_ai`（18 张表） | 迁移：BI `V1`/`V2`/`V3` + PG `V100`/`V110`；AI `V1`/`V2`/`V3`/`V103` + PG `V100`/`V104` |
| 契约 | `bi.yaml` 0.1.0、`ai.yaml` 0.1.0、9 个领域事件 schema（BI 4 + AI 5） | OpenAPI 3.0.3 + JSON Schema（事件） |

## 4. 系统上下文与集成关系

```mermaid
flowchart LR
    subgraph 用户端
        WB["丰麟云枢工作台<br/>/apps/bi · /apps/ai"]
        EXEC["管理层 / 经营分析师"]
        GOV["数据治理专员"]
        RISK["风控审单员"]
    end

    subgraph 平台底座
        GW["用户端网关 :8080<br/>JWT / 权限位图 / 限流"]
        IAM["IAM :8081<br/>账号 · 角色 · 权限码"]
        TEN["租户中台 :8082<br/>tenant_id 上下文"]
        AUD["审计中台 :8084<br/>操作留痕"]
        BUS["事件总线<br/>Outbox + HTTP/Kafka"]
    end

    subgraph 数据与智能域
        BI["fl-biz-bi :8097<br/>驾驶舱 / 自助分析 / 指标资产"]
        AI["fl-biz-ai :8099<br/>预测 / 风险 / 审单 / 问答"]
        DB1[("fl_bi<br/>PostgreSQL + RLS")]
        DB2[("fl_ai<br/>PostgreSQL + RLS")]
    end

    subgraph 来源业务域
        CRM["CRM :8095"]
        FIN["FIN :8088"]
        SCM["SCM :8094"]
        HCM["HCM :8087"]
    end

    EXEC --> WB
    GOV --> WB
    RISK --> WB
    WB --> GW
    GW --> BI
    GW --> AI
    GW --> IAM
    BI --> TEN
    AI --> TEN
    BI --> AUD
    AI --> AUD
    BI --> DB1
    AI --> DB2
    CRM -.->|"只读分析快照 / 历史序列<br/>ETL·SYNC（外部作业）"| BI
    FIN -.->|"只读分析快照 / 历史序列"| BI
    SCM -.->|"只读分析快照"| BI
    HCM -.->|"只读分析快照"| BI
    FIN -.->|"REVENUE/COST/CASHFLOW/COLLECTION 序列"| AI
    CRM -.->|"SALES 序列 / 流失特征"| AI
    BI -->|"fl.bi.metric.changed.v1"| BUS
    BUS -->|"指标口径版本投影"| AI
    BI -->|"fl.bi.dashboard.published.v1<br/>fl.bi.report.generated.v1<br/>fl.bi.quality.failed.v1"| BUS
    AI -->|"fl.ai.forecast.completed.v1<br/>fl.ai.risk.alert.raised.v1<br/>fl.ai.review.suggested.v1<br/>fl.ai.assistant.answered.v1"| BUS
```

### 4.1 集成清单

| 方向 | 对方 | 通道 | 具体内容 | 证据 |
| --- | --- | --- | --- | --- |
| 入站 | 用户端网关 | HTTP `/api/bi/**` | 注入 `X-FL-User` / `X-FL-Tenant` / `X-FL-Perms`，域内 `@RequirePermission` 二次校验 | `backend/platform/gateway/src/main/resources/application.yml` L138–146 |
| 入站 | 用户端网关 | HTTP `/api/ai/**` | 同上，路由到 8099 | 同上 L147–150 |
| 入站 | 事件总线 | HTTP `POST /internal/events` | 消费 `fl.bi.metric.changed.v1`，按 `(consumer, eventId)` 幂等 | `BiEventConsumer`、`AiEventConsumer` |
| 入站 | ETL / 同步作业（外部） | 直写分析表 | 写 `bi_dataset_row`、`ai_observation`；服务只读 | `V1__init.sql` 表注释 |
| 出站 | 审计中台 | `AuditClient`（HTTP） | 报表导出、驾驶舱发布、指标版本、质量校验、预测批次、审单结论、问答 | 各 Service `audit(...)` 调用 |
| 出站 | 事件总线 | Outbox（`DomainEventPublisher`） | 4 个 BI 事件 + 5 个 AI 事件（见 04 文档） | `BiTopics`、`AiTopics` |
| 出站 | 前端 | OpenAPI 契约 | 41 + 25 个操作 | `ecosystem/contracts/openapi/{bi,ai}.yaml` |

## 5. 文档索引

| # | 文档 | 内容要点 | 主要读者 |
| --- | --- | --- | --- |
| 00 | [00-README.md](00-README.md) | 定位、单元矩阵、模块清单、上下文、边界 | 全部 |
| 01 | [01-需求规格说明书.md](01-需求规格说明书.md) | 范围、角色权限、功能需求（FR）、非功能需求、数据口径、验收标准、追踪矩阵 | 产品、研发、测试 |
| 02 | [02-功能与工作流设计.md](02-功能与工作流设计.md) | 数据集→看板流程、指标口径流程、预测任务流程、状态机、权限与跨域联动 | 产品、研发 |
| 03 | [03-数据库设计.md](03-数据库设计.md) | ER 图、38 张表逐表设计、索引、RLS、迁移规范、容量估算 | 研发、DBA |
| 04 | [04-接口文档.md](04-接口文档.md) | 统一约定、66 个操作、错误码、事件契约、示例 | 研发、集成方 |
| 05 | [05-UIUX设计.md](05-UIUX设计.md) | 信息架构、设计令牌、组件、状态设计、交互细则、可访问性 | 设计、前端 |
| 06 | [06-测试用例.md](06-测试用例.md) | 24 个测试类（77 个用例）+ 14 个前端 spec、功能/权限/隔离/性能用例、执行方式 | 测试、研发 |
| 07 | [07-性能测试报告.md](07-性能测试报告.md) | BI 读 P95 900ms 口径与实测、瓶颈、优化、容量模型、残余风险 | 研发、SRE |
| 08 | [08-安全评估报告.md](08-安全评估报告.md) | 租户隔离、数据范围、脱敏现状、越权测试、审计、风险与整改 | 安全、架构 |
| 09 | [09-部署运维手册.md](09-部署运维手册.md) | 环境、构建、配置项、启停、健康检查、监控、备份、升级回滚、排障 | SRE、实施 |
| 10 | [10-用户操作手册.md](10-用户操作手册.md) | 业务分析与管理层操作步骤（看板、取数、导出、订阅、预测解读、问答） | 业务用户 |
| 11 | [11-系统管理员手册.md](11-系统管理员手册.md) | 指标、数据集、语义模型、驾驶舱、权限、质量规则、模型与规则的维护 | 租户管理员、数据治理 |
| 12 | [12-交付与验收清单.md](12-交付与验收清单.md) | 交付物清单、验收项与证据、遗留项、签署表 | 项目经理、客户 |

## 6. 事实来源与标注约定

本文档集只描述**代码与配置中真实存在的能力**，不写规划中的功能。主要事实来源：

| 类别 | 具体路径 |
| --- | --- |
| 服务实现 | `backend/domains/bi/src/main/java/com/fenglin/cloud/bi/*.java`、`backend/domains/ai/src/main/java/com/fenglin/cloud/ai/*.java`、`backend/domains/ai/src/main/java/com/fenglin/cloud/ai/inference/*.java` |
| 数据库 | `backend/domains/bi/src/main/resources/db/migration/{V1__init,V2__outbox,V3__seed}.sql`、`backend/domains/bi/src/main/resources/db/postgresql/{V100__bi_rls,V110__perf_bi_row_jsonb}.sql`；AI 同名目录 `{V1,V2,V3,V103}` + `postgresql/{V100__ai_rls,V104__ai_run_sequence_rls}.sql` |
| 配置 | `backend/domains/bi/src/main/resources/application.yml`、`backend/domains/ai/src/main/resources/application.yml`、`backend/platform/gateway/src/main/resources/application.yml` |
| 契约 | `ecosystem/contracts/openapi/bi.yaml`、`ecosystem/contracts/openapi/ai.yaml`、`ecosystem/contracts/events/fl.bi.*.json`、`fl.ai.*.json` |
| 架构与性能 | `docs/architecture/03-等保三级安全体系.md`、`docs/architecture/04-性能指标与SLO.md`、`docs/architecture/05-数据标准与事件机制.md`、`docs/perf/09-第二轮性能补强报告.md`、`docs/perf/10-P4-release收口报告.md`、`docs/perf/03-结果与SLO对照.md` |
| 前端 | `frontend/apps/bi-app/src/**`、`frontend/apps/ai-app/src/**`、两个 `vite.config.js` |
| 测试 | `backend/domains/bi/src/test/java/com/fenglin/cloud/bi/*.java`、`backend/domains/ai/src/test/java/com/fenglin/cloud/ai/*.java`、`frontend/*/src/**/*.spec.js` |

**标注约定**（全文统一）：

| 标记 | 含义 |
| --- | --- |
| ✅ 已实现 | 代码中存在且被测试覆盖 |
| ⚠️ 部分实现 | 有数据结构或接口，但能力边界明显（如语义模型无跨集关系、调度只有 `next_run_at` 字段无定时器） |
| ⛔ 未实现 | 明确不具备该能力，文档中给出替代方式或后续建议 |

## 7. 交付边界与已知限制

### 7.1 四个明确未实现的能力（本次交付如实标注）

| 能力 | 当前状态 | 代码事实 | 影响与替代 |
| --- | --- | --- | --- |
| **统一语义层** | ⛔ 未实现（仅单数据集语义模型） | `bi_semantic_model` 只存 `dimensions_json` / `measures_json` / `relationships_json`；`relationships_json` 全为 `[]`；查询引擎 `BiQueryEngine` 在**单数据集**行集合上分组，无 JOIN、无指标表达式解析；指标 `formula` / `caliber` 仅为文本登记，不参与计算 | 跨域口径需在 ETL 侧预聚合进同一数据集；指标公式与线上计算口径可能不一致，需人工核对（见 11 文档 §4.3） |
| **实时数仓** | ⛔ 未实现 | 全仓无 Flink/Kafka Streams/CDC 消费管道；`bi_dataset_row.synced_at`、`ai_observation.synced_at` 由外部作业写入；服务无 `@Scheduled` 任务 | 数据新鲜度取决于外部同步频率；驾驶舱刷新是「重新查询同一快照」，不是拉新数据 |
| **大规模 OLAP** | ⛔ 未实现 | 分析快照为行存 `row_json`（`VARCHAR(4000)`）+ PostgreSQL 聚合下推；单次查询/聚合行数上限 `MAX_QUERY_LIMIT*10 = 10,000`（`BiSupport`、`BiSnapshotCache`、`BiRefreshAggregator`）；查询结果 `limit ≤ 1,000` | 数据集超过 1 万行后仅前 1 万行参与计算；大数据量场景需引入列存/OLAP（见 07 文档容量模型） |
| **AI 模型治理** | ⛔ 未实现 | 无模型注册/审批/灰度/漂移监控；`ai_model_profile.model_version` 仅在更新参数时自增；算法为移动平均 / 一次指数平滑 / 最小二乘线性回归三种统计基线（`inference/`）；审单与问答为规则基线（`rule_model_v1`、`rule_based_assistant_v1`）；无外部大模型调用 | 预测准确率需人工看回测 MAPE；问答仅覆盖 5 类意图，越界一律 `NO_DATA` |

### 7.2 其他边界与限制

| 项 | 事实 | 说明 |
| --- | --- | --- |
| 报表订阅调度 | `bi_report_schedule.next_run_at` 会被计算，但仓库内**无定时器**，需外部调度调用 `POST /api/bi/schedules/{id}/run` | 见 09 文档 §7.3 |
| 驾驶舱自动刷新 | `refresh_interval_sec`（30–3600 秒）仅为前端轮询依据，服务端不推送 | 前端 `DashboardDetailView` 按该值轮询 `/refresh` |
| 数据脱敏 | 未实现字段级脱敏；`bi_data_asset.sensitivity`（PUBLIC/INTERNAL/SENSITIVE）仅为元数据标记 | 导出 CSV 为全量列（见 08 文档 §5.2） |
| 数据范围（行级） | 仅租户级隔离，**无部门/区域数据范围**；同租户内具备读权限即可读全部数据集与看板 | 见 08 文档 §4.2 |
| 单体聚合上限 | 单数据集 `bi_dataset_row` 读取上限 10,000 行；`bi_dataset.row_count` 可大于该值，但计算只取前 1 万行 | 需在数据集设计时控制粒度 |
| AI 置信度语义 | `confidence` 由意图与来源数**规则计算**（METRIC 0.95 / FORECAST 0.92 / CHURN·ANOMALY 0.90 / REVIEW 0.88，来源 <2 时减 0.08），不是统计置信度 | 不得对外表述为「模型置信概率」 |
| 前端演示模式 | `frontend/apps/bi-app`、`frontend/apps/ai-app` 默认 `mock=1`（演示数据），需 `?biMock=0` / `?aiMock=0` 或界面开关切真实接口 | 见 09 文档 §6.4 |
| 前端权限常量 | `frontend/apps/bi-app/src/constants.js` 中 `BI_PERMISSIONS.REPORT_EXPORT` / `REPORT_SUBSCRIBE` 未定义，演示视角里为 `undefined`（被 `filter(Boolean)` 过滤）；导出/订阅实际复用 `bi:report:read` / `bi:report:write` | 已在 05 文档 §6.4 标注，建议后续清理 |

## 8. 变更记录

| 版本 | 日期 | 变更内容 | 编制 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 首次建立丰麟云数据（BI + AI）13 份交付文档；基线 `main@3bc3683`；覆盖 P1-18/19/20 与 P2-18 四个产品单元；明确标注统一语义层、实时数仓、大规模 OLAP、AI 模型治理四项未实现能力 | 业务域产品经理 |
