# 审计 WORM 与日终锚定

> 对应整改项：`CE-13`（日志可被篡改/删除）、`CE-12`（留存期不满足 6 个月）。
> 实现：`backend/platform/audit` 的 `audit_anchor` 表 + `AuditAnchorService` + 只追加触发器。

## 1. 三层防篡改

| 层 | 机制 | 作用 |
| --- | --- | --- |
| 记录级 | `audit_event` 哈希链（`prev_hash` → `record_hash`，逐条串联） | 发现单条内容被改 |
| 存储级 | PostgreSQL 触发器禁止 `UPDATE/DELETE/TRUNCATE`（`V101`） | 阻断应用/运维账号改库 |
| 时间级 | 日终锚定：每个租户链尾哈希 + 签名写入 `audit_anchor`（只追加） | 发现"整段截断/链尾删除" |

锚定记录包含 `scope`（租户）、`from_seq/to_seq`、`last_hash`、`anchor_date`、`algorithm`、`signature`、`key_id`，
下一条锚定的 `from_seq = 上一条 to_seq + 1`，形成锚定链。

## 2. 签名算法

| 配置 | 说明 |
| --- | --- |
| `FL_AUDIT_SIGNATURE_ALGORITHM=HMAC-SHA256`（默认） | 密钥由 `KmsProvider` 托管，轮换后旧锚定仍可验签（keyId 落库） |
| `FL_AUDIT_SIGNATURE_ALGORITHM=HMAC-SM3` | 国密 HMAC-SM3，密钥同上 |
| `FL_AUDIT_SIGNATURE_ALGORITHM=SM2-SM3` | 非对称签名，私钥仅注入审计服务，公钥可外发验签 |

SM2 密钥生成：

```bash
# 生产由密码机/HSM 生成；本地可用 SmCrypto.generateKeyPair()（见单测）
FL_AUDIT_SM2_PRIVATE_KEY=<PKCS#8 Base64>
FL_AUDIT_SM2_PUBLIC_KEY=<X.509 Base64>
```

## 3. 校验接口

| 接口 | 权限点 | 说明 |
| --- | --- | --- |
| `GET /api/audit/chain/verify` | `audit.read` | 全链校验（平台三员可跨租户） |
| `GET /api/audit/chain/verify/range?scope=&fromSeq=&toSeq=` | `audit.read` | 按区间重算链，并与覆盖该区间的锚定比对 |
| `GET /api/audit/anchors` | `audit.anchor.read` | 锚定清单 |
| `GET /api/audit/anchor/verify` | `audit.anchor.read` | 逐条校验：链完整性、链尾哈希、签名、锚定链连续性 |
| `POST /api/audit/anchor/run?date=YYYY-MM-DD` | `audit.anchor.run` | 手工补采（定时任务见下） |

管理端通过 `/api/admin/console/audit/**` 访问（审计管理员入口，网关重写到 `/api/audit/**`）。

## 4. 定时任务与文件归档

```bash
FL_AUDIT_ANCHOR_SCHEDULED=true          # 默认每天 01:30（UTC 上一自然日）
FL_AUDIT_ANCHOR_CRON="0 30 1 * * *"
FL_AUDIT_ANCHOR_DIR=/var/lib/fl/audit-anchor   # 追加写 audit-anchor-<date>.jsonl
```

文件用于对象存储归档，数据库锚定是权威副本；文件写入失败只告警、不回滚数据库锚定。

## 5. 对象存储 WORM（合规保留）适配

以 S3 兼容（AWS S3 / 阿里云 OSS / 华为云 OBS / MinIO）为例：

1. 创建专用桶 `fl-audit-archive`，开启**版本控制**与**对象锁（Object Lock）**；
2. 保留模式 `COMPLIANCE`，保留期 ≥ 6 个月（建议 1 年），开启"禁止删除/覆盖"；
3. 使用**独立 IAM 角色**（仅 `PutObject`，无 `DeleteObject`/`PutBucketLifecycle`），与业务账号隔离；
4. 归档脚本：每日锚定后 `aws s3 cp --object-lock-mode COMPLIANCE --object-lock-retain-until-date ...`；
   校验：`aws s3api get-object-retention` 返回 `COMPLIANCE`；
5. 每季度抽样 `GET` 并重算签名，与数据库锚定比对（脚本见 `scripts/compliance/audit-anchor-verify.sh`）；
6. 留存到期前 30 天由合规岗审批续期，禁止提前删除（COMPLIANCE 模式下服务端也会拒绝）。

## 6. 验证用例

- `AuditAnchorTest#anchorVerifiesRangeAndStaysContinuous`：锚定 → 区间校验通过 → 幂等 → 新增事件后锚定连续；
- `AuditAnchorTest#contentTamperBreaksChainAndAnchor`：直接改 `audit_event.detail` → 链校验失败、锚定比对失败；
- `AuditAnchorTest#forgedAnchorSignatureIsDetected`：改锚定签名 → 链完整但签名校验失败；
- PostgreSQL 下触发器用例（`RlsPolicyMigrationTest`/手工 SQL）验证 `UPDATE audit_anchor` 被数据库拒绝。
