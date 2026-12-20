# SCM-V03 · 运费计费与对账

> 模块：`SCM-V03`（对应蓝图 `SCM-V03 运费计费引擎`，本文件扩展到对账）｜交付形态：`EXT`（宿主 `SCM`，同进程 `fl-biz-scm`）｜优先级：P0｜core 能力：`freight.billing`
> 契约：[contracts/logistics.openapi.yaml](../contracts/logistics.openapi.yaml)｜错误码段：`FL23`，序号块 `31-39`
> 边界：只做**计费规则、运费试算与结算、客户/承运商对账、抛账给 FIN**；结算单汇总仍由 SCM-04 `scm_freight_settlement` 承载，应收/应付由 FIN 承载。

---

## 1 范围与边界

### 1.1 目标

1. 计费规则版本化：按「客户 / 承运商 / 线路 / 运输方式 / 车型 / 货类 / 生效期 / 优先级」组合命中规则，规则一经发布不可改，只能发新版。
2. 六种计费方式：`BY_WEIGHT`（重货）、`BY_VOLUME`（泡货）、`BY_VOLUME_WEIGHT`（体积重与实重取大）、`BY_KM`（按里程）、`BY_TRIP`（按趟）、`STAIR`（阶梯）。
3. 附加费：燃油（百分比或每公里）、等待（元/小时，含免等待时长）、装卸（元/次或元/吨）、其他自定义项；支持减免与封顶。
4. 税费：价税分离，税率取 FIN 税码快照（`tax_code` + `tax_rate`），按行计算、汇总取整。
5. 计费单可追溯：保存输入快照（重量、体积、计费重量、里程、规则版本、费率行、附加费参数），任何金额都能下钻到「哪个规则的哪一档 × 哪个数量」。
6. 双向对账：客户账单（应收）与承运商账单（应付）逐单比对，差异分类、逐条处理、确认后抛 FIN 与 SCM-04 结算。
7. 差异率可度量：`|核定 - 对方| / 核定总额`，目标 ≤ 1%。

### 1.2 目标客户与规模

| 客户类型 | 规模 | 本模块价值 |
| --- | --- | --- |
| 区域 3PL | 日 100-800 单，客户 20-300 家 | 多客户多计费方式并存，漏收与错收下降 ≥ 50% |
| 专线运输 | 日 100-500 单，线路 5-30 条 | 阶梯价与最低收费自动化，报价即所得 |
| 仓配一体 | 日 200-500 单，含多点配送附加 | 等待/装卸/多点附加费可量化 |
| 冷链 | 日 30-200 单 | 温控车型加价与温度越界扣款可配置 |

### 1.3 明确不做

- 不做报价单审批与客户价格谈判（属 CRM 报价/GRC 合同）。
- 不做多币种汇率折算与外币重估（MVP 单币种 `CNY`，字段保留 `currency`）。
- 不做税务申报与发票开具（属 FIN 税务与 `e-invoice` 连接器）。
- 不做承运商在线竞价与运力采购定价。
- 不做收入确认与成本结转（属 FIN 总账与 MOM/FIN 成本；本模块只输出金额与维度）。
- 不做多式联运分段费率（MVP 分段按公路里程计，联运费率不在范围）。

### 1.4 与既有单元的边界

| 单元 | 关系 |
| --- | --- |
| SCM-04 物流与运输（宿主） | 结算汇总复用 `scm_freight_settlement`（按承运商 + 账期）；本模块输出 `scm_freight_calc` 结算行，由账期任务汇总写入；`scm_shipment.freight_amount` 只作为「系统核定运费」快照，最终以计费单为准 |
| SCM-V01a 运输订单 | 提供 `freight_mode`、`freight_rule_id`、重量体积、温控标记；订单页「报价试算」调用本模块 `dryRun` |
| SCM-V01b 调度 | 提供里程、等待分钟、装卸次数、趟次、分段（计费输入事实） |
| SCM-V02 轨迹 | 提供实际里程（优先）与温度越界次数（可配置扣款） |
| P1-3 应收 | 对账确认后生成客户应收（含税、账期、客户维度） |
| P1-4 应付 | 对账确认后生成承运商应付 |
| P1-6 税务 | 税率与税码来源；`e-invoice` 开票时按税码拆分 |
| P0-6 合同（GRC） | 客户合同约定计费方式与账期，规则须标注 `contract_id` 以保证可审计 |

---

## 2 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `FREIGHT_AUDITOR`（新增，待 IAM 落库） | `scm:freight:read`、`scm:freight:calc`、`scm:freight:reconcile` | 本法人 | 计费、差异处理、对账提交 |
| `FINANCE_MANAGER`（既有，新增 4 个权限） | `scm:freight:read`、`scm:freight:calc`、`scm:freight:rule:write`、`scm:freight:reconcile` | 全法人 | 规则发布、对账确认（含抛账） |
| `FINANCE_ACCOUNTANT`（既有） | `scm:freight:read`、`scm:freight:calc` | 本法人 | 只读 + 试算，不可发布规则与确认对账 |
| `TMS_DISPATCHER`（新增，待 IAM 落库） | `scm:freight:read`（限报价试算） | 本网点 | 订单页试算参考价 |
| `TENANT_ADMIN`（既有） | 全部 | 全法人 | 税码映射、附加费模板、尾差策略配置 |

权限码：`scm:freight:read`、`scm:freight:calc`、`scm:freight:rule:write`、`scm:freight:reconcile`。

职责分离（硬约束）：同一用户不得同时拥有 `scm:freight:rule:write` 与 `scm:freight:reconcile` 的**确认**动作；规则发布人与对账确认人必须是不同账号（对账确认接口校验 `operatorId != rule.published_by` 的最近一次变更人，冲突返回 `FL230431`）。

字段级：运费单价与合同折扣仅 `FINANCE_MANAGER`/`FREIGHT_AUDITOR` 可见；`DRIVER` 完全不可见；客户联系人信息对 `FREIGHT_AUDITOR` 脱敏。

---

## 3 主流程

### 3.1 计费规则维护

1. `POST /api/scm/freight/rules` 建规则（`DRAFT`）：`ruleCode`、`ruleName`、`direction`（`CUSTOMER` 应收 / `CARRIER` 应付）、`partyId`（客户或承运商）、`contractId`、`laneId`（可空表示全线路）、`transportMode`、`vehicleType`（可空）、`goodsCategory`（可空）、`freightMode`、`currency`、`taxCode`、`taxRate`、`minCharge`、`effectiveFrom`/`effectiveTo`、`priority`、`stairMode`（`PROGRESSIVE` 累进 / `FLAT` 全额）、`volumeWeightRatio`（默认 167 kg/m³）。
2. `POST /api/scm/freight/rules/{id}/rates` 维护费率行：`seq`、`lowerBound`/`upperBound`（含下界不含上界；`null` 表示无穷）、`unitPrice`、`baseCharge`（起步价）、`unit`（`KG`/`M3`/`KM`/`TRIP`/`CHARGEABLE_KG`）。
3. `POST /api/scm/freight/rules/{id}/surcharges` 维护附加费：`surchargeType`（`FUEL`/`WAITING`/`LOADING`/`UNLOADING`/`MULTI_STOP`/`TEMP_CONTROL`/`OTHER`）、计算方式（`PERCENT_OF_BASE`/`PER_KM`/`PER_HOUR`/`PER_STOP`/`FIXED`）、`rate`、`freeMinutes`/`freeStops`、`minAmount`/`maxAmount`。
4. 发布：`POST /api/scm/freight/rules/{id}/publish` → `PUBLISHED`，写 `fl.scm.freight.rule.changed.v1`（`changeType=PUBLISHED`，带差异摘要 `diff`）。
5. 停用/替代：`POST /api/scm/freight/rules/{id}/supersede`，必须指定 `replacedByRuleId`；同 `(direction, partyId, laneId, freightMode)` 组合下，同一时间只能有 1 条 `PUBLISHED`（生效期不重叠，违反 `FL230232`）。
6. 已发布规则的任何字段不可编辑（`FL230231`）；调整只能发新版，旧版对历史计费单无限期可用（按 `rule_version` 快照重算）。

### 3.2 试算与正式计费

1. 试算（`POST /api/scm/freight/calculate`，`dryRun=true`）：可传 `orderId` 或直接传 `weightKg`/`volumeM3`/`distanceKm`/`stops`；不落库，返回金额与明细。
2. 正式计费（`dryRun=false` 或 `calcMode=FINAL`）：必传 `shipmentId` 或 `orderId`，服务端取事实（重量体积来自订单/运单行，里程来自 V01b 完结事实优先、其次 V02 轨迹、最后路径规划，等待/装卸来自 V01b）。
3. 命中规则：按 `direction + partyId + lane + transportMode + vehicleType + goodsCategory` 过滤，取 `effectiveFrom <= 计费业务日 < effectiveTo` 且 `PUBLISHED` 的规则，`priority` 大者优先；命中多条同优先级按 `effectiveFrom` 最新；无命中返回 `FL230631`（不可静默用默认价）。
4. 计费重量：`chargeableWeight = max(actualWeight, volumeM3 × volumeWeightRatio)`（`BY_VOLUME_WEIGHT` 时）；`BY_WEIGHT` 用实重；`BY_VOLUME` 用体积单价；`BY_KM` 用里程；`BY_TRIP` 按趟；`STAIR` 按计费重量或里程落档。
5. 阶梯计算：
   - `PROGRESSIVE`（默认，累进）：落在各档的数量分别乘该档单价后求和，再加该档起步价；
   - `FLAT`（全额）：整体数量落档后，`数量 × 该档单价`。
6. 最低收费：基础运费 < `minCharge` 时补差，明细行类型 `MIN_CHARGE_ADJUST`（正数），金额 = `minCharge - 基础运费`。
7. 附加费：按规则顺序计算，`PERCENT_OF_BASE` 以「基础运费（含最低收费调整）」为基数；加油/等待/装卸互不递归。
8. 税费：`untaxedAmount` = 基础 + 附加费 - 折扣；`taxAmount = round(untaxedAmount × taxRate, 2, HALF_UP)`；`totalAmount = untaxedAmount + taxAmount`。
9. 尾差规则（硬性）：
   - 所有中间计算以 `BigDecimal` 保留 6 位小数，**只在每一步对外金额落 2 位**（`HALF_UP`）；
   - 行金额 2 位求和与计费单总额差异（≤ 0.01 × 行数）计入 `ROUNDING_DIFF` 行，落到**金额绝对值最大**的那一行，保证「明细合计 = 总额」；
   - 折扣与最低收费调整不参与尾差分配基数。
10. 计费单 `scm_freight_calc`（`FCL{yyyyMMdd}{6 位}`）落库 `DRAFT`；`calc_line` 记录每一条构成（基础档位、最低收费、各附加费、税、尾差），每条含 `formula` 文本（如 `chargeableWeight 5000kg × 0.52 元/kg`）。
11. 输出：
    - 写 `scm_shipment.freight_amount`（SCM-04 口径快照，通过 `POST /api/scm/shipments/{id}/freight/calculate` 兼容接口）；
    - 结算行供账期汇总 `scm_freight_settlement`；
    - 写 `fl.scm.freight.calculated.v1`。

### 3.3 计费单确认与调整

1. `POST /api/scm/freight/calcs/{id}/confirm` → `CONFIRMED`，之后不可重算（`FL230231`）；需重算则作废后新建（`POST /api/scm/freight/calcs/{id}/void`，保留原因与原金额）。
2. 人工调整：`POST /api/scm/freight/calcs/{id}/adjust`，限 `FINANCE_MANAGER`，必填 `reason` 与 `adjustAmount`（正负），写 `ADJUSTMENT` 明细行；调整后总额重算并重新取尾差。
3. 明细下钻：`GET /api/scm/freight/calcs/{id}/breakdown` 返回规则快照 + 每条 line 的 `formula`、`inputs`、`result`，供审计与客户解释。

### 3.4 对账（客户账单 / 承运商账单）

1. `POST /api/scm/freight/reconciliations` 建对账单（`FRC{yyyyMMdd}{6 位}`）：`direction`（`CUSTOMER`/`CARRIER`）、`partyId`、`periodStart`/`periodEnd`、`currency`、可选 `importBatchId`（对方账单文件解析结果）。
2. 系统生成我方明细（该账期内 `CONFIRMED` 计费单按运单聚合），若导入对方账单则按 `外部运单号 / 我方 shipment_no` 匹配；匹配优先级：`shipment_no` → `外部单号（external_ref）` → `运单号后 6 位 + 金额`（仅提示，需人工确认）。
3. 差异分类（`scm_freight_recon_line.diff_type`）：

| 差异类型 | 含义 | 默认处理建议 |
| --- | --- | --- |
| `AMOUNT_DIFF` | 双方单价/金额不一致 | 查规则版本，必要时 `ADJUST_PARTY` |
| `WEIGHT_DIFF` | 重量/体积不一致（如对方按过磅值） | 提供磅单证据后 `ACCEPT_PARTY` 或坚持 `ADJUST_PARTY` |
| `RULE_DIFF` | 计费方式/附加费口径不一致 | 以合同为准，双方确认后改规则发新版 |
| `MISSING_IN_PARTY` | 我方有、对方账单无（漏收/漏付） | 要求对方补单 |
| `MISSING_IN_SYSTEM` | 对方有、我方无（无单收费/飞单） | 核查运单真实性，无单则 `REJECT` |
| `SURCHARGE_DIFF` | 附加费项不一致（等待/装卸/燃油） | 出示等待时长与装卸记录 |

4. 差异处理动作（`POST /api/scm/freight/reconciliations/{id}/lines/{lineId}/resolve`）：
   - `ACCEPT_PARTY`：接受对方金额，生成调整计费单（`adjust` 明细），我方金额改为对方金额；
   - `ADJUST_PARTY`：坚持我方金额，附说明与证据附件，等待对方复核；
   - `WRITE_OFF`：小额差异核销（默认 ≤ 1 元或 ≤ 0.5%，两者取小者上限），差异记为核销损益；
   - `REJECT`：无单收费，拒绝并入账；
   - `HOLD`：挂起（需在账期关闭前处理）。
5. 差异统计：`varianceAmount`、`varianceRate = |Σ差异| / Σ核定`；未处理差异（`HOLD`/`ADJUST_PARTY` 未回）时不允许确认（`FL230234`）。
6. 确认：`POST /api/scm/freight/reconciliations/{id}/confirm`：
   - 校验所有差异已处理（无 `OPEN` 状态）；
   - `CUSTOMER` 方向 → 调 FIN 应收（`POST /api/fin/ar/invoices`，按客户 + 账期 + 税码，幂等键 `frc:{reconNo}`）；
   - `CARRIER` 方向 → 调 SCM-04 结算（`POST /api/scm/freight-settlements` + `confirm`）并调 FIN 应付（`POST /api/fin/ap/invoices`）；
   - 对账单 `CONFIRMED`，冻结明细；写 `fl.scm.freight.reconciled.v1`。
7. 抛账失败：对账单保持 `CONFIRMED_PENDING_POST`（中间态，对外仍显示「已确认待抛账」），进入重试队列，幂等重放不重复记账；FIN 不可用返回 `FL230731` 但**不阻塞**对账确认本身。

### 3.5 账期任务

1. 每日 02:00 对前一日 `DELIVERED` 且未计费的订单批量计费（异步任务，单批 ≤ 500 单，断点续跑）。
2. 每月 1 日 03:00 生成上月承运商结算汇总（`scm_freight_settlement`）与客户对账草稿。
3. 任务失败进 `freight.batch` DLQ，页面提供「重跑」与失败明细下载。

---

## 4 异常流程

| # | 异常 | 触发条件 | 系统处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 计费输入缺失 | 重量与体积均为 0，或里程为空且方式为 `BY_KM` | 拒绝计费，提示补录 | 是 | `FL230131` |
| E2 | 计费方式与规则不匹配 | 订单 `freight_mode` 与规则 `freightMode` 不一致 | 拒绝，提示改规则或改订单方式 | 是 | `FL230631` |
| E3 | 阶梯不连续/负价 | 费率行区间有空档、重叠或单价 < 0 | 拒绝保存规则 | 是 | `FL230132` |
| E4 | 生效期重叠 | 同组合两条 `PUBLISHED` 生效期相交 | 拒绝发布 | 是 | `FL230232` |
| E5 | 规则无命中 | 无生效规则覆盖计费日 | 拒绝计费（不静默兜底） | 是 | `FL230631` |
| E6 | 重复计费 | 同一运单已存在 `CONFIRMED` 计费单 | 返回已有计费单，不重复计费 | 否 | — |
| E7 | 计费单已确认再重算 | 对 `CONFIRMED` 调计费 | 拒绝，提示作废重建 | 是 | `FL230231` |
| E8 | 并发计费 | 两个任务同时计同一运单 | 唯一键 `(tenant_id, shipment_id) WHERE status<>'VOID'` 拦截 | 是 | `FL230331` |
| E9 | 对账单差异未处理 | 存在 `OPEN`/`HOLD` 差异行 | 拒绝确认 | 是 | `FL230234` |
| E10 | 对账单已确认再改 | 对 `CONFIRMED` 调差异处理 | 拒绝 | 是 | `FL230233` |
| E11 | 金额超阈值需复核 | 单笔计费 > 配置阈值（默认 5 万元） | 允许生成 `DRAFT`，确认需第二人（`FINANCE_MANAGER`）审批 | 是（确认环节） | `FL230431` |
| E12 | 规则发布人与确认人同一账号 | 职责分离校验失败 | 拒绝确认 | 是 | `FL230431` |
| E13 | FIN 应收/应付不可用 | 下游 5xx/超时 | 对账确认成功但置 `CONFIRMED_PENDING_POST`，重试 | 否 | `FL230731` |
| E14 | SCM-04 结算接口不可用 | 承运商方向抛账失败 | 同上，进重试；不重复生成结算单 | 否 | `FL230731` |
| E15 | 批量计费任务队列满 | 待计费 > 2 万单或并发任务 > 5 | 拒绝新任务并提示，返回重试时间 | 是 | `FL230831` |
| E16 | 尾差不可分配 | 无明细行（仅税费） | 尾差挂 `ROUNDING_DIFF` 独立行，不丢金额 | 否 | — |
| E17 | 币种不一致 | 对账单币种与计费单币种不同 | 拒绝（MVP 不做汇率折算） | 是 | `FL230131` |
| E18 | 跨法人对账 | 对账单 `legal_entity_id` 超范围 | 拒绝并审计 | 是 | `FL230431` |

---

## 5 状态机

### 5.1 计费规则 `scm_freight_rule`

| 状态 | 含义 | 允许动作 | 迁移后状态 | 事件 |
| --- | --- | --- | --- | --- |
| `DRAFT` | 草稿 | 编辑、维护费率/附加费、发布、删除 | `PUBLISHED` | — |
| `PUBLISHED` | 已发布生效 | 停用、被替代 | `SUPERSEDED`、`DISABLED` | `fl.scm.freight.rule.changed.v1` |
| `SUPERSEDED` | 已被新版替代 | 只读 | — | — |
| `DISABLED` | 停用（不再命中） | 只读 | — | `fl.scm.freight.rule.changed.v1`（`changeType=DISABLED`） |

非法迁移：`PUBLISHED→DRAFT`、`SUPERSEDED→PUBLISHED`、`DISABLED→PUBLISHED`，返回 `FL230231`。

### 5.2 计费单 `scm_freight_calc`

| 状态 | 含义 | 允许动作 | 迁移后状态 |
| --- | --- | --- | --- |
| `DRAFT` | 已计算未确认 | 重算、调整、确认、作废 | `CONFIRMED`、`VOID` |
| `CONFIRMED` | 已确认（参与对账与结算） | 查看、被对账引用 | `VOID`（需 `FINANCE_MANAGER` 且写原因） |
| `VOID` | 已作废 | 只读 | — |

非法迁移：`VOID→CONFIRMED`、`CONFIRMED→DRAFT` 返回 `FL230231`。

### 5.3 对账单 `scm_freight_recon`

| 状态 | 含义 | 允许动作 | 迁移后状态 | 事件 |
| --- | --- | --- | --- | --- |
| `DRAFT` | 已建单，明细已生成 | 导入对方账单、匹配、处理差异、删除 | `MATCHING`、`CONFIRMED`（零差异直达） | — |
| `MATCHING` | 差异处理中 | 差异处理、重新匹配、提交确认 | `CONFIRMING` | — |
| `CONFIRMING` | 待确认（差异已清零） | 确认、退回 `MATCHING` | `CONFIRMED`、`MATCHING` | — |
| `CONFIRMED` | 已确认（冻结） | 抛账重试、查看 | `POSTED`（全部抛账成功，内部子状态） | `fl.scm.freight.reconciled.v1` |
| `DISPUTED` | 争议（对方不认） | 记争议原因、继续沟通、强制核销（需审批） | `MATCHING`、`CONFIRMED` | — |

`CONFIRMED_PENDING_POST` 为抛账子态（对外显示「已确认待抛账」），不新增主状态。非法迁移：`CONFIRMED→MATCHING`、`DISPUTED→CONFIRMED`（需先回 `MATCHING`）返回 `FL230233`。

### 5.4 差异行 `scm_freight_recon_line`

`OPEN` → `ACCEPTED_PARTY`/`ADJUSTED_PARTY`/`WRITTEN_OFF`/`REJECTED`/`HOLD`；`HOLD → OPEN` 允许；其余为终态，回退返回 `FL230233`。

---

## 6 核心实体与字段

公共必备字段同 `00-common-contract.md` §3（下表省略）。金额 `numeric(20,4)`，单价/费率 `numeric(20,6)`，币种 `char(3)` 默认 `CNY`。

### 6.1 `scm_freight_rule`（计费规则头，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | 主键 |
| `rule_code` | varchar(40) | 是 | `UNIQUE(tenant_id, rule_code, version)` |
| `rule_name` | varchar(128) | 是 | |
| `version` | integer | 是 | 规则版本号（从 1 递增，与表 `version` 乐观锁列区分，物理列名 `rule_version`） |
| `direction` | varchar(16) | 是 | `CUSTOMER`（应收）/`CARRIER`（应付） |
| `party_id` / `party_name` | char(26)/varchar(128) | 是 | 客户或承运商 |
| `contract_id` | char(26) | 否 | 合同依据（审计） |
| `legal_entity_id` | char(26) | 是 | 法人（数据范围 + 抛账维度） |
| `lane_id` | char(26) | 否 | 空表示全线路 |
| `transport_mode` | varchar(16) | 是 | `TRUCK`（MVP 唯一） |
| `vehicle_type` | varchar(24) | 否 | 车型加价用 |
| `goods_category` | varchar(24) | 否 | 货类（常温/冷链/易碎…） |
| `freight_mode` | varchar(24) | 是 | `BY_WEIGHT/BY_VOLUME/BY_VOLUME_WEIGHT/BY_KM/BY_TRIP/STAIR` |
| `stair_mode` | varchar(16) | 否 | `PROGRESSIVE`/`FLAT`，`STAIR` 时必填 |
| `volume_weight_ratio` | numeric(10,2) | 是 | 体积重折算比，默认 167 kg/m³ |
| `min_charge` | numeric(20,4) | 是 | 最低收费，默认 0 |
| `currency` | char(3) | 是 | 默认 `CNY` |
| `tax_code` | varchar(32) | 是 | FIN 税码副本（如 `JYFW_9`） |
| `tax_rate` | numeric(8,6) | 是 | 税率快照（0.09 = 9%） |
| `effective_from` / `effective_to` | date | 是 / 否 | `effective_to` 空表示长期有效 |
| `priority` | integer | 是 | 默认 100，大者优先 |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `published_at` / `published_by` | timestamptz/char(26) | 否 | 职责分离校验依据 |
| `replaced_by_rule_id` | char(26) | 否 | 被替代指向新版 |
| `diff_summary` | jsonb | 否 | 与上一版差异（发布事件用） |

唯一：`UNIQUE(tenant_id, rule_code, rule_version)`；命中索引 `INDEX(tenant_id, direction, party_id, freight_mode, status, effective_from)`。

### 6.2 `scm_freight_rate`（费率行/阶梯）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `rule_id` | char(26) | 是 | |
| `seq` | integer | 是 | `UNIQUE(tenant_id, rule_id, seq)` |
| `lower_bound` | numeric(20,4) | 是 | 含下界，首档为 0 |
| `upper_bound` | numeric(20,4) | 否 | 不含上界，末档为空（无穷） |
| `unit_price` | numeric(20,6) | 是 | `>= 0` |
| `base_charge` | numeric(20,4) | 是 | 该档起步价，默认 0 |
| `rate_unit` | varchar(16) | 是 | `KG/M3/KM/TRIP/CHARGEABLE_KG` |

约束：区间必须首尾相接且不重叠（应用层校验，`FL230132`）。

### 6.3 `scm_freight_surcharge`（附加费）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `rule_id` | char(26) | 是 | |
| `surcharge_type` | varchar(24) | 是 | `FUEL/WAITING/LOADING/UNLOADING/MULTI_STOP/TEMP_CONTROL/OTHER` |
| `calc_method` | varchar(24) | 是 | `PERCENT_OF_BASE/PER_KM/PER_HOUR/PER_STOP/FIXED` |
| `rate` | numeric(20,6) | 是 | 费率/比例 |
| `free_minutes` | integer | 否 | 免等待分钟（`WAITING`） |
| `free_stops` | integer | 否 | 免装卸点数（`MULTI_STOP`） |
| `min_amount` / `max_amount` | numeric(20,4) | 否 | 封顶与保底 |
| `is_taxable` | boolean | 是 | 默认 `true` |
| `seq` | integer | 是 | 计算顺序 |

### 6.4 `scm_freight_calc`（计费单，SoR：本模块）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `fcl_` 前缀 |
| `calc_no` | varchar(40) | 是 | `FCL{yyyyMMdd}{6 位}`，`UNIQUE(tenant_id, calc_no)` |
| `direction` | varchar(16) | 是 | `CUSTOMER`/`CARRIER` |
| `order_id` / `shipment_id` | char(26) | 是 | 只引用，不写订单/运单 |
| `dispatch_id` | char(26) | 否 | 里程与等待事实来源 |
| `party_id` / `party_name` | char(26)/varchar(128) | 是 | 客户或承运商 |
| `contract_id` | char(26) | 否 | |
| `legal_entity_id` | char(26) | 是 | |
| `rule_id` | char(26) | 是 | 命中规则 |
| `rule_version` | integer | 是 | 规则版本快照（重算依据） |
| `rate_snapshot` | jsonb | 是 | 命中档位、单价、起步价、附加费参数快照 |
| `input_snapshot` | jsonb | 是 | 实重、体积、计费重量、里程、等待分钟、装卸次数、温控标记 |
| `bill_date` | date | 是 | 计费业务日（决定规则生效与账期） |
| `actual_weight_kg` / `volume_m3` | numeric(20,4) | 是 | |
| `chargeable_weight_kg` | numeric(20,4) | 是 | 计费重量 |
| `distance_km` | numeric(12,2) | 否 | |
| `base_amount` | numeric(20,4) | 是 | 基础运费（含最低收费调整前） |
| `min_charge_adjust` | numeric(20,4) | 是 | 最低收费补差，默认 0 |
| `surcharge_amount` | numeric(20,4) | 是 | 附加费合计 |
| `discount_amount` | numeric(20,4) | 是 | 折扣（合同/人工），默认 0 |
| `untaxed_amount` | numeric(20,4) | 是 | 不含税合计 |
| `tax_rate` / `tax_amount` | numeric(8,6)/numeric(20,4) | 是 | |
| `total_amount` | numeric(20,4) | 是 | 价税合计（= 明细合计） |
| `currency` | char(3) | 是 | |
| `status` | varchar(16) | 是 | 见 §5.2 |
| `calc_source` | varchar(24) | 是 | `SHIPMENT_DELIVERED`/`MANUAL`/`BATCH`/`RECON_ADJUST` |
| `confirmed_at` / `confirmed_by` | timestamptz/char(26) | 否 | |
| `void_reason` | varchar(200) | 否 | |

唯一：`UNIQUE(tenant_id, calc_no)`；`UNIQUE(tenant_id, shipment_id, direction) WHERE status <> 'VOID'`（防重复计费）；`INDEX(tenant_id, bill_date, status)`。

### 6.5 `scm_freight_calc_line`（计费明细）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `calc_id` | char(26) | 是 | |
| `seq` | integer | 是 | `UNIQUE(tenant_id, calc_id, seq)` |
| `line_type` | varchar(24) | 是 | `BASE`/`MIN_CHARGE_ADJUST`/`SURCHARGE_FUEL`/`SURCHARGE_WAITING`/`SURCHARGE_LOADING`/`SURCHARGE_MULTI_STOP`/`SURCHARGE_TEMP`/`DISCOUNT`/`ADJUSTMENT`/`TAX`/`ROUNDING_DIFF` |
| `surcharge_id` | char(26) | 否 | 附加费规则引用 |
| `description` | varchar(200) | 是 | 中文可读说明 |
| `quantity` / `unit` | numeric(20,4)/varchar(16) | 否 | 数量与单位（kg/m³/km/h/次） |
| `unit_price` | numeric(20,6) | 否 | |
| `rate` | numeric(20,6) | 否 | 比例型附加费使用 |
| `amount` | numeric(20,4) | 是 | 行金额（2 位，含符号） |
| `formula` | varchar(300) | 是 | 计算式文本，如 `5000.0000kg × 0.520000 = 2600.00` |
| `is_taxable` | boolean | 是 | |

### 6.6 `scm_freight_recon`（对账单）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `frc_` 前缀 |
| `recon_no` | varchar(40) | 是 | `FRC{yyyyMMdd}{6 位}`，`UNIQUE(tenant_id, recon_no)` |
| `direction` | varchar(16) | 是 | `CUSTOMER`/`CARRIER` |
| `party_id` / `party_name` | char(26)/varchar(128) | 是 | |
| `legal_entity_id` | char(26) | 是 | |
| `period_start` / `period_end` | date | 是 | 账期，`>=` 校验 |
| `currency` | char(3) | 是 | |
| `line_count` / `matched_count` / `diff_count` | integer | 是 | |
| `our_amount` / `party_amount` | numeric(20,4) | 是 | 双方合计 |
| `variance_amount` | numeric(20,4) | 是 | Σ|差异| |
| `variance_rate` | numeric(8,6) | 是 | `variance_amount / our_amount` |
| `write_off_amount` | numeric(20,4) | 是 | 核销合计 |
| `status` | varchar(16) | 是 | 见 §5.3 |
| `post_status` | varchar(24) | 是 | `NOT_POSTED/PENDING/POSTED/FAILED`（抛账子态） |
| `ar_ref` / `ap_ref` | varchar(64) | 否 | FIN 应收/应付单号 |
| `settlement_id` | char(26) | 否 | SCM-04 结算单引用（承运商方向） |
| `import_batch_id` | varchar(64) | 否 | 对方账单导入批次 |
| `confirmed_at` / `confirmed_by` | timestamptz/char(26) | 否 | |
| `dispute_reason` | varchar(500) | 否 | |

### 6.7 `scm_freight_recon_line`（对账明细）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `recon_id` | char(26) | 是 | |
| `calc_id` / `shipment_id` / `shipment_no` | char(26) | 否 | 我方计费单与运单 |
| `external_waybill_no` | varchar(64) | 否 | 对方单号 |
| `ship_date` | date | 否 | |
| `our_amount` / `party_amount` | numeric(20,4) | 是 | 单笔双方金额 |
| `diff_amount` | numeric(20,4) | 是 | `party_amount - our_amount` |
| `diff_type` | varchar(24) | 是 | 见 §3.4 表 |
| `resolution` | varchar(24) | 是 | `OPEN/ACCEPTED_PARTY/ADJUSTED_PARTY/WRITTEN_OFF/REJECTED/HOLD` |
| `resolution_note` | varchar(300) | 否 | 处理说明（必填于非 `OPEN`） |
| `attachment_refs` | jsonb | 否 | 证据附件（磅单、等待记录）引用 |
| `resolved_by` / `resolved_at` | char(26)/timestamptz | 否 | |

唯一：`UNIQUE(tenant_id, recon_id, shipment_no)`；`INDEX(tenant_id, recon_id, resolution)`。

### 6.8 SoR 归属

| 数据 | SoR | 本模块行为 |
| --- | --- | --- |
| 计费规则、费率、附加费 | 本模块 | 唯一写入方，版本化 |
| 计费单与明细 | 本模块 | 唯一写入方 |
| 对账单与差异 | 本模块 | 唯一写入方 |
| 运费结算汇总 | SCM-04 `scm_freight_settlement` | 只调用其 API 生成/确认 |
| 应收、应付、发票、税 | FIN | 只调用 API，不写入 |
| 运单金额快照 | SCM-04 `scm_shipment.freight_amount` | 通过 SCM-04 兼容端点写入，非直写 |

---

## 7 REST API

### 7.1 端点表

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/api/scm/freight/calculate` | `scm:freight:calc` | 必填（正式计费） | 试算/正式计费（`dryRun`） |
| GET | `/api/scm/freight/rules` | `scm:freight:read` | — | 规则列表（方向/主体/线路/状态/生效日） |
| POST | `/api/scm/freight/rules` | `scm:freight:rule:write` | 必填 | 新建规则（`DRAFT`） |
| GET | `/api/scm/freight/rules/{id}` | `scm:freight:read` | — | 规则详情（含费率与附加费） |
| PUT | `/api/scm/freight/rules/{id}` | `scm:freight:rule:write` | — | 编辑（仅 `DRAFT`） |
| POST | `/api/scm/freight/rules/{id}/rates` | `scm:freight:rule:write` | 必填 | 维护费率行（整组替换） |
| POST | `/api/scm/freight/rules/{id}/surcharges` | `scm:freight:rule:write` | 必填 | 维护附加费（整组替换） |
| POST | `/api/scm/freight/rules/{id}/publish` | `scm:freight:rule:write` | 必填 | 发布（生成 `rule_version`） |
| POST | `/api/scm/freight/rules/{id}/supersede` | `scm:freight:rule:write` | 必填 | 替代（需 `replacedByRuleId`） |
| GET | `/api/scm/freight/calcs` | `scm:freight:read` | — | 计费单分页（账期/主体/状态） |
| GET | `/api/scm/freight/calcs/{id}/breakdown` | `scm:freight:read` | — | 明细下钻（规则快照 + 公式） |
| POST | `/api/scm/freight/calcs/{id}/confirm` | `scm:freight:calc` | 必填 | 确认计费单 |
| POST | `/api/scm/freight/calcs/{id}/adjust` | `scm:freight:calc` | 必填 | 人工调整（需原因） |
| POST | `/api/scm/freight/calcs/{id}/void` | `scm:freight:reconcile` | 必填 | 作废（需原因，保留原值） |
| POST | `/api/scm/freight/calcs/batch` | `scm:freight:calc` | 必填 | 批量计费（异步任务） |
| GET | `/api/scm/freight/reconciliations` | `scm:freight:read` | — | 对账单分页 |
| POST | `/api/scm/freight/reconciliations` | `scm:freight:reconcile` | 必填 | 建对账单并生成/匹配明细 |
| GET | `/api/scm/freight/reconciliations/{id}` | `scm:freight:read` | — | 对账单详情（含差异行与统计） |
| POST | `/api/scm/freight/reconciliations/{id}/lines/{lineId}/resolve` | `scm:freight:reconcile` | 必填 | 差异处理 |
| POST | `/api/scm/freight/reconciliations/{id}/confirm` | `scm:freight:reconcile` | 必填 | 确认并抛账（FIN/SCM-04） |
| POST | `/open/v1/scm/freight/calc` | scope `scm.freight.calc` | 必填 | 开放试算（客户/承运商自助估价） |

### 7.2 计费请求/响应

请求（正式计费）：

```json
{
  "shipmentId": "shp_01J9S1",
  "direction": "CARRIER",
  "dryRun": false,
  "billDate": "2026-12-21",
  "distanceKm": 186.7,
  "waitingMinutes": 45,
  "loadingStops": 2,
  "tempControlled": true
}
```

响应：

```json
{
  "calcId": "fcl_01J9FCL01",
  "calcNo": "FCL20261221000031",
  "status": "DRAFT",
  "direction": "CARRIER",
  "ruleId": "frr_01J9RR",
  "ruleVersion": 3,
  "input": {
    "actualWeightKg": 5000.0000,
    "volumeM3": 19.2000,
    "volumeWeightKg": 3206.4000,
    "chargeableWeightKg": 5000.0000,
    "distanceKm": 186.7,
    "waitingMinutes": 45
  },
  "amounts": {
    "baseAmount": 2600.0000,
    "minChargeAdjust": 0.0000,
    "surchargeAmount": 186.7000,
    "discountAmount": 0.0000,
    "untaxedAmount": 2786.7000,
    "taxRate": 0.090000,
    "taxAmount": 250.8000,
    "totalAmount": 3037.5000,
    "currency": "CNY"
  },
  "breakdownUrl": "/api/scm/freight/calcs/fcl_01J9FCL01/breakdown"
}
```

### 7.3 明细下钻响应（节选）

```json
{
  "calcNo": "FCL20261221000031",
  "rule": { "ruleCode": "CAR-3PL-2026", "ruleVersion": 3, "freightMode": "BY_VOLUME_WEIGHT", "stairMode": "PROGRESSIVE", "volumeWeightRatio": 167 },
  "lines": [
    { "seq": 1, "lineType": "BASE", "description": "基础运费 0-5000kg 档", "quantity": 5000.0, "unit": "KG", "unitPrice": 0.52, "amount": 2600.0, "formula": "5000.0000kg × 0.520000 元/kg = 2600.00" },
    { "seq": 2, "lineType": "SURCHARGE_FUEL", "description": "燃油附加费 4%", "rate": 0.04, "amount": 104.0, "formula": "2600.00 × 4% = 104.00" },
    { "seq": 3, "lineType": "SURCHARGE_WAITING", "description": "等待费 45 分钟（免 30 分钟）", "quantity": 0.25, "unit": "H", "unitPrice": 320.0, "amount": 80.0, "formula": "(45-30)/60 h × 320.00 元/h = 80.00" },
    { "seq": 4, "lineType": "SURCHARGE_LOADING", "description": "装卸费 2 点 × 25 元", "quantity": 2, "unit": "STOP", "unitPrice": 25.0, "amount": 50.0, "formula": "2 × 25.00 = 50.00" },
    { "seq": 5, "lineType": "SURCHARGE_TEMP", "description": "冷藏车型加价 30 元/趟", "amount": 30.0, "formula": "固定 30.00" },
    { "seq": 6, "lineType": "TAX", "description": "增值税 9%", "rate": 0.09, "amount": 250.8, "formula": "2786.70 × 9% = 250.80" },
    { "seq": 7, "lineType": "ROUNDING_DIFF", "description": "尾差分配", "amount": 0.0, "formula": "无尾差" }
  ],
  "totals": { "linesSum": 3037.5, "totalAmount": 3037.5, "balanced": true }
}
```

### 7.4 对账确认请求

```json
{
  "confirmNote": "2026-11 账期承运商对账，差异 3 笔已核销",
  "postToFinance": true,
  "version": 4
}
```

响应：

```json
{
  "reconId": "frc_01J9FRC01",
  "reconNo": "FRC20261201000002",
  "status": "CONFIRMED",
  "postStatus": "POSTED",
  "varianceAmount": 128.4,
  "varianceRate": 0.0031,
  "settlementId": "fst_01J9ST1",
  "apRef": "AP-202612-0031",
  "confirmedAt": "2026-12-21T06:12:00Z",
  "version": 5
}
```

### 7.5 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL230131` | 400 | 计费参数非法（重量体积为 0、里程缺失、币种不一致） |
| `FL230132` | 400 | 计费规则非法（阶梯空档/重叠、负价、比例越界） |
| `FL230231` | 409 | 计费单/规则状态不允许（已确认重算、已发布编辑、作废恢复） |
| `FL230232` | 409 | 规则编码重复或生效期重叠 |
| `FL230233` | 409 | 对账单已确认不可修改、差异行终态回退 |
| `FL230234` | 409 | 对账存在未处理差异，不可确认 |
| `FL230331` | 409 | 计费单/对账单乐观锁或唯一键冲突（并发计费） |
| `FL230431` | 403 | 越权（跨法人对账、职责分离冲突、超阈值未复核） |
| `FL230531` | 404 | 计费单/规则/对账单/差异行不存在 |
| `FL230631` | 422 | 无生效计费规则、订单计费方式与规则不匹配、合同缺失 |
| `FL230731` | 503 | FIN 应收/应付/发票或 SCM-04 结算不可用（已确认待抛账，可重试） |
| `FL230831` | 429 | 批量计费/对账任务队列满或触发限流 |

---

## 8 领域事件

| 事件 type | 触发时机 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.scm.freight.calculated.v1` | 计费单生成或重新计算 | `calcId`、`calcNo`、`direction`、`orderId`、`shipmentId`、`partyId`、`ruleId`、`ruleVersion`、`chargeableWeightKg`、`distanceKm`、`untaxedAmount`、`taxAmount`、`totalAmount`、`currency`、`billDate`、`revision`、`effectiveAt` | FIN 应收/应付（预校验）、SCM-04 结算、BI-V01、CRM 客户账单预览 | 新增待登记（蓝图已列） |
| `fl.scm.freight.rule.changed.v1` | 规则发布/停用/替代 | `ruleId`、`ruleCode`、`ruleVersion`、`changeType`（`PUBLISHED`/`DISABLED`/`SUPERSEDED`）、`direction`、`partyId`、`laneId`、`freightMode`、`effectiveFrom`、`diff`、`publishedBy`、`revision`、`effectiveAt` | SCM-V01a（试算规则刷新）、FIN（报价一致性）、审计中心、BI-V01 | 新增待登记（蓝图已列） |
| `fl.scm.freight.reconciled.v1` | 对账确认成功 | `reconId`、`reconNo`、`direction`、`partyId`、`periodStart`、`periodEnd`、`lineCount`、`matchedCount`、`diffCount`、`ourAmount`、`partyAmount`、`varianceAmount`、`varianceRate`、`writeOffAmount`、`arRef`/`apRef`、`revision`、`effectiveAt` | FIN 应收/应付（若异步抛账）、SCM-V01a（订单 `CLOSED`）、BI-V01、CRM | **新增**（蓝图未列，需登记） |
| `fl.scm.freight.calc.confirmed.v1` | 计费单确认 | `calcId`、`shipmentId`、`totalAmount`、`confirmedAt`、`revision`、`effectiveAt` | SCM-04（结算行汇总）、BI-V01 | 新增待登记 |
| `fl.scm.shipment.delivered.v1` | **复用既有** | `shipmentId`、`deliveredAt`、`revision` | 本模块（触发单票计费） | 已登记 |
| `fl.scm.tms.trip.completed.v1` | **复用**（V01b） | `dispatchId`、`actualDistanceKm`、`waitingMinutes`、`revision` | 本模块（里程与等待事实来源） | 新增待登记 |
| `fl.grc.contract.signed.v1` | **复用既有**（GRC） | `contractId`、`partyId`、`effectiveFrom` | 本模块（提醒建立/更新计费规则） | 已登记 |

规则：

1. 计费事件必须携带 `ruleId + ruleVersion`，消费方据此判断是否需要回溯重算；不允许只带金额。
2. 幂等：`calcId + revision`；对账事件以 `reconNo` 为业务幂等键，FIN 抛账重复消费只做状态同步不重复建单。
3. `effectiveAt`：计费与对账均为 `bill_date`/`period_end` 的业务时点（UTC 0 点），与 `occurredAt` 分离；补算历史账期时 `effectiveAt` 必须落在账期内，否则消费方丢弃并记告警。
4. 抛账失败不阻塞事件：`freight.reconciled` 在确认时发布，`postStatus` 通过 `POST` 重试与查询接口跟踪；FIN 侧以 `arRef/apRef` 反查最终状态。
5. 金额精度：payload 金额为 4 位小数字符串或数字，消费方以 `BigDecimal` 解析，禁止浮点累加。

---

## 9 页面清单

应用：`fl-scm-freight`，入口 `/apps/scm?tab=freight`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `freight_rule_list` | 计费规则 | `?tab=freight&pv=rules` | `scm:freight:read` | 筛选、复制为新版、发布、停用 | 空态、生效期冲突提示、无权限态 |
| `freight_rule_edit` | 规则编辑 | `?tab=freight&pv=rule-edit&id={id}` | `scm:freight:rule:write` | 阶梯可视化编辑、附加费配置、试算校验 | 阶梯空档/重叠报错、`PUBLISHED` 只读 |
| `freight_calc_list` | 计费单 | `?tab=freight&pv=calcs` | `scm:freight:read` | 批量计费、确认、作废、导出 | 空态、批量任务进行中、失败明细下载 |
| `freight_calc_detail` | 计费明细 | `?tab=freight&pv=calc-detail&id={id}` | `scm:freight:read` | 查看公式、调整、查看规则快照 | `balanced=false` 红标、调整留痕 |
| `freight_recon_list` | 对账单 | `?tab=freight&pv=recons` | `scm:freight:read` | 新建对账、导入对方账单、查看差异率 | 空态、账期非法提示 |
| `freight_recon_detail` | 对账明细 | `?tab=freight&pv=recon-detail&id={id}` | `scm:freight:reconcile` | 差异分类处理、批量核销、确认并抛账 | 未处理差异阻断确认、抛账失败横幅（可重试） |
| `freight_statement_print` | 对账单打印/导出 | 抽屉（`pv=statement`） | `scm:freight:read` | 导出 PDF、按客户/承运商模板 | 导出审计提示 |
| `freight_dashboard` | 运费看板 | `?tab=freight&pv=dashboard` | `scm:freight:read` | 运费收入/成本、差异率趋势、漏收预警 | 空态（数据延迟提示）、BI 未开通降级 |

页面要求：计费明细必须「金额可点开看公式」，每行展示 `quantity × unitPrice = amount`；对账页默认按 `diffType` 分组，差异率与差异金额双列展示；确认按钮在有未处理差异时禁用并给出原因（`FL230234`）。

---

## 10 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 规则 `BY_VOLUME_WEIGHT`，比值 167，实重 5000kg、体积 19.2m³ | 计费 | 体积重 3206.4kg，计费重量取 5000kg，基础运费按 5000kg 档计算 |
| A2 | 同上但实重 2000kg、体积 19.2m³ | 计费 | 计费重量取 3206.4kg（体积重），明细 `formula` 体现取大逻辑 |
| A3 | 累进阶梯：0-1000 单价 1.0，1000-5000 单价 0.8 | 计费重量 5000kg | 基础运费 = 1000×1.0 + 4000×0.8 = 4200.00 |
| A4 | 同上但 `stairMode=FLAT` | 计费重量 5000kg | 基础运费 = 5000×0.8 = 4000.00 |
| A5 | 基础运费 80 元，`minCharge=120` | 计费 | 生成 `MIN_CHARGE_ADJUST` 行 +40.00，不含税合计含该调整 |
| A6 | 等待 45min、免等待 30min、单价 320 元/h | 计费 | 附加费 80.00，`formula` 为 `(45-30)/60 × 320.00` |
| A7 | 任一计费单 | 计算后校验 | `Σ line.amount = totalAmount`（差额 0.00），`balanced=true`；构造 3 行 × 0.005 尾差时尾差落在最大金额行 |
| A8 | 无任何生效规则 | 计费 | 返回 `FL230631`，不生成计费单，不静默使用默认价 |
| A9 | 同一运单已 `CONFIRMED` 计费单 | 再次计费 | 返回已有计费单，不产生第二条（唯一约束兜底） |
| A10 | 20 并发对同一运单计费 | 并发提交 | 仅 1 条 `CONFIRMED`，其余返回已有单或 `FL230331` |
| A11 | 规则 `PUBLISHED` | 编辑并发布新版 | 旧版 `SUPERSEDED`，历史计费单按 `ruleVersion` 重算结果一致（误差 0） |
| A12 | 同组合两条规则生效期相交 | 发布第二条 | 拒绝 `FL230232` |
| A13 | 对账单 120 单，3 单金额差 50 元，1 单对方缺失 | 打开详情 | 差异率 = 200/核定总额，差异按 `AMOUNT_DIFF`/`MISSING_IN_PARTY` 分类 |
| A14 | 对账存在 1 条 `HOLD` 差异 | 点确认 | 拒绝 `FL230234`，对账单仍 `CONFIRMING` |
| A15 | 差异全部处理完毕，FIN 可用 | 确认 | 对账单 `CONFIRMED`、`postStatus=POSTED`，生成应收/应付单号，`freight.reconciled` 事件 3s 内可见 |
| A16 | FIN 返回 503 | 确认 | 对账单 `CONFIRMED` + `postStatus=PENDING`，返回 `FL230731`；重试成功后不重复生成应收 |
| A17 | 规则发布人 A、确认人 A | 确认对账 | 拒绝 `FL230431`（职责分离） |
| A18 | 30 天真实账单（1.2 万单） | 对账 | 差异率 ≤ 1%，每笔差异可下钻到计费公式与规则版本 |
| A19 | 单笔计费 8 万元（阈值 5 万） | 确认计费单 | 需第二人复核，单人会签返回 `FL230431` |
| A20 | 跨法人会计 | 确认他法人对账单 | `403 / FL230431`，审计留痕 |

---

## 11 依赖关系

### 11.1 业务单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| P2-11 物流与运输（SCM-04，宿主） | 结算汇总、运单金额快照 | **阻断**：无运单无计费对象 |
| P1-3 应收 | 客户对账抛应收 | 降级：对账可确认但 `postStatus=FAILED`，人工导出后手工入账 |
| P1-4 应付 | 承运商对账抛应付 | 同上 |
| P1-6 税务与发票 | 税码、税率、开票 | 降级：税码手工维护在规则中，`e-invoice` 不开票只登记 |
| P0-6 合同（GRC） | 计费依据与账期 | 降级：`contract_id` 可空，规则仍需填写依据说明 |
| SCM-V01a / V01b / V02 | 重量体积、里程、等待、温控事实 | 降级：里程与等待可手工录入，但「轨迹—趟次—计费」同源校验失效，需在验收中标注 |
| BI-V01 | 运费数据集与差异率趋势 | 不阻断 |

### 11.2 `extension.yaml` 片段

```yaml
code: SCM-V03
name: 运费计费与对账
version: 1.0.0
host_domain: SCM
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
requires_units: [P2-11, P1-3, P1-4]
requires_extensions: []
optional_connectors: [e-invoice]
entities: [scm_freight_rule, scm_freight_rate, scm_freight_calc, scm_freight_calc_line, scm_freight_surcharge, scm_freight_recon, scm_freight_recon_line]
apis:
  - POST /api/scm/freight/calculate
  - POST /api/scm/freight/rules
  - GET /api/scm/freight/calcs/{id}/breakdown
  - POST /api/scm/freight/reconciliations
  - POST /api/scm/freight/reconciliations/{id}/confirm
  - POST /open/v1/scm/freight/calc
events: [fl.scm.freight.calculated.v1, fl.scm.freight.rule.changed.v1, fl.scm.freight.reconciled.v1, fl.scm.freight.calc.confirmed.v1]
permissions: [scm:freight:read, scm:freight:calc, scm:freight:rule:write, scm:freight:reconcile]
feature_flags:
  - { key: scm.freight.volume_weight_ratio, default: "167" }
  - { key: scm.freight.rounding_mode, default: "HALF_UP" }
  - { key: scm.freight.write_off_max_amount, default: "1" }
  - { key: scm.freight.write_off_max_rate, default: "0.005" }
  - { key: scm.freight.confirm_amount_threshold, default: "50000" }
  - { key: scm.freight.batch_max_size, default: "500" }
  - { key: scm.freight.variance_target_rate, default: "0.01" }
data_scope_dimensions: [legal_entity]
```

### 11.3 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | 4 个权限码已登记；P1-3/P1-4 已开通或标记降级 | 终止（降级需显式标记） |
| `RESOLVE_EXTENSIONS` | 宿主 SCM 版本区间；不强制依赖 V01a/V01b（支持 `BOUNDARY` 模式独立安装） | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 建 7 张表（含唯一约束、命中索引） | 回滚 |
| `BOOTSTRAP_MASTER_DATA` | 导入税码映射、附加费模板、样例客户/承运商各 1 套规则（含累进阶梯与燃油附加） | 回滚 |
| `APPLY_DATA_SCOPE` | 按 `legal_entity` 下发 | 回滚 |
| `BIND_CONNECTORS` | `e-invoice` 可选 | 可跳过（手工登记票号） |
| `VERIFY_CAPABILITIES` | `freight.billing` 健康检查：试算→正式计费→明细平衡→沙箱对账确认（不抛账） | 阻断激活 |

### 11.4 连接器与降级

| 连接器 | 认证级别 | 用途 | 不可用时 |
| --- | --- | --- | --- |
| `e-invoice` | C2 | 运费发票开具、查验、红冲 | 手工登记票号与金额，税额按规则计算；不对账阻断 |
| `tms-vendor` | C2 | 外协运单与账单同步 | 对方账单手工导入 Excel（模板校验必填列），差异仍可比对 |

### 11.5 数据范围

`legal_entity` 为强制维度：计费规则、计费单、对账单均落法人，跨法人查询返回 `FL230431`；`region`/`site` 只用于看板聚合，不参与金额计算。对账确认需 `legal_entity` 范围内且具备 `scm:freight:reconcile`；RLS 兜底策略见 `00-common-contract.md` §7.2。
