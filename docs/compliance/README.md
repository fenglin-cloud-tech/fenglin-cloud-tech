# 丰麟云枢 等保三级合规交付包

本目录为等保 2.0 第三级**测评前差距评估、整改与送测证据**的完整交付物，可直接提交测评机构，也可作为研发整改与运维落地的依据。

- 当前基线：`p4-compliance-final` = `5612695`（含 P4 五道发布门禁与全部安全整改）；本轮为送测准备收口
- 历史基线：`p3-evidence` = `df826e1`、`p2-complete` = `fd29ab3`（保留作对照）
- 交付分支：`p4-compliance-final`（本地分支，未 push）
- 评估依据：GB/T 22239-2019、GB/T 28448-2019、GB/T 25070-2019
- 评估版本：**V3.1**（2026-12-20，按实测证据重数控制项并清零证据包 FAIL）

## 1. 文件导航

| 文件 | 内容 | 主要读者 |
| --- | --- | --- |
| [`01-等保三级差距评估报告.md`](01-等保三级差距评估报告.md) | 范围与方法、十类逐项评估、12 项重点能力核实、文档偏差、送测可行性、取证方法 | 管理层、安全、测评机构 |
| [`02-控制项对照表.md`](02-控制项对照表.md) | 101 个控制点逐条：要求要点、状态、证据、差距、**归因**、优先级 | 安全、研发、测评机构 |
| [`02-控制项对照表.csv`](02-控制项对照表.csv) | 同上，UTF-8 BOM，可直接导入 Excel | 项目管理、整改跟踪 |
| [`03-整改清单.md`](03-整改清单.md) | P0 18 项 / P1 15 项 / P2 6 项：动作、模块、人日、验收；24 项缺失证据清单 | 研发、运维、管理层 |
| [`04-测评前T-30-T-14-T-7行动清单.md`](04-测评前T-30-T-14-T-7行动清单.md) | 倒排 30 天行动、Go/No-Go 门槛、现场支持、RACI、风险应对 | 项目经理、安全 |
| [`05-技术加固/`](05-技术加固/README.md) | Nginx TLS/安全头、PostgreSQL 审计与留存、备份恢复、密钥清单、日志脱敏、安全配置基线 | 运维、研发 |
| [`06-制度模板/`](06-制度模板/README.md) | **12 份**制度正文模板（4 份原有 + 8 份本轮补齐）与 1 份演练记录表单，标注签署/盖章要求 | 安全、HR、法务、管理层 |
| [`07-管理层一页结论.md`](07-管理层一页结论.md) | 能否送测、差距数量与工作量、三大风险、决策事项、**最早可约测评时间判断** | 管理层 |
| [`08-送测证据包/`](08-送测证据包/README.md) | **可重复采集的技术证据**（测试/冒烟/RLS/审计链/密钥扫描/TLS/迁移/MFA/隔离断点），每次运行一个带 SHA 的目录 | 测评机构、安全 |
| [`09-三员任命与职责分离.md`](09-三员任命与职责分离.md) | 系统管理员/安全管理员/审计管理员任命书模板 + 逐条对应代码实现 | 管理层、安全、测评机构 |
| [`10-制度台账与签署清单.md`](10-制度台账与签署清单.md) | 12 份制度状态（已就绪/待客户签署/待客户盖章）、责任人、截止日 | 安全、法务、项目经理 |
| [`11-送测材料索引.md`](11-送测材料索引.md) | 测评机构索要项 → 仓库内文件 / 客户侧提供 的索引表 | 项目经理、测评机构 |
| [`12-备份恢复演练记录.md`](12-备份恢复演练记录.md) | 真实演练记录：备份→校验→恢复→数据比对，RTO/RPO 实测，签字页 | 运维、测评机构 |
| [`13-送测准备度收口报告.md`](13-送测准备度收口报告.md) | **本轮收口结论**：证据包 0 FAIL 的取证过程、控制项重数、可约判断与最早预约日 | 管理层、安全、测评机构 |
| [`14-试点环境部署清单.md`](14-试点环境部署清单.md) | 试点环境按基线部署与验收清单（TLS/KMS/RLS/MFA/锚定/备份/性能复测） | 运维、客户交付 |
| [`15-身份类缺口闭环报告.md`](15-身份类缺口闭环报告.md) | **身份类缺口闭环**：CE-02/03/04/10 的实现、测试与运行时证据，20 项证据包重采与控制项重数 | 管理层、安全、测评机构 |
| `scripts/compliance/collect-evidence.sh` | 证据包采集脚本（本目录 08 的生成器） | 运维、安全 |

## 2. 按角色的阅读顺序

- **管理层**：`07` → `01` 第 2/6 章 → `11` 第 3 章（谁能推进什么）。
- **安全/合规**：`01` → `02` → `10` → `09` → `03` → `04`。
- **研发**：`02`（筛选“技术缺口”）→ `03` 的 P0/P1 工作包 → `05-技术加固/日志脱敏清单.md`。
- **运维**：`05-技术加固/README.md` → `05-技术加固/nginx/README.md` → `05-技术加固/postgres/` → `12` → `08`。
- **测评机构**：`11`（材料索引）→ `01` 第 1/2/6/7 章 → `02` → `08` 证据包。

## 3. 核心结论（`p4-identity-final` 复核，V3.2）

| 指标 | 结果 |
| --- | --- |
| 控制点 | 101 |
| 已实现 / 部分实现 / 未实现 / 依赖客户侧 | **15 / 38 / 36 / 12** |
| 未闭环归因 | 技术缺口 **38**、缺证据 **33**、客户侧 **15** |
| P0 缺口 | **27**（V3.1 为 31） |
| 技术证据 | `08-送测证据包/20261219T210435Z-7219388`：**20 项 0 FAIL / 0 SKIP**（含 CE-03/04/10 三项身份类实录） |
| 送测结论 | **可约**（最早 2026-12-22 提交预约）；技术侧已不阻塞进场，剩余硬阻塞为全员双因子（CE-05）、TDE/国密（CE-23/MM-09）、制度签发与备案；详见 `07`/`13`/`15` |

**最扎实的能力**：多租户 RLS（386 张含 `tenant_id` 表中 385 张启用，99.7%）、平台三员分设与三层互斥、财务三权分离、账号生命周期与令牌即时吊销、服务间令牌 + nonce、KMS 抽象与密钥轮换审计、审计哈希链 + 日终签名锚定 + WORM 归档、入口 TLS 与安全头、**口令策略（复杂度/历史/90 天）与登录失败锁定、仓库零明文口令**。

**剩余最大缺口**：全员双因子与动态码防重放（CE-05）、存储层 TDE（CE-23）、WAF/IDS（AB-03/CE-18/CE-19）、集中告警（MC-05）、国密密码产品（MM-09）、制度签发与定级备案（客户侧）。

## 4. 本轮（P4：`p4-gaps`，基线 `df826e1`）

| 类型 | 文件 | 说明 |
| --- | --- | --- |
| 功能 | `backend/platform/iam` 三员控制台 | `SYSTEM_ADMIN`/`SECURITY_ADMIN`/`SECURITY_AUDITOR` 与 `PLATFORM_ADMIN` 解耦；用户与授权、密钥与策略、审计查询三个独立入口；互斥权限组 + 登录/接口双层校验 |
| 功能 | `backend/platform/iam` 账号生命周期 | 一次性激活令牌（库内仅存摘要，24h）、首次改密、`token_version` 停用即时生效；网关 `TokenRevocationFilter` |
| 功能 | `backend/platform/common` 服务间认证 | `ServiceTokenService`（HMAC-SHA256 + nonce 防重放）、`ServiceAuthFilter`（fail-closed）、出站拦截器 |
| 功能 | `backend/platform/common` 密钥与国密 | `KmsProvider`/`LocalKmsProvider`（文件/环境变量，预留云 KMS/HSM）、轮换审计、SM3/SM2（BC 1.78） |
| 功能 | `backend/platform/audit` 锚定 | `audit_anchor`（只追加）+ 日终签名 + 区间/锚定校验 + `audit_event.hash_algo`（可选 SM3） |
| 功能 | `backend/platform/eventbus` | Kafka `SASL_SSL`/truststore 配置基线（`KafkaSecurityConfig`） |
| 功能 | `backend/domains/pay|expense|bi` | 变更类操作审计埋点与断言测试 |
| 治理 | `V36→V102`、`V4→V103`、`V6→V103` | 迁移号段重编号 + 存量库修复脚本 + [数据库迁移版本规范](../architecture/07-数据库迁移版本规范.md) |
| 文档 | `05-技术加固/服务间认证与Kafka传输安全.md`、`TDE方案与实施步骤.md`、`审计WORM与锚定.md` | 取舍说明、国密依赖许可、TDE 步骤、对象存储 WORM 适配 |
| 状态 | `02-控制项对照表.csv` | CE-09/CE-11/CE-31 按实测证据升为“已实现”（技术缺口 45 → 42）；md 改为与 CSV 同源生成 |
| 前端 | `frontend/admin` | 三个控制台路由与页面、登录 MFA/首次改密流程 |
| 证据 | [`08-送测证据包/20261219T201024Z-5612695`](08-送测证据包/README.md) | PG 环境 **17 项 0 FAIL / 0 SKIP**：646 用例、392 冒烟、三员 40 项实录、MFA 实录、服务间认证、KMS/国密、锚定 + 区间比对 + 归档 |
| 脚本 | `scripts/compliance/collect-evidence.sh` | 第 14 项新增签名/区间比对/归档三项判定；新增逐项 `00-证据项清单.csv`（命令/时间/环境/SHA） |

> 本轮未降低既有安全强度：RLS 策略仅新增平台操作者跨租户读取策略（`app.platform_admin=true` 才生效），
> 三员角色仍逐项受权限点约束；未放宽任何租户隔离。

### 4.1 历史版本（P50 / V2.0）

| 类型 | 文件 | 说明 |
| --- | --- | --- |
| 脚本 | `scripts/compliance/collect-evidence.sh` | 一次运行产出带日期/环境/版本 SHA 的证据目录，17 类技术证据（含三员实录、服务间认证、KMS/国密、审计锚定）+ 摘要 + SHA256SUMS |
| 记录 | [`12-备份恢复演练记录.md`](12-备份恢复演练记录.md) | 全量备份 → 校验 → 恢复 → 行数比对，RTO/RPO 实测 |
| 模板 | [`09-三员任命与职责分离.md`](09-三员任命与职责分离.md) | 三员任命书 + 职责分离矩阵 + 代码对应关系 |
| 台账 | [`10-制度台账与签署清单.md`](10-制度台账与签署清单.md) | 12 份制度状态与责任人/截止日 |
| 索引 | [`11-送测材料索引.md`](11-送测材料索引.md) | 送测索要项 → 仓库文件 / 客户侧提供 |
| 修复 | `backend/platform/iam/.../AuthService.java` | MFA 挑战通过后补写 `TenantContext.setActor`，修复 PostgreSQL + RLS 下平台管理员被误判无权限 |
| 修复 | `scripts/ops/backup/pg-backup.sh` | manifest 查询补 `-d postgres`；加锁前 `mkdir -p` |

### 4.2 历史版本（V1.0，`fd29ab3`）

V1.0 的计数为 4 / 33 / 52 / 12，已随 `p3-security` 安全底座与 P50 收口失效。历史结论仍可在 git 历史（`p2-complete` 标签）中查阅，本目录只保留一套现行口径。

### 4.3 本轮（P4：`p4-identity-final`，基线 `81ae780`）

| 类型 | 文件 | 说明 |
| --- | --- | --- |
| 迁移 | `backend/platform/iam/.../V106__identity_hardening.sql` | 新增 `failed_login_count`/`locked_until`/`last_failed_login_at` 与 `iam_password_history`；内置种子摘要替换为不可用占位串 |
| 功能 | `AuthService` / `IamRepository` / `IdentityProperties` | 5 次失败锁定 15 分钟（可配置）、锁定窗口内统一 401 防枚举、到期自动解锁、锁定/解锁审计；口令历史最近 5 次不可复用、90 天到期强制改密、改密自增 `token_version`；MFA 先于改密 |
| 功能 | `SeedCredentialBootstrap`（新增） | 种子账号默认不可登录，仅由 `FL_SEED_CREDENTIALS` 注入且必须过口令策略；未注入即告警并保持不可用 |
| 管理端 | `POST /api/admin/console/users/{id}/unlock` | 手工解锁（`admin.user.write`）并写审计 `ADMIN_CONSOLE_USER_UNLOCK` |
| 基线 | [`05-技术加固/安全配置基线.md`](05-技术加固/安全配置基线.md) §7 | 身份认证与口令参数基线（默认值 + 环境变量 + 交付要求） |
| 证据 | [`08-送测证据包/20261219T210435Z-7219388`](08-送测证据包/README.md) | **20 项 0 FAIL / 0 SKIP**：652 用例、392 冒烟、MFA、三员 43 项、**15 登录失败锁定**、**16 口令历史与到期改密**、**17 演示凭据清零** |
| 报告 | [`15-身份类缺口闭环报告.md`](15-身份类缺口闭环报告.md) | 行为、测试、证据、未闭环项与复现步骤 |

> 本轮未削弱既有控制：锁定与历史校验叠加在 BCrypt、MFA、`token_version` 之上；旧会话失效与强制改密只增不减；
> 演示账号从“共享弱口令”改为“默认不可登录 + 部署侧注入”，属收紧。

## 5. 复算与验证

```bash
# 1) RLS 覆盖率（业务域静态口径）
python3 - <<'PY'
import re,glob
tables=set(); rls=set()
for f in glob.glob('backend/domains/*/src/main/resources/db/migration/*.sql'):
    s=open(f).read()
    for m in re.finditer(r'CREATE TABLE\s+(?:IF NOT EXISTS\s+)?([a-zA-Z0-9_]+)\s*\((.*?)\n\);',s,re.S|re.I):
        if 'tenant_id' in [c.lower() for c in re.findall(r'^\s*([a-zA-Z0-9_]+)\s+',m.group(2),re.M)]:
            tables.add(m.group(1).lower())
for f in glob.glob('backend/domains/*/src/main/resources/db/postgresql/*.sql'):
    rls|={m.group(1).lower() for m in re.finditer(r'ALTER TABLE\s+([a-zA-Z0-9_]+)\s+ENABLE ROW LEVEL SECURITY',open(f).read(),re.I)}
print(len(tables), len(tables&rls), len(tables-rls))
PY

# 2) 硬编码密钥
./scripts/compliance/check-hardcoded-secrets.sh --strict

# 3) 审计不可篡改（需已部署 V101）
psql -d fl_audit -f docs/compliance/05-技术加固/postgres/audit-immutability-check.sql

# 4) 一次采集全部送测证据（H2 或 PostgreSQL 环境）
./scripts/compliance/collect-evidence.sh --env-label PostgreSQL17 --mfa --three-admin-log /tmp/three-admins.log
```

## 6. 维护约定

1. **状态以代码为准**：文档中的“已实现”必须在当前分支可定位；代码变更后同步更新 `02` 与 `01`。
2. **证据以脚本为准**：技术证据只认 `collect-evidence.sh` 产出的目录，不接受手工截图替代；每次安全相关变更后重跑一次。
3. **归因必须唯一**：每项未闭环控制点只能归入技术缺口/缺证据/客户侧之一，便于分派责任；不得用“客户侧”掩盖技术缺口。
4. **禁止夸大**：未实现的能力不得写入制度或对外材料；设计文档与实现不一致处，以 `01` 第 5 章偏差清单为准。
5. **版本**：本包 V3.0（基线 `df826e1`，分支 `p4-gaps`）；P4 已完成三员、账号生命周期、服务间认证、KMS、审计锚定、审计覆盖、迁移治理；剩余 TDE/WORM 部署取证与制度签发后发布 V3.1 送测版。
