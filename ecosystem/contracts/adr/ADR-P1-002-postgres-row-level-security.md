# ADR-P1-002：PostgreSQL 行级安全（RLS）作为租户隔离第二道防线

- 状态：已采纳（P1）
- 日期：2026-12-17
- 相关：平台架构师、安全、后端

## 背景

P0 仅有应用层 `WHERE tenant_id = ?` 过滤（README 缺口 #1）。任何漏写条件的 SQL 都会造成跨租户越权，等保三级要求数据隔离具备可验证的技术兜底。

## 决策

1. 对租户数据表启用 RLS 并强制 `FORCE ROW LEVEL SECURITY`（表所有者同样受策略约束）。
2. 新增 `fl-rls` 模块：`TenantRlsDataSource` 在每次从连接池取连接时执行
   `set_config('app.tenant_id' | 'app.user_id' | 'app.platform_admin', ?, false)`。
   - 值来自 `TenantContext`（网关注入的受信头恢复）。
   - 无租户上下文时写入空串，策略匹配不到任何行（fail-closed）。
   - 会话变量写入失败直接抛错并关闭连接，不允许降级执行。
3. 策略覆盖：`expense_report`、`audit_event`、`tenant`、`tenant_membership`。
   - 平台管理员未选租户（`app.platform_admin=true` 且 `app.tenant_id=''`）可跨租户读取审计与租户清单。
   - 登录前无租户上下文，`tenant_membership` 仅允许 `user_id = app.user_id`，因此登录流程在口令校验通过后调用 `TenantContext.setActor` 补写操作人。
4. RLS 仅随 `postgres` profile 开启（`fl.tenancy.rls.enabled=true`）；H2 本地测试保持关闭，用迁移契约测试 + 应用层隔离测试覆盖。

## 影响

- 优点：即使业务 SQL 漏写租户条件，数据库层仍拒绝跨租户读写；策略可审计、可随迁移版本演进。
- 代价：每条连接多一次 `set_config`（毫秒级以内，连接池摊薄）；`@Transactional` 方法内若中途改变租户上下文，已绑定连接不会刷新变量（约定：事务内不切换租户）。
- 未纳入 RLS：`app_user`、`role_permission`（全局身份/权限配置，无 tenant_id）、`outbox_event`、`consumed_event`（基础设施表，由中继在系统上下文读写）——已在 README 待办登记。

## 退出条件

引入 L1 Schema 隔离或 L2 独立实例后，RLS 从主隔离手段降级为 L0 池化模式的专属兜底，并按隔离等级裁剪策略。
