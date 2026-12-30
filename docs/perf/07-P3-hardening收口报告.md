# 07 · P3 阶段性收口报告（`p3-hardening`）

> 基线：`p3-baseline` = `788629f`（P48 统一基线，树 `6e3cab6`）
> 合并结果：本地分支 + 标签 `p3-hardening`（**未 push**），含两条并行整改历史
> 入线分支：`p3-security` = `556f914`（安全底座加固）、`p3-fix-defects` = `aed4d49`（含 `a9bda2c` 缺陷修复）
> 验证环境：JDK 21 / Spring Boot 3.3.5 / PostgreSQL 17.12 / 单机 5 vCPU · 9 GB

**报告位置说明**：本报告写入 `docs/perf/`。原因：本轮收口的核心可验证量是「合并后全量回归 + 4 个场景复压」，
其证据（`docs/perf/results/p50-recheck/`、`p50-seed-summary.json`）与既有的 `01/03/04/05/06` 压测文档同址；
等保状态的权威来源仍是 [`docs/compliance/02-控制项对照表.csv`](../compliance/02-控制项对照表.csv)，本报告只做本轮增量复核，不另建一套合规口径。

---

## 1. 本轮改了什么

### 1.1 安全底座加固（`p3-security`，1 个提交 / 89 个文件）

| 主题 | 落地内容 | 主要证据路径 |
| --- | --- | --- |
| 传输加密 | 网关 `server.ssl.*` 全参数化（`FL_TLS_*`），仅 TLS1.2/1.3 + AEAD；`TlsConfigurationGuard` 缺证书即启动失败；Nginx 用户端 443 / 管理端 8443 独立证书模板 + HSTS/CSP/COOP/限速/微应用 CORS；`infra/manifests/k8s/` 7 份清单（含 Ingress TLS、NetworkPolicy） | `backend/platform/gateway/.../TlsConfigurationGuard.java`、`deploy/nginx/fenglin-tls.conf.template`、`infra/manifests/k8s/` |
| 密钥与凭据 | 全部服务 `${FL_DB_PASSWORD:}`/`${FL_JWT_SECRET:}` 去默认值；`SecretPolicy`（长度/多样性/历史值黑名单）+ 容器刷新前校验；JWT 签发带 `kid` 并接受 `FL_JWT_PREVIOUS_SECRETS`；MFA 种子 AES-256-GCM（`enc:v1:`） | `backend/platform/common/.../security/SecretPolicy.java`、`JwtService.java`、`backend/platform/iam/.../TotpSecretCipher.java`、IAM `V36__mfa_secret_ciphertext.sql` |
| 审计可信 | `V102` 哈希链列（`chain_scope/chain_seq/prev_hash/record_hash`）、按租户串行写链；`GET /api/audit/chain/verify`；`V103` 180 天留存 + `fl_audit_archive()` 归档；管理端检索/CSV 导出 | `backend/platform/audit/.../AuditIngestService.java`、`AuditChainVerifier.java`、`db/migration/V102*`、`db/postgresql/V103*` |
| 审计覆盖 | OAC 13 个写服务共 **78 处**变更类埋点（`audit.record(` 实测 78 次），只读不埋点、detail 不含敏感信息 | `backend/domains/oac/.../OacAudit.java`、`OacAuditCoverageTest` |
| 配置基线 | 网关/Nginx/PostgreSQL/JVM/容器五类基线 + 审计留存归档手册 + 密钥清单；CI 增加密钥扫描门禁 | `docs/compliance/05-技术加固/`、`.github/workflows/ci.yml` |

### 1.2 压测缺陷修复（`p3-fix-defects`，2 个提交 / 45 个文件）

D1 AI 序列表原子取号（`V4` + `V102` RLS）、D2 幂等插入统一 `ON CONFLICT DO NOTHING`（5 处：eventbus 消费记录、工作台 3 张表、考勤、资金池）、
D3 `/api/scm/stocks` 分页（默认 20 / 上限 100，`scm.yaml 0.2.0`，`frontend/apps/scm-app` 适配）、D4 BI 聚合下推 + 共享快照 + 刷新信号量、
D5 MOM 单号行锁 + MRP 租户串行（冲突 409）。另提交 `aed4d49` 把「消费端幂等必须用 `ON CONFLICT`」写进事件契约文档。

### 1.3 合并后新增修复（本轮验证发现，3 个提交）

| 编号 | 问题 | 发现方式 | 修复 |
| --- | --- | --- | --- |
| H1 | **审计哈希链在 PostgreSQL 下全链校验失败**（`BROKEN`）：写链用 `Instant` 纳秒精度，`occurred_at` 落库按微秒截断，回读重算必然不匹配 | PG profile 冒烟后执行 `audit-verify.sh` | `AuditIngestService` 写链前 `truncatedTo(MICROS)`；新增回归用例 `chainSurvivesTimestampPrecisionTruncation`（含“落库=入链精度”断言，去掉修复即失败） |
| H2 | **CI 密钥扫描门禁在合并树上变红**：缺陷分支新增的 PG 专用用例把旧演示口令写进测试默认值，而安全分支的允许清单只覆盖 `backend/platform/*/src/test` | `check-hardcoded-secrets.sh --strict` | 测试默认口令改为合规值，扫描恢复 PASS（0 命中） |
| H3 | **复压/本地文档命令跑不起来**：`scripts/perf/up.sh` 未注入 `FL_JWT_SECRET`（安全基线要求必填）、默认口令 `fenglin_p0` 触发 `SecretPolicy` 拒绝；`seed.py`/`collect-metrics.py`/README 沿用同一旧口令 | 按 README 复跑复压 | up.sh 未注入时生成本次运行一次性密钥；perf 相关默认口令统一改为合规值；README 两处本地 PG 示例同步 |

---

## 2. 合并过程与冲突处理

### 2.1 完整性校验与祖先关系

| 检查项 | 结果 |
| --- | --- |
| 三个共享包 `sha256sum -c` | 全部 OK（P48 4 项、P49 安全 4 项、P49 缺陷 3 项） |
| `p3-baseline` 提交 / 树 | `788629f` / `6e3cab66e8455fff94c0876c6e37e2d20f033bfb`（与 P48 报告一致） |
| `p3-security` | `556f914`，父提交 = `788629f`，`git merge-base --is-ancestor` 通过 |
| `p3-fix-defects` | `aed4d49` → `a9bda2c` → `788629f`，祖先关系通过 |
| 独立 ref | `refs/heads/p3-security`、`refs/heads/p3-fix-defects` 分别 fetch，互不覆盖 |

### 2.2 两次 `--no-ff` 合并

| 步骤 | 提交 | 结果 |
| --- | --- | --- |
| 建分支 | `p3-hardening` ← `p3-baseline` | — |
| merge #1 | `fff5a79` | 合入 `p3-security`，**0 冲突** |
| merge #2 | `b963e7b` | 合入 `p3-fix-defects`，**0 冲突** |
| 标签 | `p3-hardening`（annotated，打在收口提交上） | 未 push |

两条入线历史完整保留（`git log --graph` 可见两个 merge 提交各带一条父线），未改写任何入线提交。

**为什么 0 冲突（已逐文件核对）**：两侧改动的文件集合交集为空（安全 89 个 / 缺陷 45 个，`comm -12` 结果为空）。
关键面逐一确认：

| 重点检查项 | 结论 |
| --- | --- |
| `backend/platform/eventbus` | **仅缺陷分支**修改（`ProcessedEventStore`、`IdempotentEventHandler`） |
| `backend/platform/audit` | **仅安全分支**修改（哈希链、校验、检索导出、检索接口）→ 不存在“两侧同时改审计写入” |
| 根 `README.md` | **仅安全分支**修改（§18.5 共 +67 行）；缺陷分支改的是 `docs/perf/README.md` 与 `ecosystem/contracts/events/README.md`，因此无需手工并章 |
| `ecosystem/contracts` | 安全分支改 `openapi/platform.yaml`，缺陷分支改 `openapi/scm.yaml` 与 `events/README.md`，文件级隔离 |
| `docs/compliance` / `docs/perf` | 分别由两侧独占，无交叉改动 |

### 2.3 迁移版本逐库扫描（18 个模块）

同一模块的 `db/migration` 与 `db/postgresql` 在 `postgres` profile 下同时加载，因此按「模块」而非按目录判重。
扫描结果：**无任何重复版本号**；两侧新增迁移分属不同模块/不同库，版本号复用（`V102`）不构成冲突。

| 模块 | 版本序列（`p` = `db/postgresql`） | 本轮新增 |
| --- | --- | --- |
| `backend/platform/audit` | 1,2,100(p),101(p),**102**,**103(p)** | 安全：`V102` 哈希链（H2/PG 通用）、`V103` 留存归档（PG） |
| `backend/platform/iam` | 1…35,**36**,100(p),101(p) | 安全：`V36` MFA 密文扩列 |
| `backend/domains/ai` | 1,2,3,**4**,100(p),**102(p)** | 缺陷：`V4` 序列表、`V102` RLS |
| `backend/domains/mom` | 1…5,**6**,100(p),101(p),**102(p)** | 缺陷：`V6` MRP 锁、`V102` RLS |
| `backend/domains/scm` / `bi` / `workbench` / 其余 13 个 | 未新增迁移 | — |

PostgreSQL 实际应用（18 个库全新重建）：`fl_audit` → `1,2,100,101,102,103`；`fl_iam` → `1…36,100,101`；
`fl_ai` → `…,4,100,102`；`fl_mom` → `…,6,100,101,102`；全部 `success`，无 out-of-order 报错（全新库按版本升序应用）。

### 2.4 升级路径实测（重要结论，非阻塞但需制度约束）

上述三个「基础表迁移」写在 `db/migration` 的低号段（36 / 4 / 6），而各库在 `postgres` profile 下已经被 RLS 迁移推进到 `V100+`。
**全新库没问题，但“已经迁移到 V101 的存量库”再升级会失败**。实测（`fl_iam` 删除 `V36` 历史行模拟存量库后启动）：

```text
Detected resolved migration not applied to database: 36.
```

即 Flyway 默认 `outOfOrder=false` 会拒绝低版本待应用迁移。这是仓库既有的号段约定（`db/migration` = 跨库基础表 < 100；`db/postgresql` = PG 专属 ≥ 100）与“存量库升级”之间的固有矛盾，非本次合并引入的冲突。

**处置建议**（本轮不改迁移号，避免与两条已交付分支的编号、报告、证据路径失配）：

1. 送测/试点环境统一走**全新库 + 全量迁移**（本轮与 P48/P49 均为此口径）；
2. 私有化存量库升级窗口允许时，显式开启 `spring.flyway.out-of-order=true`（需变更单 + 迁移前后校验 `flyway_schema_history`）；
3. P4 起在 `docs/architecture` 固化号段规范：已启用 RLS 的库新增基础表迁移改用 `db/postgresql` 的下一可用号，或统一预留「基础表 1–99 / 增量 100+」并由 CI 校验。

---

## 3. 全量验证计数

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 后端单测 | `mvn -B test` | **BUILD SUCCESS**；22 个可执行模块、**255 个测试类 / 605 用例**，0 失败 / 0 错误 / 1 跳过（PG 专用用例默认跳过） |
| 前端依赖 | `npm install --no-audit --no-fund` | 通过（233 packages） |
| 前端构建 | `npm run build` | 通过（**15 个工作区**产物全部构建成功） |
| 打包 | `mvn -B -DskipTests package` | 通过（22 个可执行 jar） |
| 冒烟（H2） | `scripts/ci/smoke-test.py` | **391/391 通过** |
| 冒烟（postgres） | `SPRING_PROFILES_ACTIVE=postgres` + 18 个库全新重建 + `FL_RLS_ENABLED=true` + 非超级用户角色 | **391/391 通过**（PostgreSQL 17.12，17 个业务库 + 审计库全部从零迁移） |
| 密钥扫描 | `scripts/compliance/check-hardcoded-secrets.sh --strict` | **PASS（0 命中）**；修复前 2 命中（见 H2） |
| 审计哈希链 | `scripts/compliance/audit-verify.sh` | **3/3 scope OK**：`__platform__` 15 条、`tnt_demo` 152 条、`tnt_second` 5 条（共 172 条，`legacy=0`） |
| 审计不可篡改 | 直接 `UPDATE audit_event` | 被触发器阻断：`audit_event 为只追加表，禁止 UPDATE 操作` |
| 归档边界 | `SELECT fl_audit_archive(now()-30d, …)` | 正确拒绝：`归档边界必须早于 180 天` |
| Flyway | `flyway_schema_history` | audit/iam/ai/mom/scm/bi 关键新增迁移全部 `success`（清单见 §2.3） |

口径说明：本轮 PG 环境为 Debian PostgreSQL **17.12**（P48/P49 为 16.x），差异只影响版本号，不影响迁移与语义验证；
H2 与 PG 两种 profile 使用同一套冒烟用例（391 条）。

---

## 4. 复压数据（合并树上重跑 `docs/perf/recheck-affected.py`）

环境与 P49 一致：网关 8080、13 个 JVM、`-Xmx320m -XX:MaxMetaspaceSize=192m`、5 vCPU 同机闭环、PostgreSQL 全新库 + `seed.py --reset` 造数。
为避免覆盖 P49 证据，脚本新增 `--out-dir`（默认仍为 `p49-recheck`），本轮结果写入 `docs/perf/results/p50-recheck/`。

| 场景 | 并发 | P49 修复后（基线） | **P50 合并后本轮** | 判定 |
| --- | ---: | --- | --- | --- |
| AI 预测执行 | 200 | 错误率 0%，P95 **2,300.7 ms**，132.9 rps | 错误率 0%，P95 **2,329.4 ms**（+1.2%），139.3 rps | 未回退（噪声内） |
| SCM 库存查询 | 50 | 8,427.8 B/请求，P95 **229.8 ms**，381.0 rps | 8,427.8 B/请求，P95 **230.4 ms**（+0.3%），377.9 rps | 未回退 |
| BI 驾驶舱刷新 | 10 | P95 **496.0 ms**，24.0 rps | P95 **383.9 ms**（−22.6%），32.3 rps | 更优 |
| BI 驾驶舱刷新 | 50 | P95 **1,901.2 ms**，28.0 rps（P49 前为 OOM） | P95 **1,545.3 ms**（−18.7%），35.7 rps | 更优 |
| MRP 运行 | 6 | P95 **4,649.7 ms**，632,191.8 B/请求，1.3 rps | P95 **4,238.9 ms**（−8.8%），632,226.4 B/请求，1.5 rps | 更优 |

**结论：安全底座改动（审计写链串行化、密钥校验、TLS 配置）没有把性能打回去**——四个场景错误率均为 0%，
两个读/写热点场景在噪声范围内持平，BI 与 MRP 反而优于 P49（本轮为全新库 + 缓存冷启动差异，均不影响“未回退”这一判定）。

复现命令：

```bash
FL_DB_PASSWORD='FlPerf#2026pg' FL_HCM_PORT=18087 FL_FIN_PORT=18088 bash scripts/perf/up.sh
FL_DB_PASSWORD='FlPerf#2026pg' python3 scripts/perf/seed.py --reset \
    --out docs/perf/results/p50-seed-summary.json
python3 docs/perf/recheck-affected.py --scenario bi --concurrency 10 \
    --out-dir docs/perf/results/p50-recheck
python3 docs/perf/recheck-affected.py --scenario all \
    --out-dir docs/perf/results/p50-recheck
```

---

## 5. 合规状态复核（只复核本轮改动控制点）

复核对象：安全分支在 [`02-控制项对照表.csv`](../compliance/02-控制项对照表.csv) 中改过状态或证据的 8 个控制点。
逐条对照合并后的真实代码/迁移/脚本核对证据路径存在性与实现程度：

| 控制点 | 基线 → 现状 | 本轮核对结论（证据是否成立） |
| --- | --- | --- |
| CN-03 通信传输-完整性 | 未实现 → **部分实现** | 成立：Nginx TLS 模板 + 网关 `FL_TLS_*` + k8s Ingress TLS 均在库；服务间仍明文、Kafka 仍 PLAINTEXT → 维持部分实现 |
| CN-04 通信传输-保密性 | 未实现 → **部分实现** | 成立：`TlsConfigurationGuard` 与 compose/k8s 匹配；无 mTLS → 维持部分实现 |
| CE-11 安全审计-覆盖范围 | 部分实现（证据更新） | 成立：OAC 实测 **78** 处埋点且有 `OacAuditCoverageTest`；PAY/EXPENSE 与 BI 导出仍缺 → 维持部分实现 |
| CE-13 安全审计-不可篡改 | 未实现 → **部分实现** | 成立且**本轮修复后才真正成立**：只追加触发器实测阻断 UPDATE、哈希链 3/3 校验 OK；缺日终签名/WORM/异地副本 → 维持部分实现 |
| CE-14 安全审计-留存周期 | 未实现 → **部分实现** | 成立：`V103` 归档函数实测拒绝 180 天内边界，归档表同样只追加；数据库日志需客户环境启用 → 维持部分实现 |
| CE-15 安全审计-集中管理 | 部分实现（证据更新） | 成立：独立审计服务/库 + 检索导出 + 链校验；仍与业务库同实例、无告警看板 → 维持部分实现 |
| CE-23 数据保密性-存储加密 | 未实现 → **部分实现** | 成立：无默认密钥 + MFA 种子 AES-256-GCM；TDE/备份加密未落地 → 维持部分实现 |
| MM-09 密码管理 | 未实现 → **部分实现** | 成立：长度/多样性/历史值校验 + JWT `kid` 双密钥轮换；仍 HS256、无 KMS/国密 → 维持部分实现 |

**最新计数（101 项）**

| 状态 | `p3-baseline`（788629f） | `p3-hardening`（本轮） | 变化 |
| --- | ---: | ---: | --- |
| 已实现 | 4 | **4** | — |
| 部分实现 | 33 | **39** | +6 |
| 未实现 | 52 | **46** | −6 |
| 依赖客户侧 | 12 | **12** | — |

> 本轮只把“真正完成的技术项”从“未实现”推进到“部分实现”，**没有**把任何控制点提升为“已实现”（剩余差距均为真实的缺失能力，而非文档问题）。
> [`02-控制项对照表.md`](../compliance/02-控制项对照表.md) 的「总体统计」已按 CSV 重算对齐（安全通信网络 0/4/2、安全计算环境 4/19/11、安全运维管理 0/5/8、合计 4/39/46/12）。

⚠️ 一致性提醒：`docs/compliance/README.md` 与 `07-管理层一页结论.md` 仍是 P47（`fd29ab3`）评估快照（写作 4/33/52/12），
本轮**未改**这两份“评估结论”类文档（避免与 P47 报告形成两套结论）。送测前必须以 CSV 为准刷新这两处与 `03-整改清单.md` 的人日口径。

---

## 6. 当前送测剩余缺口

### 6.1 P0 未闭环（32 项中 32 项仍未完全闭环：17 未实现 + 15 部分实现）

| 类别 | 控制点 | 缺口要点 |
| --- | --- | --- |
| 网络与边界 | CN-01、CN-03、CN-04、AB-01、AB-03、AB-08 | 容器仍扁平网络、5432 端口映射未移除、无 DMZ ACL/WAF/IDS、服务间无 mTLS、Kafka PLAINTEXT |
| 身份鉴别 | CE-02、CE-03、CE-04、CE-05、CE-06、CE-10 | 无口令复杂度/定期更换/失败锁定；MFA 默认不强制且管理端无前端入口；**演示账号与共用口令仍在种子迁移中** |
| 审计 | CE-11、CE-13、CE-14 | PAY/EXPENSE 关键动作与 BI CSV 导出未埋点；无日终根哈希签名、WORM/合规锁、异地副本 |
| 数据保护 | CE-23、CE-24、CE-26 | 无 TDE/磁盘加密、无备份加密；敏感字段脱敏仅 HCM 身份证；无备份与恢复演练 |
| 集中管控 | MC-02 | 无审计规则引擎、告警策略与看板 |
| 运维与制度 | MS-01、MS-02、MO-01、MB-01、MB-05、MB-08、MB-10、MM-02、MM-05、MM-09、MM-11、MM-13 | 三员任命与制度签发未完成、无定级备案与测评预约、无资产台账/漏洞管理/应急预案/备份演练；KMS/HSM 与国密算法未落地 |

### 6.2 客户侧事项（12 项，平台不可代办）

`PE-01`~`PE-10` 机房物理环境（含云商等保三级证明、门禁与消防记录）、`AB-07` 外部网络接入审批与专线、
`MM-01` 机房环境管理流程 —— 需在私有化交付 RACI 与公有云责任共担矩阵中由客户签署确认。

### 6.3 本轮遗留的技术待办（非等保控制点，但影响交付）

1. **存量库升级路径**：`IAM V36` / `AI V4` / `MOM V6` 在已迁移到 `V100+` 的库上会被 Flyway 拒绝（本文 §2.4）。
2. **复压脚本口径**：`up.sh` 默认堆 320m、seeding 需超级用户（`COPY` 在 FORCE RLS 下不可用），与生产角色权限不一致，需在 P4 拆“压测专用角色”。
3. **演示种子**（`V8__second_tenant_admin.sql`）仍在 allowlist 豁免期（2027-06-30），P0-03 清理未完成。

---

## 7. 下一步建议（按优先级）

| 优先级 | 事项 | 建议责任方 | 验收口径 |
| --- | --- | --- | --- |
| P0-1 | **制度与证据链**：12 份制度签发、三员任命、变更/备份/演练/漏洞记录模板落地，形成可访谈的“执行记录” | 安全 + HR + 管理层 | MB-01/MB-10/MS-02/MO-01/MM-13 状态可升为已实现；现场访谈无矛盾 |
| P0-2 | **KMS/国密/mTLS/WORM**：JWT 改非对称 + KMS 托管、国密 SM2/SM3/SM4 适配层、服务间 mTLS、审计日终根哈希签名 + 对象锁 WORM + 异地副本 | 研发 + 运维 | MM-09/CN-03/CN-04/CE-13 具备现场演示证据 |
| P0-3 | **TDE 与备份加密 + 恢复演练**：数据库透明加密或卷加密、备份加密与异地留存、RTO/RPO 演练记录 | 运维 | CE-23/CE-26/MM-11 可升为已实现 |
| P0-4 | **审计补齐**：PAY/EXPENSE 关键动作、BI CSV 导出、审计规则与告警看板；管理端审计员角色与三权分离 | 研发 + 安全 | CE-11/CE-15/MC-02 达标 |
| P1-1 | **生产集群压测**：多实例 + Kafka/Redis、跨 AZ、连接池与 GC 调优，验证 5 万 QPS 容量模型（本轮为单机 5 vCPU，绝对值不可外推） | 架构 + 运维 | 达到 `05-容量模型与生产压测方案.md` 门禁 |
| P1-2 | **升级路径与迁移号段规范**（本文 §2.4）：CI 校验号段、存量库升级 SOP、`out-of-order` 受控开关 | 平台架构 | 连续两个版本可平滑升级 |
| P1-3 | **演示数据清理**（P0-03）：删除演示账号种子与默认口令，改为首次登录强制改密 | 研发 | CE-10 达标；密钥扫描保持 0 命中 |

---

## 8. 产物与校验

| 产物 | 位置 | 说明 |
| --- | --- | --- |
| `fenglin-cloud-hub-p3-hardening-full.bundle` | `/trae/shared/agv2_6eba78b2a733e643e501f7f33732cc228b3de7e1/p50-p3-hardening/` | 全量历史 + 全部分支/标签，可 `git clone` |
| `fenglin-cloud-hub-p3-hardening-from-788629f.bundle` | 同上 | 增量 bundle，prerequisite `788629f`，含 `refs/heads/p3-hardening` + `refs/tags/p3-hardening` |
| `p3-hardening-on-788629f.patch` | 同上 | 基于 `788629f` 的整包补丁（`git diff --binary`） |
| `P50-P3-HARDENING-REPORT.md` | 同上 | 本报告副本 |
| `SHA256SUMS.txt` | 同上 | 上述文件校验和 |

```bash
sha256sum -c SHA256SUMS.txt
git clone fenglin-cloud-hub-p3-hardening-full.bundle hub && cd hub && git log --oneline --graph -6
# 或：在 788629f 工作区
git apply --check --binary p3-hardening-on-788629f.patch && git apply --binary p3-hardening-on-788629f.patch
```

---

## 9. 风险与回滚

1. **回滚粒度**：`git revert -m 1 b963e7b`（缺陷修复）/ `git revert -m 1 fff5a79`（安全底座），或直接切回 `p3-baseline`。
2. **迁移回滚**：`V102`（audit）仅加列/索引、`V36`（iam）仅扩列，可保留；`V103`（audit 留存）新增表与函数，回滚需 `DROP FUNCTION fl_audit_archive(TIMESTAMP,VARCHAR,VARCHAR)` + `DROP TABLE audit_event_archive, audit_archive_batch`（需变更审批与备份）；`AI V4`/`MOM V6` 为新增表，可保留。
3. **配置回滚**：恢复 Nginx/compose/k8s 旧文件；旧配置含明文入口与默认密钥，仅允许受控内网短时使用。
4. **哈希链兼容**：H1 修复后，**修复前写入的开发库**（纳秒精度）仍会被判为断链——这些库应按全新库重建；生产尚未部署，无存量数据影响。
5. **未 push**：`p3-hardening` 分支与标签仅存在于本地裸仓/工作区，`origin` 未更新。
