# 接口契约目录（design-any / contracts）

> 本目录只放**契约**，不放实现。所有文件为设计基线，研发按契约实现，CI 按契约做兼容性校验。
> 契约版本：v1（2026-12 基线）。破坏性变更必须走 ADR + 双版本并行，最少保留 6 个月。

## 1. 文件清单

| 文件 | 类型 | 覆盖能力 | 权威读者 |
| --- | --- | --- | --- |
| [suite-manifest.schema.json](suite-manifest.schema.json) | JSON Schema 2020-12 | 行业套件包清单（`manifest.json`）结构与校验规则 | 套件工厂、套件作者、CI |
| [suite-factory.openapi.yaml](suite-factory.openapi.yaml) | OpenAPI 3.1 | 套件导入/导出/校验/发布/市场评审/租户自定义 | `fl-mid-suite`、`fl-mid-tenant`、管理端前端 |
| [connector.openapi.yaml](connector.openapi.yaml) | OpenAPI 3.1 | 连接器目录、实例、字段映射、同步任务、Webhook、死信 | `fl-mid-integration`、管理端前端 |
| [connector-webhook-event.schema.json](connector-webhook-event.schema.json) | JSON Schema 2020-12 | 对外 Webhook 事件信封与投递体 | 连接器运行时、第三方接收方 |
| [search.openapi.yaml](search.openapi.yaml) | OpenAPI 3.1 | 统一搜索、联想、聚合、重建索引任务 | `fl-mid-search`、工作台前端 |
| [todo-message.openapi.yaml](todo-message.openapi.yaml) | OpenAPI 3.1 | 统一待办聚合、状态流转、消息中心、内部投影写入 | `fl-biz-workbench`、各业务域、工作台前端 |
| [isolation-license.openapi.yaml](isolation-license.openapi.yaml) | OpenAPI 3.1 | L1/L2 路由与迁移、隔离等级变更、License 导入与状态 | `fl-mid-tenant`、运维控制台、安装器 |

## 2. 全局约定（与 `docs/architecture/README.md` §6 一致，不另立口径）

### 2.1 传输与响应体

- 仅 HTTPS；JSON 为 `application/json; charset=utf-8`，时间一律 UTC ISO-8601 带毫秒（`2026-12-20T08:30:00.000Z`），数据库 `TIMESTAMP`。
- 统一响应体固定四字段（与 [ApiResponse.java](../../../backend/platform/common/src/main/java/com/fenglin/cloud/common/api/ApiResponse.java) 一致）：

```json
{ "code": "OK", "message": "success", "requestId": "01J...", "data": {} }
```

- 失败时 `code` 为 6 位业务码（`FL` + 模块 2 位 + 类别 2 位 + 序号 2 位），`data` 为 `null`，`details` 可选放入 `data.details`（字段级错误数组）。HTTP 状态码与业务码分离。
- 分页统一 `page`（从 1 开始）、`size`（默认 20，上限 100）、`sort`（`field,asc|desc`），响应 `data.items` + `data.page{ page,size,total }`。

### 2.2 请求头

| Header | 必填 | 说明 |
| --- | --- | --- |
| `Authorization` | 是 | `Bearer <JWT>`，JWT 含 `tid`、`sub`、`cid`、`scope` |
| `X-FL-Tenant` | 服务间必填 | 由网关从 JWT 派生并覆盖，客户端伪造一律丢弃 |
| `X-FL-Request-Id` | 是 | 入口生成，全链路透传 |
| `X-FL-Trace-Id` | 是 | W3C TraceContext |
| `X-FL-App-Id` | 是 | `workbench` / `admin` / `ops` / 服务名 |
| `Idempotency-Key` | 写接口必填 | 长度 8~80，同 `tenant + scope + key` 幂等；重放返回首次结果并带 `X-FL-Idempotent-Replay: true` |

### 2.3 标识与命名

- 业务主键：`VARCHAR(40)`，ULID 风格（时间有序），与现有 `provisioning_id`、`install_id` 一致。
- 编码：`suite_code`、`connector_code`、`unit_code`、`permission_code` 均为小写蛇形/短横线，`^[a-z][a-z0-9_-]{2,31}$`。
- 事件 Topic：`fl.{域}.{聚合}.{事件}.v{主版本}`，连接器域为 `fl.integration.*`，搜索域为 `fl.search.*`，待办消息域沿用 `fl.workbench.*`。

### 2.4 错误码分配（本期新增，13~17 段此前未被占用）

| 模块段 | 归属 | 范围 | 示例 |
| --- | --- | --- | --- |
| 10 | 通用/IAM/鉴权 | 已有 | `FL100403` |
| 11 | 租户/套件安装/权益 | 已有（`FL1101xx`~`FL1107xx`） | `FL110602` |
| 12 | 计费/账单 | 已有（`FL1201xx`~`FL1207xx`） | `FL120201` |
| **13** | **套件工厂/市场** | `FL1301xx` | `FL130101` 清单非法 |
| **14** | **连接器/集成** | `FL1401xx` | `FL140101` 连接器配置非法 |
| **15** | **统一搜索** | `FL1501xx` | `FL150101` 查询语法非法 |
| **16** | **待办/消息** | `FL1601xx` | `FL160101` 待办状态冲突 |
| **17** | **隔离/迁移/License** | `FL1701xx` | `FL170101` 隔离等级不支持 |

> 类别位约定沿用现有语义：`00` 参数、`01` 资源状态/冲突、`02` 校验不通过、`03` 权限、`04` 依赖不可用、`05` 限额。详细码表见各文档「错误码」小节。

### 2.5 契约校验方式（CI 门禁）

1. OpenAPI：`npx @redocly/cli lint`（`operationId` 必填、`4xx/5xx` 必声明、`security` 必声明）。
2. JSON Schema：`npx ajv-cli validate -s <schema> -d <fixture>`，每个 Schema 至少 1 个正例、1 个反例 fixture。
3. 向后兼容：`oasdiff breaking` 检出破坏性变更即阻断合并；`required` 字段只增不减，枚举只增不删。
4. 契约与实现一致性：服务启动时加载契约做路由/字段自检（`springdoc` 生成物与契约 diff），差异进构建报告。
