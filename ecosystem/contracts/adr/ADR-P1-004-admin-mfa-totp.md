# ADR-P1-004：管理端 MFA 采用 TOTP，本地默认不阻塞

- 状态：已采纳（P1）
- 日期：2026-12-17
- 相关：安全、平台架构师、后端

## 背景

P0 管理端仅账密 + 角色校验，无二次认证与会话强度控制（README 缺口 #5）。等保三级要求管理员身份鉴别具备双因素能力，但本地开发与自动化测试不能被 MFA 阻塞。

## 决策

1. 自研 RFC 6238 TOTP（HMAC-SHA1 / 6 位 / 30 秒 / ±1 窗口），不引入第三方库，便于离线私有化与安全审计。
2. 流程：
   - 管理端（`client_id=fl-admin`）口令通过后，若已绑定则返回 `mfaRequired=true` 与短时挑战令牌（默认 300 秒，`scope=mfa`），不签发访问令牌。
   - 未绑定：`fl.mfa.required-for-admin=false`（默认）时正常登录并附带一枚挑战令牌用于绑定；`true` 时只返回 `mfaEnrollmentRequired=true`。
   - `/api/auth/mfa/enroll` 返回 Base32 密钥、`otpauth://` 绑定串与 8 个一次性恢复码；`/activate` 校验动态码后激活。
   - `/verify` 用挑战令牌 + 动态码/恢复码换取正式令牌；恢复码 BCrypt 存储、使用即失效。
3. 开关：`fl.mfa.enabled`（H2 本地默认 false，postgres profile 默认 true）；`fl.mfa.required-for-admin` 控制是否强制绑定。
4. 挑战令牌与访问令牌通过 `scope` 声明区分，互相不可混用；MFA 相关动作全部写审计（`MFA_ENROLL`、`MFA_ACTIVATE`、`MFA_VERIFY`、`MFA_RECOVERY_USED`、`MFA_DISABLE`）。

## 影响

- 优点：无外部依赖、可离线；默认关闭不影响本地主链与现有 11 个测试；恢复码提供丢失设备时的兜底。
- 风险：未实现 TOTP 重放窗口拦截（同一 30 秒内可重复使用）；未实现 MFA 尝试次数限流。列入 P2 待办。
- 恢复码以 BCrypt 摘要存储，数据库泄露不直接暴露可用码；剩余数量可通过 `/api/auth/mfa/status` 查看。

## 备选方案

- WebAuthn/Passkey：安全性更高，但需要前端与浏览器能力配合，P1 先落 TOTP。
- 短信/邮件 OTP：依赖外部通道，私有化交付成本高。

## 退出条件

接入企业 IdP（OIDC/SAML）后，MFA 由 IdP 统一承担；本地保留 TOTP 作为离线兜底。
