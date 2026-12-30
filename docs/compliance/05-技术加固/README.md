# 技术加固包（可直接落地）

本目录是把差距评估中的技术类整改**落到可执行文件**的交付物，不改变业务语义。所有配置均以“私有化部署 + 公有云 SaaS 可裁剪”为原则编写。

## 1. 内容

| 目录/文件 | 用途 | 对应整改 |
| --- | --- | --- |
| `nginx/` | HTTPS、TLS 1.2/1.3、HSTS、CSP、安全头、登录限速、微应用同源化 | P0-07、P1-06 |
| `postgres/postgresql-audit.conf` | 数据库连接/DDL/慢语句审计、日志落盘、参数截断防泄露 | P0-06 |
| `postgres/postgres-logrotate.conf` | 日志 180 天保留与压缩 | P0-06 |
| `postgres/audit-immutability-check.sql` | 现场核查触发器、RLS、留存跨度、篡改拒绝 | P0-04 |
| `密钥与配置项清单.md` | 密钥来源、轮换、禁止项、国密现状 | P0-09 |
| `日志脱敏清单.md` | 字段级脱敏规则、各通道要求、验收命令 | P0-10 |
| `备份与恢复演练手册.md` | 备份策略、恢复步骤、RTO/RPO、记录模板 | P0-11 |
| `安全配置基线.md` | 网关/Nginx/PostgreSQL/JVM/容器五项基线，逐项标注等保控制点 | P0-07、P0-09、P1-05 |
| `审计留存与归档手册.md` | 哈希链、链校验、180 天留存、归档调度与故障处置 | P0-04、P0-06 |

配套代码与脚本（在仓库其他位置）：

| 文件 | 用途 |
| --- | --- |
| `backend/platform/audit/src/main/resources/db/postgresql/V101__audit_immutable.sql` | 审计表只追加（禁 UPDATE/DELETE/TRUNCATE） |
| `backend/platform/audit/src/main/resources/db/migration/V102__audit_hash_chain.sql` | 审计哈希链字段与索引（H2/PG 通用） |
| `backend/platform/audit/src/main/resources/db/postgresql/V103__audit_retention.sql` | 180 天留存与受控归档函数 |
| `backend/platform/audit/src/main/java/com/fenglin/cloud/audit/AuditChainVerifier.java` | 链校验与篡改检测 |
| `scripts/compliance/audit-archive.sh` | 审计归档（dry-run/批次/操作人留痕） |
| `scripts/compliance/audit-verify.sh` | 全链校验并输出测评证据 |
| `deploy/nginx/fenglin-tls.conf.template` | 私有化 TLS 入口模板（Compose/K8s 通用） |
| `infra/manifests/k8s/` | 网关/入口/Secret/NetworkPolicy/PostgreSQL 清单 |
| `backend/platform/audit/src/test/java/com/fenglin/cloud/audit/AuditImmutabilityMigrationTest.java` | 迁移契约测试 |
| `scripts/ops/backup/pg-backup.sh` | 备份（校验、加密、保留、异地） |
| `scripts/ops/backup/pg-restore.sh` | 恢复（预检、护栏、计时、校验） |
| `scripts/compliance/check-hardcoded-secrets.sh` | 硬编码密钥门禁 |

## 2. 推荐实施顺序

1. **先备份**：按手册跑一次全量 + 恢复演练，确保后续改动可回退。
2. **数据库日志**：应用 `postgresql-audit.conf` 与 logrotate，重启数据库，核对 `pg_settings`。
3. **审计只追加与哈希链**：部署新版本触发 Flyway `V101`/`V3`，执行 `audit-verify.sh` 校验全链；
   按 `审计留存与归档手册.md` 配置每日校验与归档。
4. **TLS 入口**：渲染 `deploy/nginx/fenglin-tls.conf.template`（或使用 `infra/manifests/k8s/`），先在预发验证 CSP 与微应用同源加载，再切生产。
5. **密钥清理**：按清单替换默认值，接入 KMS/Secret Manager；JWT 轮换使用 `FL_JWT_PREVIOUS_SECRETS` 双密钥过渡，
   跑 `check-hardcoded-secrets.sh --strict`。
6. **脱敏与导出**：上线统一脱敏组件与导出审批（需研发排期，见整改清单 P0-10）。

## 3. 验证矩阵

| 验证项 | 命令/方法 | 通过标准 |
| --- | --- | --- |
| TLS 协议 | `testssl.sh --protocols https://<host>` | TLS1.0/1.1 失败，1.2/1.3 成功 |
| 安全头 | `curl -sSI https://<host>/` | HSTS/CSP/X-Frame/nosniff/Referrer/Permissions 齐全 |
| 明文跳转 | `curl -sSI http://<host>/` | 301 到 https |
| 登录限速 | 连续 12 次登录请求 | 出现 429 |
| 数据库日志 | `select name,setting from pg_settings where name like 'log_%'` | 与基线一致 |
| 审计不可改 | `psql -f audit-immutability-check.sql` | UPDATE/DELETE 均被拒绝 |
| 审计留存 | `select min(occurred_at)` | 跨度 ≥180 天 |
| 备份 | `pg-backup.sh` + `sha256sum -c` | 全部 OK，无 `_FAILED` |
| 恢复 | `pg-restore.sh` | 表数量/行数/RLS/应用可用 |
| 密钥 | `check-hardcoded-secrets.sh --strict` | 无生产相关命中 |

## 4. 回滚

| 变更 | 回滚方式 |
| --- | --- |
| Nginx 模板 | 保留旧 `conf.d` 文件，`nginx -t` 失败即回滚；证书保留上一版 |
| PostgreSQL 参数 | 备份原 `conf.d`，恢复后 `systemctl reload postgresql` |
| Flyway `V101` | 触发器不影响读；如需撤销，`DROP TRIGGER` + `DROP FUNCTION`（需变更审批） |
| 备份脚本 | 纯新增文件，删除即可，不影响业务 |

## 5. 边界说明

- 本包**不包含** WAF、IDS/IPS、堡垒机、数据库审计产品的配置，这些需采购/云服务接入（P1-06）。
- 本包不改变前端业务代码；微应用同源化需调整 `VITE_*_APP_URL` 构建变量，属部署配置变更。
- 国密改造（SM2/SM3/SM4、TLCP）需单独立项，见 `密钥与配置项清单.md#5`。
