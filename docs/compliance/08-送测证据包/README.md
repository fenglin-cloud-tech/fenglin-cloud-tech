# 08 · 送测证据包

本目录存放**可重复采集、可追溯**的技术证据。每次运行 `scripts/compliance/collect-evidence.sh` 生成一个独立子目录：

``` 
08-送测证据包/
├─ README.md                      ← 本文件（采集口径与边界说明）
└─ <UTC时间戳>-<提交SHA7>/         ← 每次运行的证据目录
   ├─ 00-证据包摘要.md             运行环境、版本、各项 PASS/FAIL/SKIP、逐项命令与 SHA
   ├─ 00-证据项清单.csv            逐项：状态/文件 SHA256/采集时间/环境/代码 SHA/复现命令（可直接导入 Excel）
   ├─ 01-环境与版本.txt            主机/OS/JDK/Maven/Node/psql/DB 版本、分支与 SHA、未提交改动
   ├─ 02-全量测试摘要.md           273 个测试类、652 用例的模块级汇总
   ├─ 02-测试明细.csv              逐测试类明细
   ├─ 03-冒烟结果.txt              PostgreSQL 392 项冒烟输出
   ├─ 04-RLS策略清单.csv           模块/迁移文件/表/策略名/命令/谓词
   ├─ 04-RLS统计.txt               含 tenant_id 表数、启用 RLS 数、覆盖率、缺口表
   ├─ 04-RLS运行时校验.txt         各库 pg_policies 数量与启用/强制 RLS 表数
   ├─ 05-审计链校验.txt            /api/audit/chain/verify 输出（按作用域的条数与结论）
   ├─ 05-审计条数与不可篡改.txt    审计条数、链序号连续性、触发器、UPDATE/DELETE/TRUNCATE 被拒、归档边界
   ├─ 06-密钥扫描.txt              check-hardcoded-secrets.sh --strict 结果
   ├─ 07-TLS与安全头配置校验.md    16 项配置静态校验（TLS1.2/1.3、AEAD、HSTS、CSP、管理端证书等）
   ├─ 08-迁移版本清单.csv          195 个迁移的模块/目录/版本/描述
   ├─ 08-迁移版本汇总.txt          各模块版本序列与重复号检查
   ├─ 08-Flyway应用记录.txt        各库 flyway_schema_history
   ├─ 09-MFA绑定与挑战实录.txt     登录→绑定→激活→挑战→重放的接口实录（种子掩码）
   ├─ 10-三权分离与租户隔离断点.md 受信头伪造、跨租户隔离、财务三权分离断点
   ├─ 11-三员与职责分离实录.txt    三员 PG+RLS 端到端 40 项（首次改密→MFA→分离入口→越权 403→KMS 轮换→锚定校验）
   ├─ 12-服务间认证实测.txt        无令牌/重放 401、有效服务令牌 200 的接口实测
   ├─ 13-密钥与国密.txt            KmsProvider 实现、密钥库权限、BouncyCastle 许可、SM 配置
   ├─ 14-审计WORM与锚定.txt        锚定表只追加、篡改被拒、签名算法/密钥 ID、区间比对、JSONL 归档 SHA256
   ├─ 15-登录失败锁定实录.txt      CE-04：5 次失败锁定、锁定窗口内正确口令 401、自动解锁、锁定/解锁审计条数
   ├─ 16-口令历史与到期改密实录.txt CE-03：最近 5 次不可复用（400）、90 天到期强制改密、token_version 递增
   ├─ 17-演示凭据清理核查.txt      CE-10：仓库明文扫描 0 命中、库内种子状态、历史口令登录 401、--strict 门禁
   └─ 99-SHA256SUMS.txt            本目录全部文件的校验和（递归）
```

## 1. 如何采集

```bash
# H2 环境（先启动服务并跑冒烟）
scripts/dev/start-local.sh --no-build
python3 scripts/ci/smoke-test.py > /tmp/smoke-h2.log 2>&1
./scripts/compliance/collect-evidence.sh --env-label H2 --smoke-log /tmp/smoke-h2.log --skip-smoke

# PostgreSQL 环境（17 个库，需 FL_DB_* 与 FL_RLS_ENABLED=true）
export PGHOST=127.0.0.1 PGPORT=5432 PGUSER=fenglin PGPASSWORD='***'
export FL_SERVICE_AUTH_SECRET='***' FL_SERVICE_AUTH_ENABLED=true
export FL_MFA_ENABLED=true FL_MFA_REQUIRED_FOR_ADMIN=true
export FL_KMS_KEY_FILE=/path/to/kms.properties            # 权限必须 600
export FL_AUDIT_ANCHOR_DIR=/path/to/anchor                # 归档目录（WORM/对象锁挂载点）
export FL_AUDIT_ANCHOR_SCHEDULED=true                      # 日终锚定调度
SPRING_PROFILES_ACTIVE=postgres FL_RLS_ENABLED=true scripts/dev/start-local.sh --no-build
FL_HCM_HEALTH_URL=http://127.0.0.1:8187 python3 scripts/ci/smoke-test.py > /tmp/smoke-pg.log 2>&1
FL_DB_HOST=127.0.0.1 python3 scripts/compliance/verify-three-admins.py > /tmp/three-admins.log 2>&1
# 第 14 项要求锚定表非空：先由三员实录或管理端触发一次锚定（/api/admin/console/audit/anchor/run）
FL_MFA_USER=<管理账号> FL_MFA_PASSWORD='***' \
  ./scripts/compliance/collect-evidence.sh --env-label PostgreSQL17 --smoke-log /tmp/smoke-pg.log \
    --skip-smoke --mfa --three-admin-log /tmp/three-admins.log
# 采集器默认先重置该测试账号的 MFA 绑定（使“未绑定→绑定→激活→挑战”可重复），FL_MFA_RESET=0 可关闭。

# 只采静态证据（无服务/无库，可在 CI 跑）
./scripts/compliance/collect-evidence.sh --no-live
```

退出码：`0` = 无 FAIL（允许 SKIP）；`1` = 存在 FAIL，送测前必须清零。
**第 14 项（审计 WORM 与锚定）的 PASS 判定为四条同时满足**：锚定表非空、UPDATE/DELETE/TRUNCATE 被“只允许追加”拒绝、
`/api/audit/anchor/verify` 区间比对全部 `anchorMatched=true`、存在 JSONL 归档并给出 SHA256。缺一即 FAIL，不允许用文档代替。

## 2. 本目录已收录的运行

| 目录 | 环境 | 内容概要 |
| --- | --- | --- |
| `20261219T060639Z-c47cafc` | H2（本地，JDK 21 / Temurin 21.0.13） | 605 用例全绿（02）、391/391 冒烟（03）、RLS 静态清单（04）、审计链校验（05）、密钥扫描 0 命中（06）、TLS 与安全头 16 项（07）、迁移清单（08）、隔离断点（10） |
| `20261219T061645Z-c47cafc` | PostgreSQL 17.12（非超级用户 `fenglin`，`FL_RLS_ENABLED=true`） | 上述全部 + RLS 运行时（04）、审计条数与不可篡改实测（05）、Flyway 应用记录（08）、MFA 实录（09）、**备份恢复演练（11）**；13 项全部 PASS |
| `20261219T082612Z-3ad3140` | PostgreSQL 17.12（`FL_RLS_ENABLED=true`、MFA 强制、服务间认证开启、KMS 文件密钥库、审计锚定调度） | 17 项全部 PASS：635 用例、391 项冒烟、RLS 99.7%、审计链与只追加、密钥扫描 0 命中、TLS 16 项、190 个迁移、**三员 PG+RLS 实录（40 项，11）**、**服务间认证 401/200（12）**、**密钥与国密（13）**、**WORM 锚定与篡改拒绝（14）** |
| `20261219T193831Z-549d97a` | sandbox（压测栈，未启用 WORM 锚定） | 14 PASS / 2 SKIP / **1 FAIL**（锚定表 0 行，篡改测试空跑）；已作废并删除，仅在本表留痕说明“为什么必须启用锚定” |
| `20261219T201024Z-5612695` | **PostgreSQL 17.12（生产锚定配置）**：`FL_RLS_ENABLED=true`、`FL_MFA_ENABLED=true`、`FL_MFA_REQUIRED_FOR_ADMIN=true`、`FL_SERVICE_AUTH_ENABLED=true`、`FL_KMS_KEY_FILE`（600）、`FL_AUDIT_ANCHOR_SCHEDULED=true` + `FL_AUDIT_ANCHOR_DIR` | **17 项 0 FAIL / 0 SKIP**：646 用例、392 冒烟、RLS 385/386、审计链、审计只追加、密钥扫描、TLS 16 项、195 迁移、**MFA 实录（12）**、**三员 40 项（14）**、服务间 401/200、KMS/国密、**锚定 3 条 + 只追加 + 区间比对 + 归档 SHA256（16）** |
| `20261219T210435Z-7219388` | **PostgreSQL 17.12 + 身份类闭环**：在上一行配置基础上新增 `fl.identity.*` 参数与 `FL_SEED_CREDENTIALS` 注入（口令不入仓库） | **20 项 0 FAIL / 0 SKIP**：652 用例、392 冒烟、RLS 385/386、审计链/只追加、密钥扫描、TLS、196 迁移、MFA、三员 43 项、服务间、KMS、锚定、**登录失败锁定（15）**、**口令历史与到期改密（16）**、**演示凭据清零（17）** |

最新一次 `20261219T210435Z-7219388` 是身份类缺口闭环后的重采结果：20 项 0 FAIL / 0 SKIP，
新增 `15/16/17` 三项身份类实录，并生成 `00-证据项清单.csv`（逐项状态、文件 SHA256、采集时间、环境、代码 SHA、复现命令）。
上一轮压测栈 14 PASS/2 SKIP/1 FAIL 的目录已删除，原因与修正过程记录在
[`../13-送测准备度收口报告.md`](../13-送测准备度收口报告.md) 第 2 章；本轮闭环过程见
[`../15-身份类缺口闭环报告.md`](../15-身份类缺口闭环报告.md)。
证据目录名已包含时间与 SHA，禁止覆盖历史目录。

## 3. 完整性校验

```bash
cd docs/compliance/08-送测证据包/<run>
sha256sum -c 99-SHA256SUMS.txt
```

`00-证据包摘要.md` 中记录分支、提交、未提交改动数；若采集时工作区有未提交改动，摘要会列出文件清单，
此时证据对应“工作区内容”而非纯提交，送测前应在干净工作区重跑一次。

## 4. 边界与免责（必须向测评机构说明）

1. **本包只覆盖平台可自证的技术证据**。定级备案、机房物理环境、云商等保证明、渗透/漏扫报告、制度签发件、第三方产品证书不在本包内，见 [`../11-送测材料索引.md`](../11-送测材料索引.md)。
2. **TLS 校验为配置静态校验**，不能替代上线域名的 `testssl.sh` / `nmap --script ssl-enum-ciphers` 实测；证书与域名由客户提供。
3. **审计不可篡改**的实测范围是“数据库触发器 + 哈希链 + 日终签名锚定 + JSONL 归档”，**不含对象存储 WORM 桶**（需试点环境开通）；
   DBA 物理删除数据文件的风险仍需 WORM 介质兜底，这一条已在 `14-试点环境部署清单.md` §5.8 列为现场开通项。
4. **MFA 实录**使用的是受控演示账号，采集前会重置该账号的 MFA 绑定以保证流程可重复（`FL_MFA_RESET=0` 可关闭）；
   种子与恢复码已掩码。仓库内**不保存任何可登录口令**，种子账号口令只能由部署侧 `FL_SEED_CREDENTIALS` 注入（CE-10 已闭环）。
5. **RLS 静态统计**口径为业务域 `db/migration` 中建表语句 + `db/postgresql` 中 `ENABLE ROW LEVEL SECURITY`，与运行时 `pg_policies` 可能因模块差异略有出入，以运行时为准并同时保留两份。

## 5. 留存与更新

- 每个版本至少保留一份证据；测评前保留最近 3 次，便于体现“持续执行”。
- 任何安全相关变更（认证、审计、TLS、密钥、RLS、迁移）后必须重跑并提交新目录。
- 证据包随仓库提交，体积控制在 MB 级；大文件（备份 dump、录屏）不入库，按 `12-备份恢复演练记录.md` 的路径单独归档。
