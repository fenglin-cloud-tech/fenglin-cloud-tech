# 01 · 医疗门诊闭环 MVP（healthcare）

> 套件：`healthcare`（候选，B2 批次）｜闭环：建档 → 挂号 → 就诊 → 医嘱/病历 → 收费 → 医保结算 → 医保对账
> 交付形态：CLN 独立域（`fl-biz-cln`）+ FIN 医疗扩展包（`fl-biz-fin`）+ 临床连接器（iPaaS Worker）
> 边界：只做**门诊**核心闭环与门诊病历文书；住院、手术、护理、病案、院感、体检、SPD、科研、全量 LIS/PACS 不做。

---

## 1. 目标与边界

### 1.1 目标客户

| 客户类型 | 规模 | 说明 |
| --- | --- | --- |
| 连锁门诊 / 诊所集团 | 3-50 家门店，日门诊 100-800 人次 | 首选，无历史 HIS 包袱 |
| 二级医院门诊部 | 200-800 床，日门诊 800-3000 人次 | 只替换门诊与收费，住院留在原 HIS |
| 专科医院 | 100-500 床 | 病种集中，医嘱模板少 |
| 医疗集团下属院区 | 多院区 | 需要院区级数据范围与集团报表 |

### 1.2 闭环范围

```
患者建档(EMPI) → 号源/挂号 → 签到/分诊/叫号 → 接诊
   → 医嘱(检查/检验/处置/处方) → 门诊病历签名
   → 收费(自费/医保混合支付) → 医保结算清单 → 医保申报 → 医保回款对账
   → 药房发药(库存扣减, 复用 SCM-03) → LIS/PACS 结果回写(连接器)
```

### 1.3 明确不做（售前必须书面声明）

- 住院、手术麻醉、护理记录、病案首页与 ICD 质控、院感、体检、SPD/UDI、科研经费。
- 全量 LIS/PACS 自研：只做**申请与结果索引**，检验/影像处理由连接器对接第三方。
- 医保政策全覆盖：MVP 支持「普通门诊 + 本地医保目录 + 结算清单 + 申报回款对账」，DRG/DIP 只做模拟与字段预留。
- 电子签章 CA 由平台签章能力提供；未具备时用「账号 + 密码二次确认 + 留痕」降级，验收时需明确。

---

## 2. 模块与文档

| 模块 | 文档 | 交付形态 | 依赖单元 | core 能力 |
| --- | --- | --- | --- | --- |
| CLN-V01 患者主索引 EMPI | [CLN-V01-patient-index.md](CLN-V01-patient-index.md) | DOM | PLT-V02、PLT-V03 | `patient.master_index` |
| CLN-V02a 号源与挂号 | [CLN-V02a-registration.md](CLN-V02a-registration.md) | DOM | CLN-V01、P0-2 | `outpatient.registration` |
| CLN-V02b 签到/分诊/接诊 | [CLN-V02b-visit.md](CLN-V02b-visit.md) | DOM | CLN-V02a、P0-2 | `outpatient.visit` |
| CLN-V03 医嘱与门诊 EMR | [CLN-V03-order-emr.md](CLN-V03-order-emr.md) | DOM | CLN-V02b、P1-9、FIN-V01a | `outpatient.order_emr` |
| FIN-V01a 医疗收费 | [FIN-V01a-medical-charge.md](FIN-V01a-medical-charge.md) | EXT(FIN) | P1-3、P0-4、P1-6 | `medical.charge` |
| FIN-V01b 医保结算 | [FIN-V01b-insurance-settlement.md](FIN-V01b-insurance-settlement.md) | EXT(FIN)+CON | P1-3、P0-4、CLN-V03 | `medical.insurance.settlement` |
| 临床连接器 | [CON-clinical-connectors.md](CON-clinical-connectors.md) | CON | PLT-V04 | — |

---

## 3. 角色与权限矩阵

角色码分两类：**复用 IAM 既有角色**与**新增行业角色（须先在 IAM 落库）**。行业岗位名仅作展示映射，授权以 `role_code` 为准。

| role_code | 来源 | 行业岗位 | 核心权限 | 数据范围 |
| --- | --- | --- | --- | --- |
| `TENANT_ADMIN` | 既有 | 信息科管理员 | 全部（含配置） | 全院区 |
| `FINANCE_MANAGER` | 既有（新增 1 个权限） | 财务/医保主管 | `fin:medical:read/settle/claim/reconcile`、`fin:medical:catalog:write` | 全院区 |
| `FINANCE_ACCOUNTANT` | 既有 | 会计 | `fin:medical:read`、`fin:medical:reconcile` | 本院区 |
| `CLN_REGISTRATION_CLERK` | 新增 | 挂号员/导医 | `cln:patient:read/write`、`cln:registration:read/write/cancel`、`cln:schedule:read` | 本院区 |
| `CLN_DOCTOR` | 新增 | 门诊医生 | `cln:patient:read`、`cln:visit:read/start/finish`、`cln:order:*`、`cln:emr:read/write/sign`、`cln:lis:read`、`cln:pacs:read` | 本科室 + 本人接诊 |
| `CLN_NURSE` | 新增 | 分诊护士/治疗护士 | `cln:visit:read`、`cln:queue:call`、`cln:order:read/execute`、`cln:emr:read` | 本科室 |
| `CLN_CASHIER` | 新增 | 收费员 | `fin:medical:read/write/charge`、`cln:patient:read` | 本院区收费窗口 |
| `CLN_INSURANCE_OFFICER` | 新增 | 医保专员 | `fin:medical:read/settle/claim/reconcile` | 全院区 |
| `CLN_MEDICAL_DIRECTOR` | 新增 | 门诊主任/质控 | `cln:emr:read`、`cln:order:read`、`cln:visit:read`、`bi:dashboard:read` | 全院区（只读） |
| `CLN_PHARMACIST` | 新增 | 药师 | `cln:order:read`、`cln:prescription:dispense`、`scm:inventory:read` | 药房 |
| `CLN_DATA_STEWARD` | 新增 | 病案/数据管理员 | `cln:patient:merge/split/export` | 全院区 |
| `CLN_CASHIER_SUPERVISOR` | 新增 | 收费主管 | `fin:medical:refund:approve`、`fin:medical:read` | 本院区 |
| `FINANCE_AUDITOR` | 新增 | 财务稽核 | `fin:medical:read`、`fin:medical:audit` | 全院区 |

权限码清单（本闭环新增，须登记 IAM）：

```
cln:patient:read        cln:patient:write       cln:patient:merge      cln:patient:export
cln:schedule:read       cln:schedule:write
cln:registration:read   cln:registration:write  cln:registration:cancel
cln:visit:read          cln:visit:start         cln:visit:finish       cln:queue:call
cln:order:read          cln:order:write         cln:order:cancel       cln:order:execute
cln:prescription:issue  cln:prescription:dispense
cln:emr:read            cln:emr:write           cln:emr:sign
cln:lis:read            cln:lis:write           cln:pacs:read          cln:pacs:write
fin:medical:read        fin:medical:write       fin:medical:charge     fin:medical:settle
fin:medical:claim       fin:medical:reconcile   fin:medical:catalog:write
```

---

## 4. 端到端主流程（G0 演示链路）

| # | 角色 | 动作 | 系统 | 事件 |
| --- | --- | --- | --- | --- |
| 1 | 挂号员 | 刷身份证/输手机号，确认患者 | EMPI 匹配；无则建档 | `fl.cln.patient.created.v1` |
| 2 | 挂号员 | 选科室/医生/时段，确认挂号，收挂号费 | 扣减号源（乐观锁），生成挂号单与排队号 | `fl.cln.registration.created.v1` |
| 3 | 患者/护士 | 签到 | 生成队列票，进入候诊 | `fl.cln.visit.checked_in.v1`（新增） |
| 4 | 护士 | 叫号 | 队列状态 `CALLED` | `fl.cln.queue.called.v1`（新增） |
| 5 | 医生 | 接诊 | 生成就诊记录 `IN_PROGRESS` | `fl.cln.visit.started.v1` |
| 6 | 医生 | 开医嘱/处方，写门诊病历，签名 | 医嘱提交、病历签名 | `fl.cln.order.created.v1`、`fl.cln.emr.signed.v1`、`fl.cln.prescription.issued.v1` |
| 7 | 医生 | 结束就诊 | 就诊 `FINISHED`，费用明细汇总到待收费 | `fl.cln.visit.finished.v1` |
| 8 | 收费员 | 调取待收费明细，试算，收款 | 生成收费单，支付流水 | `fl.fin.medical.charge.paid.v1`（新增） |
| 9 | 收费员/医保专员 | 医保结算 | 生成结算清单，基金/个人分段 | `fl.fin.medical.settlement.confirmed.v1` |
| 10 | 医保专员 | 申报 | 生成申报批次，提交医保平台 | `fl.fin.medical.claim.submitted.v1` |
| 11 | 医保专员 | 回款对账 | 导入回款，差异登记与处理 | `fl.fin.medical.claim.reconciled.v1` |
| 12 | 药师 | 发药 | 扣减库存（复用 SCM-03），回写发药状态 | `fl.scm.stock.issued.v1`（既有） |

---

## 5. 套件清单 v2 片段（`healthcare` 2.0.0）

```yaml
suite: { code: healthcare, version: 2.0.0, industry_code: HEALTHCARE, status: review }
coverage: { covered_units: 29 }
capabilities:
  - { code: patient.master_index, module: CLN-V01, required: true, closure: core }
  - { code: outpatient.registration, module: CLN-V02a, required: true, closure: core }
  - { code: outpatient.visit, module: CLN-V02b, required: true, closure: core }
  - { code: outpatient.order_emr, module: CLN-V03, required: true, closure: core }
  - { code: medical.charge, module: FIN-V01a, required: true, closure: core }
  - { code: medical.insurance.settlement, module: FIN-V01b, required: true, closure: core }
domains:
  - { code: CLN, version: "1.0.x", required: true, isolation: L2 }
  - { code: FIN, version: "1.0.x", required: true, isolation: L2, role: extension_host }
extensions:
  - { code: FIN-V01a, version: "1.0.x", required: true, host_domain: FIN, host_version: ">=1.0.0 <2.0.0" }
  - { code: FIN-V01b, version: "1.0.x", required: true, host_domain: FIN, host_version: ">=1.0.0 <2.0.0" }
connectors:
  - { code: his-generic, version: ">=2.0.0", required: false, capability: patient.demographics, fallback: manual_entry }
  - { code: lis-generic, version: ">=1.5.0", required: true, capability: lab.result, fallback: manual_entry }
  - { code: pacs-dicom, version: ">=1.5.0", required: false, capability: imaging.report, fallback: manual_entry }
  - { code: insurance-platform, version: ">=1.0.0", required: true, capability: medical.insurance.claim, fallback: offline_batch }
data_scope:
  dimensions: [legal_entity, campus, department]
compatibility:
  platform: ">=2.4.0 <3.0.0"
  domains: { CLN: ">=1.0.0 <2.0.0", FIN: ">=1.0.0 <2.0.0" }
```

安装模式：`BOUNDARY`（客户已有 HIS，只卖运营后台 + 连接器）/ `STANDARD`（新门诊，全闭环）。两种模式均不得跳过 `APPLY_DATA_SCOPE` 与 `BIND_CONNECTORS`（后者可标记待配置）。

---

## 6. 验收汇总（G1）

| # | 场景 | 期望 | 验证方式 |
| --- | --- | --- | --- |
| H-1 | 同一患者重复建档 | 身份匹配命中并提示合并，不产生第二条主索引 | 造 100 条重复数据，重复率 ≤ 0.5% |
| H-2 | 并发抢最后一个号 | 仅 1 人成功，其余返回 `FL210211`，号源不为负 | 50 并发压测 |
| H-3 | 挂号到收费主链 | 单院区日 500 人次，P95 ≤ 2s | k6 压测 + 埋点 |
| H-4 | 病历修改留痕 | 每次修改有版本、操作人、时间、差异；签名后不可改 | 抽查 30 份病历 |
| H-5 | 收费金额一致 | 明细合计 = 收费单 = 支付流水；尾差可解释 | 对账脚本 |
| H-6 | 医保结算差异 | 基金/个人/自费分段正确，差异 ≤ 0.5% | 20 例真实结算单比对 |
| H-7 | LIS 结果回写 | 成功率 ≥ 99%，失败可手工补录 | 连接器看板 + 抽查 |
| H-8 | 连接器断连 | 主链（挂号→收费）不受影响；检验结果可手工录入 | 断网演练 |
| H-9 | 越权访问 | 跨院区患者不可见；无权限返回 403 | 越权测试用例 100% 拦截 |
| H-10 | 数据导出 | 患者明细导出需审批并留痕 | 导出审计记录 |

---

## 7. 风险与降级

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| 地方医保政策差异 | 结算不可用 | 医保目录版本化 + 规则配置 + 连接器；先做试点地区 |
| HIS 厂商不开放接口 | 无法回写 | `his-generic` 不可用时本地闭环 + 手工补录，明确边界 |
| 电子签名合规 | 病历效力争议 | 复用平台签章；无 CA 时二次确认 + 全量留痕，合同约定 |
| 患者隐私合规 | 监管风险 | L2 独立实例优先；字段加密 + 脱敏 + 导出审批（PLT-V03） |
| 并发挂号性能 | 号源超卖 | 行锁 + 唯一约束 + 队列削峰；压测纳入 G1 |
