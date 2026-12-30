# scripts/ —— 生命周期脚本

脚本按《丰麟云创 SaaS 全生命周期标准化开发执行手册》的职责归位，**不再在根目录散落**。
所有脚本默认以仓库根为工作目录假设（脚本内部自行解析 `ROOT`），并要求可非交互执行（CI=true 场景）。

## 目录职责

| 目录 | 职责 | 主要脚本 |
| --- | --- | --- |
| `dev/` | 本地开发与联调 | `start-local.sh`（一键构建并启动后端 + 19 个前端产物）、`stop-local.sh`、`serve-spa.mjs`（本地静态服务与 `/micro` 转发） |
| `ci/` | 持续集成与冒烟 | `smoke-test.py`（主链冒烟，CI 与本地共用） |
| `db/` | 数据库运维 | `repair-flyway-history.sh`（Flyway 历史修正，幂等） |
| `ops/backup/` | 备份与恢复 | `pg-backup.sh`、`pg-restore.sh` |
| `security/` | 安全检查 | `check-storage-encryption.sh` |
| `perf/` | 性能压测 | `up.sh`、`down.sh`、`seed.py`、`event-stub.py`、`outbox-drain.sh`、`p49-*.sh` |
| `compliance/` | 合规取证与校验 | `audit-verify.sh`、`audit-archive.sh`、`collect-evidence.sh`、`check-hardcoded-secrets.sh` 等 |

## 常用命令

```bash
# 本地一键启动（含构建；--verify 追加冒烟）
scripts/dev/start-local.sh --verify

# 停止本地服务
scripts/dev/stop-local.sh

# 冒烟（需服务已启动）
python3 scripts/ci/smoke-test.py

# 备份 / 恢复
scripts/ops/backup/pg-backup.sh
scripts/ops/backup/pg-restore.sh

# 密钥硬编码扫描（CI 门禁同款）
scripts/compliance/check-hardcoded-secrets.sh --strict
```

## 约定

- 新增脚本必须放入上表对应目录，并在本 README 登记；一次性排查脚本不入库（放 `/tmp`）。
- 脚本内路径不得写死旧目录（`platform/`、`domains/`、`web/`），统一使用 `backend/`、`frontend/`、`infra/`。
- 密钥、口令一律由环境变量或 `.run/`（已 gitignore）注入，脚本内不得出现真实值。
- 需要人工确认的破坏性操作（恢复、清理）必须显式参数，禁止默认执行。
