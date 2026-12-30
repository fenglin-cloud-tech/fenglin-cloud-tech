# security/ —— 安全基线与治理

## 定位

承载等保三级安全体系的**基线、清单与治理流程**：身份与访问、密钥与证书、数据分类分级、供应链与漏洞治理。

## 边界

- 安全能力的**代码实现**不在本目录：身份在 `backend/platform/iam`，权限在 `backend/platform/authz`，审计在 `backend/platform/audit`，字段加密在 `backend/platform/common`（`crypto`），租户隔离在 `backend/platform/rls` 与 `backend/platform/tenant`。
- 检查脚本在 `scripts/security/`、合规取证在 `scripts/compliance/`，评估报告在 `docs/compliance/`；本目录提供基线索引与治理流程，不重复实现。
- 严禁存放密钥、证书、口令与真实测试凭据。

## 规划目录

```
security/
├── baseline/        # 等保三级控制项 → 仓库落点映射（索引到 docs/compliance）
├── keys/            # 密钥与证书治理流程（生成、分发、轮换、吊销；不含私钥）
├── data/            # 数据分类分级与脱敏规则
└── supply-chain/    # 依赖许可证与漏洞治理（含国密实现许可证留存）
```

## 关键基线（摘要）

| 面 | 基线 |
| --- | --- |
| 身份 | 口令 BCrypt 存储、管理端强制 MFA（TOTP）、令牌 HS256 且密钥必须外部注入 |
| 授权 | RBAC 权限点进令牌 + 域内二次校验（`@RequirePermission`），最小权限授予 |
| 隔离 | 所有业务表带 `tenant_id`，PostgreSQL 启用 RLS 双保险（fail-closed） |
| 审计 | 关键动作写审计并走事务性 Outbox 可靠投递，应用侧不可篡改 |
| 传输 | 生产强制 TLS，入口统一由网关收敛 |
| 密钥 | 生产必须通过环境变量或密钥文件注入；缺失时服务 fail-fast，不允许内置默认值 |

## 当前状态

本分支仅建立目录与基线索引；控制项与证据的对应关系以 `docs/compliance/` 为准。
