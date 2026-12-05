# 2.4 审计保留 / 归档 / 月分区退役 — 验证留证

## 结论

在真实 PostgreSQL（内嵌 PG，完整 Flyway 迁移含 `V1_0_74__audit_retention.sql`）与本地对象存储实现上，
以下链路全部跑通：

归档 → 链校验 → DETACH（重命名 `_retired`）→ 在线查询/链校验返回 `ARCHIVED` + 归档链头 →
legal hold 阻断 → 对象存储失败不 DETACH → 7 天后悔窗口恢复 → PURGED（同事务删链 + DROP）→ 恢复演练。

`AuditRetentionIntegrationTest`：**Tests run: 2, Failures: 0, Errors: 0, Skipped: 0**（27.55s）。

## 测试命令

```powershell
cd e:\fenglin-cloud-tech\backend
mvn -pl platform/fenglin-audit-service -am test "-Dtest=AuditRetentionIntegrationTest" `
  "-DfailIfNoTests=false" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## 关键验证点与结果

| 步骤 | 验证内容 | 结果 |
|---|---|---|
| 归档 | 两租户整月日志/链生成 `logs.csv.gz`、`chain.jsonl.gz`、`manifest.json`，写入后读回 SHA-256 校验 | 通过 |
| DETACH | 原月分区不存在，`hub_audit_log_yyyyMM_retired` 存在；状态 `RETIRED`，`archive_count=2` | 通过 |
| 在线链校验 | 租户查询返回 `status=ARCHIVED`、`valid=false`、归档链头；不返回 PASS；租户看不到 `archive_uri` | 通过 |
| 平台视角 | `includeArchiveDetails=true` 返回 `archive_uri` 等完整元数据 | 通过 |
| 在线列表 | `/api/hub/v1/admin/audits` 返回 `archived_months`，租户侧无 URI | 通过 |
| legal hold | 覆盖月份的 ACTIVE hold 使状态 `BLOCKED`，分区保持在线；解除后自动退役 | 通过 |
| 存储失败 | 模拟对象存储抛错后状态 `FAILED`，分区未 DETACH；恢复后重试成功 `RETIRED` | 通过 |
| 后悔窗口 | `RETIRED` 状态在窗口内恢复为 `RESTORED`，分区 ATTACH 回父表，后续任务不再自动退役 | 通过 |
| PURGED | 到期后同事务删除该月链记录并 DROP `_retired`；归档记录转 `PURGED`，查询仍返回 `ARCHIVED` | 通过 |
| 恢复演练 | 下载归档对象复算 SHA-256、复算链连续性、校验日志与链一一对应；记录 `restored_at` | 通过 |
| 策略约束 | 租户策略在线月数小于全局时被拒绝（“只能延长”） | 通过 |

## 存储模式说明

- `AuditArchiveStorageConfig` 先探测 MinIO 桶 Object Lock；已启用则以 `COMPLIANCE` 保留期写入，`worm_mode=S3_OBJECT_LOCK`。
- 未配置/未启用/Object Lock 探测失败时显式降级本地冷存储，`worm_mode=FILESYSTEM_DEV`，不伪装 WORM。
- 本次留证使用本地冷存储；样例对象见 `evidence/archive-sample/audit/`。

## 证据文件

- `evidence/com.fenglin.audit.AuditRetentionIntegrationTest.txt`：Surefire 测试报告。
- `evidence/mvn-test-retention.txt`：完整 Maven 测试输出。
- `evidence/archive-sample/audit/1001/202406/manifest.json`：归档 manifest 样例（含对象键、SHA-256、链头、WORM 模式）。
- `evidence/archive-sample/audit/1001/202406/logs.csv.gz`、`chain.jsonl.gz`：归档对象样例。
