# OPEN-06 二期 P2-1 MFA 前端验收记录

日期：2026-12-05
范围：登录页登录二步与强制绑定、恢复码一次性展示、账号安全页（状态/关闭/重生成恢复码）、IAM 用户管理重置 MFA，以及配套的 `GET /sso/mfa:status` 后端接口。

## 环境

- Windows + JDK 17（Spring Boot 3.2.12 fat jar）
- 内嵌真实 PostgreSQL 15（`EmbeddedPostgresSupport`，端口随机，本次 2380），Flyway 从空库应用全部 56 个迁移到 `v1.0.71`
- 真实进程：auth `18081`、iam `18082`、gateway `18080`、审计 stub `18087`、admin-ui vite `5173`
- 种子租户 `fenglin`；`admin`（平台运维，强制 MFA）、`mfa-target`（同租户普通用户，验收前通过 API 预置 MFA）
- 浏览器：真实 Chrome（headless=new）+ CDP 驱动，脚本 `work/mfa-e2e/e2e.mjs`

## 前端改动

| 文件 | 内容 |
|---|---|
| `frontend/packages/api-client/src/types.ts` | `LoginStartResult`、`MfaEnrollmentView`、`MfaStatusView`、`MfaRecoveryCodesView` |
| `frontend/packages/api-client/src/endpoints.ts` | `loginMfaAware`、`mfaStatus/mfaEnroll/mfaConfirm/mfaVerify/mfaDisable/mfaRegenerateRecoveryCodes`、`resetUserMfa` |
| `frontend/apps/admin-ui/src/views/LoginView.vue` | 登录页 `password/mfa/enroll` 三态、恢复码只显示一次的弹窗 |
| `frontend/apps/admin-ui/src/views/SecurityView.vue` | 账号安全页：状态、绑定、关闭 MFA、重新生成恢复码 |
| `frontend/apps/admin-ui/src/router/index.ts` | 新增 `/security` 路由 |
| `frontend/apps/admin-ui/src/layouts/AdminLayout.vue` | 用户下拉新增“账号安全”入口 |
| `frontend/apps/admin-ui/src/stores/auth.ts` | `loginMfaAware` / `completeMfaLogin` |
| `frontend/apps/admin-ui/src/views/IamView.vue` | `canResetMfa` 与“重置 MFA”操作 |
| `backend/.../auth/service/MfaService.java` | `status()` 与 `MfaStatus` |
| `backend/.../auth/web/SsoController.java` | `GET /api/hub/v1/sso/mfa:status` |

## 浏览器全流程结果

1. `admin` 口令登录 → HTTP 401 `0001005`，进入“绑定动态口令”页并显示一次性密钥。
2. 用页面密钥计算 TOTP → `确认绑定` 成功，弹出 10 个恢复码（仅显示一次），截图留证。
3. “我已保存，继续登录” → 自动重新登录进入二次验证；使用下一 TOTP 步长验证 → 进入 `/overview`。
4. `/security` 显示 `已启用`、`剩余恢复码：10 个`、`重新生成恢复码`、`关闭 MFA`。
5. 用户下拉“退出登录” → 回到登录页。
6. 口令登录 → 二次验证页切换“使用一次性恢复码” → 用首个恢复码登录成功；随后账号安全页剩余恢复码变为 `9 个`（单次消费生效）。
7. `/iam` 用户列表对 `mfa-target` 点击“重置 MFA”→ 确认弹窗 → 提示“已重置 mfa-target 的 MFA”，后端返回 `reset=true`（目标用户此前已预置 MFA）。

失败分支、挑战重放、5 次锁定、HIGH 审计 fail-closed、内部重置清密钥/吊销会话等由 `MfaIntegrationTest` 覆盖。

## 发现并修复的问题

`SecurityView.vue` 的关闭/重生成弹窗原使用 `v-model="actionDialog"`（初始值为空字符串），Element Plus 会把该非布尔值回写为 `true`，导致进入账号安全页时“旧恢复码将全部作废”弹窗自动打开。已改为受控写法：

```vue
:model-value="actionDialog !== ''"
@update:model-value="(open: boolean) => { if (!open) actionDialog = '' }"
```

修复后复测：页面 `dialogCount=0`，状态与剩余恢复码正常。

## 自动化验证

| 命令 | 结果 |
|---|---|
| `corepack pnpm --filter @fenglin/admin-ui typecheck`（`vue-tsc --noEmit`） | 通过 |
| `mvn ... -Dtest=MfaIntegrationTest test` | 4/4 通过 |
| `mvn ... -Dtest=IamFlowIntegrationTest test` | 17/17 通过 |

## 证据

截图与脚本保留在 `work/mfa-e2e/evidence/`（未纳入版本库）：

- `01-login.png`、`02-enroll.png`、`03-recovery-codes.png`
- `04-overview.png`、`05-security.png`、`05b-security-recheck.png`
- `06-after-logout.png`、`07-recovery-login.png`
- `08-iam-reset-confirm.png`、`09-iam-reset-done.png`
- `recovery-codes.txt`（仅本地，验证后建议删除）

## 已知环境限制

本次 E2E 未启动 tenant-service，管理台顶部出现“租户上下文加载失败：请求失败 (HTTP 500)”横幅；与 MFA 流程无关，不影响登录、账号安全与 IAM 重置验收。

## 回滚

- 前端：还原本次 commit；`/security` 路由与下拉入口一并移除。
- 后端：`GET /sso/mfa:status` 为只读接口，回滚无数据影响。
- 强制策略仍可通过 `FENGLIN_MFA_ENFORCED=false` 快速关闭。
