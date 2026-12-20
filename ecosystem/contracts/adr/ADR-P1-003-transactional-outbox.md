# ADR-P1-003：审计与领域事件改为事务性 Outbox + 可插拔事件总线

- 状态：已采纳（P1）
- 日期：2026-12-17
- 相关：平台架构师、数据平台、后端

## 背景

P0 审计通过同步 HTTP 直投，失败只记日志；领域事件没有通道（README 缺口 #2）。审计不可丢、事件需要重放，且本地开发不能强依赖 Kafka。

## 决策

1. 新增 `fl-eventbus` 模块，提供：
   - `outbox_event`（本地事务写入，状态机 `PENDING → SENDING → SENT/DEAD`）与 `consumed_event`（消费幂等）。
   - `OutboxRelay`：提交后内联触发（`@TransactionalEventListener(AFTER_COMMIT)`，无事务时 `fallbackExecution`）保证实时性，定时轮询 + 指数退避补偿保证可靠性；`SENDING` 超时回收防止节点崩溃丢消息。
   - 传输适配器：`LoggingEventTransport`（本地内存 + 日志，默认）与 `KafkaEventTransport`（kafka-clients，`acks=all` + `enable.idempotence`）。
   - `IdempotentEventHandler`：按 `(consumer, eventId)` 去重，失败重试后抛出交由上层继续重试。
2. `AuditClient` 改为接口；`OutboxAuditClient` 把审计事件写入 `fl.audit.event` topic，由中继 HTTP 投递审计中心；审计端以事件 id 为主键幂等吸收重复投递。
3. 费用域提交报销单时，报销记录、审计事件、领域事件（`fl.expense.report.submitted`）在同一事务内落库。
4. 事件契约集中在 `ecosystem/contracts/events/`，含信封与业务 schema。

## 影响

- 优点：审计与业务原子提交，不再丢事件；Kafka 可替换、可关闭；消费端幂等有统一实现。
- 代价：每个写库服务多两张表与一个轮询线程；Outbox 表需要定期归档（P2 待办）。
- 约定：业务写入必须在事务内调用 `AuditClient.record` / `DomainEventPublisher.publish`，否则退化为“先写事件后写业务”，失去原子性。

## 备选方案

- Spring `@TransactionalEventListener` + 直接发 Kafka：事务提交前发消息仍可能丢，且无重放。
- Debezium CDC：运维成本高，P1 不引入。

## 退出条件

接入统一事件平台与 Schema Registry 后，Outbox 中继可替换为 CDC 或独立投递服务；事件 schema 由 Registry 托管。
