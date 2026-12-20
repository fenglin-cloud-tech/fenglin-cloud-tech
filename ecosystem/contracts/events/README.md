# 事件契约（Event Contracts）

本目录定义丰麟云枢跨服务事件的公共信封与业务负载契约，是后端服务、数据平台与开放 API 消费者之间的稳定接口。

## 1. 命名与版本

| 项 | 规则 | 示例 |
| --- | --- | --- |
| topic | `fl.<域>.<聚合>.<动作>`，小写点分 | `fl.expense.report.submitted` |
| eventType | 与 topic 同名，语义化过去式 | `fl.expense.report.submitted` |
| schemaVersion | 破坏性变更时 +1，旧版本至少保留一个大版本 | `1` |
| 文件名 | `<topic>.v<版本>.schema.json` | `fl.expense.report.submitted.v1.schema.json` |

兼容性规则：

- 只允许新增可选字段，不得删除、重命名或改变既有字段类型/含义；破坏性变更必须发布新版本 topic。
- 金额统一 `DECIMAL(20,4)`，JSON 中为字符串或数字（消费端按 decimal 解析，禁止用浮点累加）。
- 时间统一 ISO-8601 UTC（`2026-12-17T00:00:00Z`）。

## 2. 信封结构

所有事件统一包裹在 `event-envelope.schema.json` 定义的信封中，公共字段由平台填充：

```json
{
  "eventId": "evt_5f1c2a9b8d7e4c6a1b23",
  "eventType": "fl.expense.report.submitted",
  "schemaVersion": 1,
  "source": "fl-biz-expense",
  "tenantId": "tnt_demo",
  "actorId": "u_zhangsan",
  "actorName": "张三",
  "clientId": "fl-work",
  "requestId": "b4f17812-fc2a-4a50-a2ba-890080b1ad51",
  "occurredAt": "2026-12-17T02:03:04Z",
  "payload": { }
}
```

- `eventId` 为幂等键：消费端按 `(consumer, eventId)` 去重，重复投递不得产生副作用。
- 幂等落库实现要求：写 `consumed_event` 与投影表必须使用 `INSERT ... ON CONFLICT DO NOTHING`
  （或等价的数据库原子去重）；**禁止**捕获唯一键异常后继续在同一事务内执行语句——
  PostgreSQL 会将事务置为 aborted，后续读写全部失败（P3 缺陷 D2）。
- `tenantId` 为租户路由与 RLS 依据；平台级事件可为 `null`。
- `requestId` 串联网关、服务日志与审计。

## 3. 投递语义

| 环节 | 机制 |
| --- | --- |
| 生产 | 业务写入与 `outbox_event` 同库同事务提交（事务性 Outbox） |
| 投递 | 提交后内联尽力投递 + 定时轮询补偿；失败按指数退避重试 |
| 传输 | `logging`（本地内存/日志）或 `kafka`（幂等生产者，acks=all） |
| 消费 | 至少一次投递，消费端必须实现幂等（`consumed_event` 去重） |
| 死信 | 超过最大重试次数置为 `DEAD`，保留原负载供人工重放 |

## 4. 现有事件

| topic | 版本 | 生产者 | 说明 |
| --- | --- | --- | --- |
| `fl.audit.event` | v1 | IAM / 租户 / 费用域 | 审计事件，`payload` 与审计中心 `AuditEvent` 一致 |
| `fl.expense.report.submitted` | v1 | `fl-biz-expense` | 报销单提交领域事件 |
| `fl.grc.contract.created` | v1 | `fl-biz-grc` | 合同起草完成事件 |
| `fl.grc.contract.approved` | v1 | `fl-biz-grc` | 合同审批通过事件 |
| `fl.grc.contract.signed` | v1 | `fl-biz-grc` | 合同签署完成事件 |
| `fl.grc.contract.renewal.due` | v1 | `fl-biz-grc` | 合同即将到期/续签提醒事件 |
| `fl.grc.contract.terminated` | v1 | `fl-biz-grc` | 合同终止事件 |
| `fl.oac.announcement.published` | v1 | `fl-biz-oac` | 公告首次发布事件 |
| `fl.oac.meeting.created` | v1 | `fl-biz-oac` | 会议预约创建事件 |
| `fl.oac.task.assigned` | v1 | `fl-biz-oac` | 任务首次指派或改派事件 |
| `fl.fin.voucher.posted` | v1 | `fl-biz-fin` | 财务会计凭证记账事件 |
| `fl.fin.period.closed` | v1 | `fl-biz-fin` | 财务会计期间关账事件 |
| `fl.fin.ar.invoice.issued` | v1 | `fl-biz-fin` | 应收销售发票开具（含收入确认凭证） |
| `fl.fin.ar.receipt.registered` | v1 | `fl-biz-fin` | 应收收款登记（含收款凭证） |
| `fl.fin.ap.invoice.registered` | v1 | `fl-biz-fin` | 应付采购发票登记（含发票凭证） |
| `fl.fin.ap.payment.completed` | v1 | `fl-biz-fin` | 应付付款完成（含付款/预付款凭证） |
| `fl.scm.supplier.approved` | v1 | `fl-biz-scm` | 供应商准入审核通过 |
| `fl.scm.purchase.order.approved` | v1 | `fl-biz-scm` | 采购订单审批通过（含订单行与可选合同引用） |
| `fl.scm.goods.receipt` | v1 | `fl-biz-scm` | 采购收货/退货确认（库存已同事务变更） |
| `fl.scm.stock.low` | v1 | `fl-biz-scm` | 库存低于安全库存预警（按预警周期幂等） |

## 5. 变更流程

1. 修改本目录 schema 并发起评审（平台架构师 + 消费方）。
2. 破坏性变更新建 `<topic>.v2.schema.json`，生产端双写过渡。
3. 同步更新 README 的能力清单与 ADR。
