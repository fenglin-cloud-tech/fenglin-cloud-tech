# OPEN-06 二期 P2-1 MFA 验证记录

日期：2026-12-04  
范围：TOTP 绑定/确认、登录二步挑战、10 个单次恢复码、关闭 MFA、`amr/mfa_at`、HIGH 审计 fail-closed、管理员重置 MFA。

## 环境

- Windows + Java 17（Maven 实际使用 JDK 17）
- 内嵌真实 PostgreSQL 15（`fenglin-common-test` 的 `EmbeddedPostgresSupport`）
- Spring Boot 3.2.12 以随机端口启动真实 Tomcat，通过 HTTP 调用接口
- 数据库以 `fl_app` 角色执行，RLS 生效；Flyway 从空库应用全部迁移

## 迁移版本核对

- 仓库 `db/migration` 最高版本为 `V1_0_70`，本期新增 `V1_0_71__create_mfa_tables.sql`，编号不冲突。
- 本地 dev PostgreSQL（`localhost:5432/fenglin_hub`）当前未运行，Docker Desktop Linux engine 不稳定，无法直接查询 dev 库 `flyway_schema_history`；改为在真实 PostgreSQL 15 空库上执行完整 Flyway 迁移验证：56 个迁移全部成功，最终版本 `v1.0.71`。

## 验证命令与结果

```powershell
cd backend
mvn -q -pl platform/fenglin-hub-migrations -am -Dtest=HubMigrationTest "-Dsurefire.failIfNoSpecifiedTests=false" test
mvn -q -pl platform/fenglin-auth-service -am test
mvn -q -pl platform/fenglin-iam-service -am test
mvn -q -pl platform/fenglin-gateway -am test
```

结果：

| 测试集 | 结果 |
|---|---|
| `HubMigrationTest` | 通过；56 个迁移全部成功，含 `V1_0_71`，新表启用 RLS |
| `MfaIntegrationTest` | 4/4 通过 |
| `AuthFlowIntegrationTest` | 12/12 通过 |
| `ConcurrentRefreshIntegrationTest` | 1/1 通过 |
| `TokenJanitorIntegrationTest` | 2/2 通过 |
| `JwtKeyRotationTest` / `CrossTenantPermissionPolicyTest` | 通过 |
| `IamFlowIntegrationTest` | 通过（含 `tenant:iam:user:mfa:reset` 权限与审计断言） |
| `GatewayApplicationTest` | 通过 |

## 最小闭环覆盖

1. 平台运维未绑定 MFA 登录 → HTTP 401 `0001005`，返回 `mfa_token` 与 `enrollment_required=true`。
2. 使用绑定令牌调用 `/sso/mfa/totp:enroll` → 返回一次性 TOTP 密钥与 `otpauth://` URI；库中只存 AES-256-GCM 密文。
3. `/sso/mfa/totp:confirm` 校验 6 位码 → `hub_user.mfa_enabled=1`，写入 `mfa_confirmed_at`，生成 10 个恢复码（仅存 HMAC-SHA-256 哈希）。
4. 再次登录 → HTTP 401 `0001003` + `mfa_token`；`/sso/mfa:verify` 通过 TOTP 后签发令牌，access/refresh/id 均带 `amr=["pwd","totp"]` 和 `mfa_at`，id_token 带 `acr="mfa"`。
5. 同一挑战重复验证 → 401 `0001003`，挑战单次消费。
6. 恢复码登录 → 成功；同一恢复码再次使用 → 401 `0001006`；HIGH 审计记录 `MFA_RECOVERY_USED`。
7. 连续 5 次错误验证码 → 423 `0001007`，账号 `mfa_fail_count>=5`、`mfa_locked_until` 非空，重新登录仍被锁定。
8. HIGH 审计不可用时确认绑定 → HTTP 5xx，`mfa_enabled` 与 `mfa_confirmed_at` 均回滚，未产生恢复码。
9. `/internal/v1/auth/users/{id}/mfa:reset` → 清除密钥/恢复码、递增 token_version、吊销会话；IAM 侧权限缺失返回 403。
10. 普通租户用户未绑定且不在强制范围 → 登录路径保持原行为（口令登录直接返回令牌）。

## 回滚

- 代码回滚：还原本次 commit。
- 配置回滚：`FENGLIN_MFA_ENFORCED=false` 关闭强制范围（仍允许已绑定用户走 MFA）。
- 表结构回滚：见 `V1_0_71__create_mfa_tables.sql` 文件头注释。
