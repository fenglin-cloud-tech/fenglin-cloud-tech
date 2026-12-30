# 丰麟云协同（OAC）交付文档集 · 总览

## 文档信息

| 项 | 内容 |
| --- | --- |
| 文档编号 | OAC-DOC-00 |
| 文档名称 | 丰麟云协同（OAC）交付文档集总览与阅读指南 |
| 产品名称 | 丰麟云协同（Fenglin Cloud Collaboration，简称 OAC） |
| 产品定位 | 丰麟云枢业务域产品矩阵中的协同办公与行政服务域，承担公告、文档、会议、日程、任务、档案、知识库、行政服务与服务台能力 |
| 所属平台 | 丰麟云枢（Fenglin Cloud Hub）企业综合管理操作系统 |
| 交付版本 | V1.0 |
| 基线仓库 | `fenglin-cloud-tech`，`main` 分支，提交 `3bc3683` |
| 代码范围 | 服务 `backend/domains/oac`；前端 `frontend/apps/oac-app`；契约 `ecosystem/contracts/openapi/oac.yaml`；架构 `docs/architecture` |
| 编制角色 | 业务域产品经理 |
| 评审角色 | 平台架构师、研发负责人、测试负责人、运维负责人 |
| 编制日期 | 2026-12-22 |
| 文档状态 | 已评审，待随版本归档 |
| 密级 | 内部 |

## 变更记录

| 版本 | 日期 | 修订人 | 修订说明 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 业务域产品经理 | 首次成体系交付：依据 `main@3bc3683` 代码、迁移脚本、OpenAPI 契约与架构文档，编制 13 份文档；明确标注电子签、文件本体存储、跨系统流程编排等未实现能力 |

## 目录

- [1. 文档集清单](#1-文档集清单)
- [2. 阅读路径](#2-阅读路径)
- [3. 产品范围与边界](#3-产品范围与边界)
- [4. 已实现能力总览](#4-已实现能力总览)
- [5. 明确未实现能力](#5-明确未实现能力)
- [6. 事实来源与核对方法](#6-事实来源与核对方法)
- [7. 术语表](#7-术语表)
- [8. 版本与维护约定](#8-版本与维护约定)

## 1. 文档集清单

| 序号 | 文件名 | 文档名称 | 主要读者 | 核心内容 |
| --- | --- | --- | --- | --- |
| 00 | `00-README.md` | 交付文档集总览与阅读指南 | 全体 | 清单、范围、边界、术语、事实来源 |
| 01 | `01-需求规格说明书.md` | 需求规格说明书 | 产品、研发、测试、客户 | 角色、场景、功能需求编号、非功能需求、验收口径 |
| 02 | `02-功能与工作流设计.md` | 功能与工作流设计 | 研发、测试、实施 | 申请-审批-执行-归档主流程、状态机、事件、报修转 EAM 联动 |
| 03 | `03-数据库设计.md` | 数据库设计 | 研发、DBA、运维 | 46 张表、ER 图、关键字段、索引、Flyway 与 RLS |
| 04 | `04-接口文档.md` | 接口文档 | 研发、集成方 | 统一响应、错误码、约 100 个接口分组清单、事件契约 |
| 05 | `05-UIUX设计.md` | UI/UX 设计 | 设计、前端、实施 | 信息架构、页面清单、状态表达、权限可见性、Mock 机制 |
| 06 | `06-测试用例.md` | 测试用例 | 测试、研发 | 30 个测试类映射、用例明细、覆盖矩阵 |
| 07 | `07-性能测试报告.md` | 性能测试报告 | 测试、运维、客户 | 未实测声明、SLO 目标、S1-S7 场景方案、风险 |
| 08 | `08-安全评估报告.md` | 安全评估报告 | 安全、运维、客户 | 现有控制、STRIDE 分析、等保三级对照、缺口整改 |
| 09 | `09-部署运维手册.md` | 部署运维手册 | 运维、实施 | 拓扑、配置项、部署步骤、巡检、备份、故障处理 |
| 10 | `10-用户操作手册.md` | 用户操作手册 | 员工、行政、审批人 | 分角色操作步骤与常见问题 |
| 11 | `11-系统管理员手册.md` | 系统管理员手册 | 系统管理员、实施 | 权限点配置、参数开关、字典维护、审计查询 |
| 12 | `12-交付与验收清单.md` | 交付与验收清单 | 项目经理、客户 | 交付物清单、验收项、遗留项、签字表 |

## 2. 阅读路径

| 角色 | 建议阅读顺序 | 说明 |
| --- | --- | --- |
| 客户业务负责人 | 00 → 01 → 02 → 12 | 先确认范围与流程，再对照验收清单 |
| 产品/实施顾问 | 00 → 01 → 02 → 05 → 10 → 11 | 关注能力边界、界面与配置方式 |
| 后端研发 | 02 → 03 → 04 → 06 → 08 | 关注状态机、表结构、契约与安全约束 |
| 前端研发 | 04 → 05 → 02 | 关注接口形态、页面结构、状态表达 |
| 测试 | 01 → 02 → 04 → 06 → 07 | 关注需求编号、状态迁移、接口与用例 |
| 运维 | 09 → 07 → 08 → 03 | 关注部署、容量、安全基线与迁移 |
| 安全合规 | 08 → 03 → 04 | 关注租户隔离、审计、权限与缺口 |

```mermaid
flowchart LR
    A["00 总览"] --> B["01 需求规格"]
    B --> C["02 功能与工作流"]
    C --> D["03 数据库设计"]
    C --> E["04 接口文档"]
    E --> F["05 UIUX 设计"]
    D --> G["06 测试用例"]
    F --> G
    G --> H["07 性能测试"]
    G --> I["08 安全评估"]
    H --> J["09 部署运维"]
    I --> J
    J --> K["10 用户手册"]
    J --> L["11 管理员手册"]
    K --> M["12 交付验收"]
    L --> M
```

## 3. 产品范围与边界

### 3.1 范围内

| 能力域 | 模块 | 代码入口 | 说明 |
| --- | --- | --- | --- |
| 协同办公 P0 | 公告 | `OacAnnouncementService` | 分类、草稿/发布/撤回、置顶、已读回执、附件元数据 |
| 协同办公 P0 | 文档 | `OacDocumentService` | 文件夹、文档、版本、公开/部门/私有可见性、搜索 |
| 协同办公 P0 | 会议 | `OacMeetingService` | 会议室、预约、参会人、纪要、提醒、冲突检测 |
| 协同办公 P0 | 日程 | `OacScheduleService` | 个人/团队日程 |
| 协同办公 P0 | 任务 | `OacTaskService` | 个人/团队任务、负责人、截止日期、状态流转、评论 |
| 协同办公 P0 | 附件元数据 | `OacAttachmentService` | 仅登记 `file_url` 等元数据，不承载文件本体 |
| 档案管理 P1 | 档案 | `OacArchiveService` | 分类、案卷/文件、保管期限、到期提醒、借阅、版本、访问日志 |
| 知识库 P1 | 知识 | `OacKnowledgeService` | 知识空间、分类、文章与版本、评论、审核发布、检索 |
| 行政服务 OAC-03 | 用车 | `OacAdminVehicleService` | 车辆、司机、用车申请、审批、派车、归还、里程核算 |
| 行政服务 OAC-03 | 访客与门禁 | `OacAdminVisitorService` | 访客登记、审批、进出、门禁通行证（引用 EAM id） |
| 行政服务 OAC-03 | 办公用品 | `OacAdminSupplyService` | 用品台账、领用申请、审批、出库（引用 SCM 物料/库存） |
| 行政服务 OAC-03 | 食堂与餐补 | `OacAdminMealService` | 菜单、订餐、餐补生成与发放 |
| 行政服务 OAC-03 | 宿舍 | `OacAdminDormService` | 宿舍房间、入住分配、退宿 |
| 行政服务 OAC-03 | 行政费用 | `OacAdminExpenseService` | 费用归集、审批、报销批次归集（引用报销域单据） |
| 行政服务 OAC-03 | 服务台工单 | `OacAdminTicketService` | 服务目录、报修工单、处理流转、转 EAM 工单 |
| 跨域联动 P5 | 资产领用转 EAM | `OacAdminAssetService` | 按 `source_ref` 幂等转 EAM 资产领用 |
| 平台集成 | 事件发布/消费 | `OacEventController`、`OacTopics` | 事务性 Outbox 发布 9 类事件，消费 2 类 EAM 事件 |

### 3.2 范围外（本版本不做）

| 项 | 说明 |
| --- | --- |
| 电子签与电子签章 | 代码与契约均无签名、签章、验签接口与数据表，公文流转不提供法律效力签署 |
| 文件本体存储 | OAC 不保存文件二进制，仅保存 `oac_attachment.file_url` 元数据；无上传、下载、预览、病毒扫描接口 |
| 通用 BPM 流程引擎 | 审批通过状态字段流转实现，不支持自定义多节点、会签、加签、条件分支、流程版本化 |
| 跨系统流程编排 | 仅点对点 EAM 联动与事件投递，无编排引擎（如 Saga/工作流编排服务） |
| 公文发文/收文全流程 | 无独立公文模块与文号管理；公文场景由文档 + 档案组合承载 |
| 报表与导出 | 无服务端导出、打印、水印、PDF 生成接口 |
| 移动端原生应用 | 仅提供 `frontend/apps/oac-app` 响应式 Web 前端 |

> 说明：上表是交付验收的硬边界。任何对外销售材料不得把范围外能力描述为已交付。

## 4. 已实现能力总览

| 维度 | 现状 | 证据 |
| --- | --- | --- |
| 服务形态 | Spring Boot 3.3.5 单体微服务，`artifactId=fl-biz-oac`，端口 8093 | `backend/domains/oac/pom.xml`、`application.yml` |
| 数据存储 | 默认 H2（`MODE=PostgreSQL`）用于本地与测试；`postgres` profile 连 `fl_oac` 并启用 Flyway | `application.yml` |
| 迁移脚本 | V1 主数据、V2 Outbox、V3 种子、V4 档案知识、V5 档案知识种子、V6 行政服务、V7 行政种子、V8 跨域；PG 专属 V100/V101/V102 开启 RLS | `db/migration`、`db/postgresql` |
| 数据表 | 业务表 46 张（含 `outbox_event`、`consumed_event`） | 见 03 章 |
| 接口 | OpenAPI `oac.yaml` 约 100 个 path，统一响应 `{code,message,requestId,data}` | `ecosystem/contracts/openapi/oac.yaml` |
| 多租户 | 所有业务表带 `tenant_id`；PostgreSQL 通过 RLS 强制隔离；H2 下由查询条件隔离 | V100-V102 |
| 权限 | 网关受信头 + 域内 `@RequirePermission` 二次校验，14 个权限点 | `OacController`、`OacAdminController` |
| 事件 | 9 个发布 topic（8 个在 `OacTopics`，1 个 `fl.oac.admin.asset.issued.v1` 在 `OacAdminAssetService` 内），2 个消费 topic，Outbox + `consumed_event` 幂等 | `OacTopics.java`、`OacEventController.java` |
| 审计 | 关键写操作经 `OacAudit` 上报审计中台 | `OacAudit.java` |
| 前端 | Vue 3 + Vite，9 个业务视图 + 6 个行政模块，支持 Mock/真实接口切换 | `frontend/apps/oac-app/src` |
| 自动化测试 | 后端 30 个测试类、前端 11 个 spec | `backend/domains/oac/src/test`、`frontend/apps/oac-app/src/**/__tests__` |

## 5. 明确未实现能力

以下能力在本基线中**没有实现**，文档中一律以“未实现/待规划”表述，禁止在需求、演示、标书中写成已具备：

1. **电子签**：无签名证书、无签章图片、无签署流水、无验签；`oac_attachment` 不支持签名附件。
2. **文件本体存储与处理**：无对象存储对接、无分片上传、无下载鉴权接口、无病毒扫描、无在线预览、无格式转换。
3. **跨系统流程编排**：无流程定义、无编排引擎、无补偿事务；OAC 与 EAM/SCM/报销域之间是“单据引用 + 事件通知”的松耦合，不是分布式事务。
4. **档案销毁执行**：状态常量含 `DESTROYED`，但无销毁接口，销毁只能由 DBA 走数据治理流程。
5. **会议结束**：状态常量含 `FINISHED`，但代码只提供取消，无“结束会议”接口。
6. **聚合总览接口**：前端首页数据由 `frontend/apps/oac-app/src/api.js` 聚合多次请求，后端无 `/api/oac/overview`。
7. **资产领用接口的契约收录**：`/api/oac/admin/asset-issues` 控制器已实现，但 `oac.yaml` 尚未收录。
8. **报销回款回写**：报销批次状态含 `REIMBURSED`，代码只实现 `COLLECTED → SUBMITTED`，回款状态需报销域回写（当前无消费实现）。
9. **导入导出、打印、水印**：均无。

```mermaid
flowchart TB
    subgraph DONE["已实现（本基线可交付）"]
        A1["公告 / 文档 / 会议 / 日程 / 任务"]
        A2["档案 / 知识库"]
        A3["行政服务 7 类单据"]
        A4["EAM 报修与资产领用联动"]
        A5["事件 Outbox + 幂等消费"]
    end
    subgraph TODO["未实现（需单独立项）"]
        B1["电子签与签章"]
        B2["文件本体存储 / 预览 / 病毒扫描"]
        B3["BPM 流程引擎与跨系统编排"]
        B4["档案销毁执行 / 会议结束"]
        B5["导出打印水印 / 报表"]
    end
    DONE -->|"边界清晰、按引用解耦"| TODO
```

## 6. 事实来源与核对方法

| 事实类别 | 事实来源路径 | 核对方式 |
| --- | --- | --- |
| 接口路径与参数 | `ecosystem/contracts/openapi/oac.yaml` | 与 `OacController`、`OacAdminController`、`OacArchiveController`、`OacKnowledgeController` 的 `@*Mapping` 逐个对照 |
| 状态机 | `OacSupport.java` 状态常量与各 Service 的校验分支 | 以代码为准；OpenAPI 描述与代码不一致处在 02 章标注 |
| 数据表与字段 | `backend/domains/oac/src/main/resources/db/migration/V1-V8` | 逐表提取 `CREATE TABLE` 与索引 |
| 租户隔离 | `db/postgresql/V100-V102` | 统计 `CREATE POLICY` 与 `ENABLE ROW LEVEL SECURITY` |
| 事件 | `OacTopics.java`、`OacAdminAssetService`、`OacEventController` | 与 `ecosystem/contracts/events` 下 v1 schema 对照 |
| 错误码 | `backend/platform/common/.../ApiException.java`、`GlobalExceptionHandler.java` | 8 个错误码，HTTP 状态映射固定 |
| 性能目标 | `docs/architecture/04-性能指标与SLO.md` | 业务域 P95 与核心 API SLO |
| 安全基线 | `docs/architecture/03-等保三级安全体系.md` | TLS1.3、MFA、RBAC+ABAC、RLS、审计留存 |
| 部署 | `deploy/docker-compose.yml`、helm values、网关 `FL_OAC_URI` | 容器名 `fl-biz-oac`、端口 8093 |

核对原则：

- **代码优先于文档**：OpenAPI 描述与代码冲突时，以代码为准，并在文档中显式写出差异。
- **不臆造字段**：文档中出现的表名、字段名、接口路径均可在上述路径检索到。
- **不虚构测试结果**：07 章性能报告如实声明“本轮未执行压测”，仅给方案与阈值。

## 7. 术语表

| 术语 | 英文/标识 | 含义 |
| --- | --- | --- |
| 丰麟云枢 | Fenglin Cloud Hub | 企业综合管理操作系统，统一工作入口 |
| 丰麟云协同 | OAC | 本产品，协同办公与行政服务域 |
| 业务域 | Domain | 微服务中台下的独立业务单元，独立库、独立部署 |
| SoR | System of Record | 数据权威源；OAC 在协同与行政单据上是 SoR，在资产、库存、报销上是引用方 |
| Outbox | Transactional Outbox | 本地事务内写 `outbox_event`，由中继异步投递，保证“不丢事件” |
| RLS | Row Level Security | PostgreSQL 行级安全，按 `tenant_id` 强制隔离 |
| 幂等 | Idempotency | 同一 `eventId`/`source_ref` 重复提交不产生重复业务结果 |
| 关联引用 | Reference | 仅存对方单据 id 与单号，不复制对方台账，不写对方表 |
| 权限点 | Permission | 形如 `oac:admin:approve` 的最小授权单元 |
| 受信头 | Trusted Header | 网关注入的 `X-FL-User`/`X-FL-Tenant`/`X-FL-Perms` |

## 8. 版本与维护约定

| 约定 | 内容 |
| --- | --- |
| 文档版本 | 与产品版本同号；本版 V1.0 对应基线 `main@3bc3683` |
| 变更触发 | 新增接口、状态迁移、表结构、错误码、权限点、事件 topic 任一变化，同步更新 01/02/03/04 并追加变更记录 |
| 契约只增不改 | 已发布事件 schema 与已发布接口字段只增不改；破坏性变更走 v2 topic 与接口版本 |
| 迁移号段 | V1-V99 业务表；V100-V199 RLS；只读已发布迁移，修正用新版本追加 |
| 交付归档 | 本目录整体归档，文件名固定，不得改名 |
| 评审留痕 | 每次评审在 12 章验收记录表追加一行，记录日期、参与角色与结论 |
