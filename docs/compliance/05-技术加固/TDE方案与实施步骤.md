# TDE（透明数据加密）方案与实施步骤

> 对应整改项：`CE-03`（数据存储未加密，P0 技术缺口之一）。
> 目标：数据库文件、备份、快照在存储介质上均为密文，且不改变应用 SQL。

## 1. 方案比较

| 方案 | 加密粒度 | 密钥管理 | 性能 | 适用 |
| --- | --- | --- | --- | --- |
| **存储层加密（云盘/块设备 LUKS）** | 卷级 | 云 KMS / LUKS 头 | 近零损耗 | 公有云 SaaS、私有化虚拟机推荐 |
| PostgreSQL `pg_tde` 扩展 | 表空间/表级 | 外部 KMS/密钥文件 | 5%–15% | 需要"库内 TDE"证据的私有化交付 |
| 应用层字段加密（`KmsProvider`） | 列级 | 平台 KMS | 取决于字段量 | 身份证/银行卡/工资等 L4 字段，已落地（MFA 种子、密钥托管） |

**结论**：本轮先落"存储层加密 + 应用层 L4 字段加密"双轨；`pg_tde` 作为私有化可选增强，
在客户要求"数据库管理员不可见明文"时启用（需评估扩展兼容性与升级路径）。

## 2. 最小可用版本（已实现）

1. **应用层 L4 字段加密已生效**：`KmsProvider`（AES-256-GCM + AAD）→ MFA 种子密文；
   审计锚定签名密钥同源托管；密钥轮换有审计（`KMS_KEY_ROTATE`）。
2. **存储层校验脚本**：`scripts/security/check-storage-encryption.sh`
   检查 `PGDATA` 所在块设备是否为 `dm-crypt/LUKS`，输出 PASS/FAIL 并写入证据包；
   未加密时脚本返回非 0，CI/上线检查直接阻断。
3. **PostgreSQL 侧基线**：`deploy/postgres/` 中开启 `ssl=on`（传输加密）与 `pgcrypto`
   （必要时对单列做 `pgp_sym_encrypt` 兜底），数据目录权限 `0700`、属主 `postgres`。

## 3. 实施步骤

### 3.1 公有云 SaaS（推荐）

1. 选用支持"云盘加密"的实例规格，创建实例时勾选 KMS 加密（存量盘通过快照→加密副本迁移）；
2. 备份/快照沿用同一 KMS CMK，开启"备份加密"；
3. 用 `scripts/security/check-storage-encryption.sh` 采集证据（云上通过元数据 API 判断加密状态）；
4. 每年轮换 CMK 并复核跨区域副本。

### 3.2 私有化（LUKS）

```bash
# 1) 新建加密卷（示例：/dev/vdb 专用于 PGDATA）
cryptsetup luksFormat --type luks2 /dev/vdb
cryptsetup open /dev/vdb pgcrypt
mkfs.ext4 /dev/mapper/pgcrypt

# 2) 挂载并迁库
mount /dev/mapper/pgcrypt /var/lib/postgresql
systemctl stop postgresql && rsync -a /var/lib/postgresql.old/ /var/lib/postgresql/
systemctl start postgresql

# 3) 密钥托管：LUKS 口令由 KMS/Vault 下发，禁止落盘；开机自动解锁用 Tang/Clevis 或手工输入
scripts/security/check-storage-encryption.sh
```

### 3.3 私有化（pg_tde，可选）

1. 安装 `pg_tde` 扩展并配置 `pg_tde.keyring`（文件/KMIP）；
2. `SELECT pg_tde_add_database_key_provider_file(...)` → `pg_tde_create_key_using_database_key_provider(...)`
   → `ALTER TABLE ... SET ACCESS METHOD ...`（按扩展版本文档执行）；
3. 迁移窗口内 `VACUUM FULL` 重写存量表，确保旧数据页被加密；
4. 备份仍走 `pg_basebackup` + 加密备份口令（`SEC-05`）。

## 4. 验证与证据

| 检查项 | 命令 | 期望 |
| --- | --- | --- |
| 数据盘加密 | `scripts/security/check-storage-encryption.sh` | `PASS: /var/lib/postgresql 位于 dm-crypt 设备` |
| 传输加密 | `psql -c "SHOW ssl"` | `on` |
| 字段加密 | `SELECT secret FROM mfa_credential LIMIT 1` | `kms:v1:` 前缀，非明文 |
| 备份加密 | `pg_dump -Fc | openssl enc -aes-256-cbc`（交付脚本） | 备份文件 `file` 显示 data，不可直接 restore |

证据归档：`docs/compliance/08-送测证据包/` 下对应条目（脚本输出 + `SHOW ssl` 截图）。
