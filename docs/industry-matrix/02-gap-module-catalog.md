# 02 · 缺口模块目录

> 目的：把 10 个套件 `gaps.md` 中的行业缺口，收敛为**可立项、可估算、可进入套件**的模块目录。
> 规模：**56 个模块**（10 个现有业务域 42 个 + 垂直新域 10 个 + 平台 4 个），其中 P0 27 个、P1 26 个、P2 3 个。
> 边界：全部为规划项；实体名、API 路径、事件名为**契约建议**，落地时须按 03 的命名规范评审后写入 `ecosystem/contracts`。

---

## 0. 编排说明

### 0.1 为什么不是「10 个域装下所有模块」

HIS/EMR、教务/学籍这类能力，拥有**独立的 SoR、独立的生命周期、独立的合规要求**，硬塞进现有域会造成两类问题：一是内核表被行业字段污染，二是行业版本无法独立发布。因此目录分三层：

| 层 | 数量 | 编号 | 特征 |
| --- | --- | --- | --- |
| 10 个现有业务域的垂直扩展 | 42 | `FIN-Vxx`、`HCM-Vxx`、`SCM-Vxx`、`CRM-Vxx`、`PM-Vxx`、`MOM-Vxx`、`EAM-Vxx`、`GRC-Vxx`、`OAC-Vxx`、`BI-Vxx` | 复用宿主域的 SoR 与主数据，只新增行业实体/接口/事件 |
| 垂直新域 | 10 | `CLN-Vxx`（临床）、`EDU-Vxx`（教务） | 独立服务、独立库、独立发布，经 API/事件与现有域协作 |
| 平台能力 | 4 | `PLT-Vxx` | 套件安装、数据范围、数据分级、连接器；不属任何业务域 |

### 0.2 交付形态

| 形态 | 含义 | 代码边界 | 版本节奏 |
| --- | --- | --- | --- |
| **扩展包**（EXT） | 挂在宿主域内的插件模块 | 新增表/接口/事件，**不 ALTER 内核表**；可共用宿主库 schema | 跟随宿主域小版本 |
| **独立域**（DOM） | 新 `backend/domains/{code}` 服务 | 独立库、独立 API、独立事件；不直连他域库 | 独立主版本 |
| **连接器优先**（CON） | 以 iPaaS 连接器对接第三方事实标准 | 不复制业务逻辑，只做协议/映射/同步 | 连接器独立版本 |
| **平台**（PLT） | 中台/平台能力 | 改动平台服务，需 ADR | 平台版本 |

### 0.3 优先级

- **P0**：不交付则对应行业的**核心闭环不可售**，售前必须声明边界。
- **P1**：影响竞争力与实施效率，可在 MVP 后 1-2 个版本补齐。
- **P2**：体验、集成深度或监管长尾，按客户项目触发。

### 0.4 工作量口径

以「1 名后端 + 1 名前端 + 0.5 名测试」的成熟小组为基准，含设计、开发、单测、联调、文档，**不含**第三方认证、等保测评、客户现场实施。单位：人周。

| 档位 | 区间 | 典型模块 |
| --- | --- | --- |
| S | 3-4 | 单实体、单流程、无复杂算法 |
| M | 5-8 | 多实体、状态机、跨 1-2 个域 |
| L | 9-14 | 多域联动、算法/规则引擎、复杂对账 |
| XL | 15+ | 独立域全栈 + 行业合规（本目录暂不设 XL，拆为多个 L） |

### 0.5 模块与单元的依赖表达

「依赖单元」列使用 01 的交付码（如 `P1-3`），官方码对照见 [01-unit-industry-matrix.md](01-unit-industry-matrix.md) §2。依赖含义：**模块运行所需的最小已开通单元**，不是代码依赖；模块只能通过 API/事件使用这些单元，禁止跨库。

---

## 1. FIN 财务（7 个）

### FIN-V01 医保结算与 DRG/DIP

`P0`｜`EXT（FIN）`｜`L / 10-12 人周`｜适用：医疗健康

- **职责**：收费项目与医保目录映射、医保结算清单、DRG/DIP 分组与付费模拟、医保申报与回款、患者自费/商保拆分、医保差异分析与科室分摊。
- **核心实体**：`fin_med_item`（收费项目）、`fin_med_insurance_catalog`（医保目录）、`fin_med_settlement`（结算单）、`fin_med_drg_group`（病种分组）、`fin_med_claim`（医保申报）、`fin_med_receipt`（医保回款）。
- **API**：`POST /api/fin/medical/settlements`；`POST /api/fin/medical/claims`；`GET /api/fin/medical/drg/simulate`；`POST /api/fin/medical/claims/{id}/reconcile`。
- **事件**：`fl.fin.medical.settlement.confirmed.v1`、`fl.fin.medical.claim.submitted.v1`、`fl.fin.medical.claim.reconciled.v1`。
- **依赖单元**：`P1-3` 应收、`P1-4` 应付、`P0-4` 总账、`CLN-V02` 挂号就诊、`CLN-V03` 医嘱。
- **对应缺口**：healthcare G-03；01 医疗×应收缺失格。

### FIN-V02 教育收费与退费

`P0`｜`EXT（FIN）`｜`L / 8-10 人周`｜适用：教育

- **职责**：收费项目/标准/学期、批量账单与扣款、减免与奖助、退费审批、财政票据、欠费催缴、学费收入确认与坏账。
- **核心实体**：`fin_edu_fee_item`、`fin_edu_bill`、`fin_edu_payment`、`fin_edu_refund`、`fin_edu_reduction`。
- **API**：`POST /api/fin/education/bills/batch`；`POST /api/fin/education/payments`；`POST /api/fin/education/refunds`；`GET /api/fin/education/arrears`。
- **事件**：`fl.fin.education.bill.issued.v1`、`fl.fin.education.payment.received.v1`、`fl.fin.education.refund.approved.v1`。
- **依赖单元**：`P1-3` 应收、`P0-4` 总账、`P1-6` 税务、`EDU-V02` 学籍。
- **对应缺口**：education G-03；01 教育×应收缺失格。

### FIN-V03 长期股权投资

`P0`｜`EXT（FIN）`｜`M / 5-6 人周`｜适用：集团控股

- **职责**：投资台账、成本法/权益法核算、投资收益结转、处置损益、减值准备、与被投资单位报表联动。
- **核心实体**：`fin_lti_investment`、`fin_lti_equity_method`、`fin_lti_income`、`fin_lti_disposal`、`fin_lti_impairment`。
- **API**：`POST /api/fin/lti/investments`；`POST /api/fin/lti/investments/{id}/income`；`POST /api/fin/lti/investments/{id}/dispose`。
- **事件**：`fl.fin.lti.investment.created.v1`、`fl.fin.lti.income.recognized.v1`、`fl.fin.lti.disposal.completed.v1`。
- **依赖单元**：`P0-4` 总账、`P2-08` 集团合并、`P1-15` 投资项目立项。
- **对应缺口**：holding-group G-01。

### FIN-V04 多维合并与自动抵消

`P0`｜`EXT（FIN）`｜`L / 10-12 人周`｜适用：集团控股

- **职责**：板块/区域/币种多维合并、内部交易自动配对、抵消模板、外币折算差额、合并工作底稿与三表、合并批次留痕。
- **核心实体**：`fin_cons_dimension`、`fin_cons_internal_pair`、`fin_cons_elimination_template`、`fin_cons_worksheet`、`fin_cons_fx_translation`。
- **API**：`POST /api/fin/consolidation/runs`；`GET /api/fin/consolidation/runs/{id}/worksheet`；`POST /api/fin/consolidation/internal/auto-match`。
- **事件**：`fl.fin.consolidation.run.completed.v1`、`fl.fin.consolidation.elimination.posted.v1`。
- **依赖单元**：`P2-08` 集团合并、`P0-4` 总账、`P1-3` 应收、`P1-4` 应付、`P1-6` 税务。
- **对应缺口**：holding-group G-02。

### FIN-V05 专业服务 WIP 与收入成本配比

`P1`｜`EXT（FIN）`｜`M / 4-5 人周`｜适用：专业服务

- **职责**：WIP 归集、完工百分比/里程碑收入、未开票收入、成本配比、WIP 结转与减值、项目毛利还原。
- **核心实体**：`fin_ps_wip`、`fin_ps_revenue_schedule`、`fin_ps_cost_allocation`、`fin_ps_unbilled`。
- **API**：`POST /api/fin/ps/wip/accrue`；`POST /api/fin/ps/revenue/recognize`；`GET /api/fin/ps/wip/aging`。
- **事件**：`fl.fin.ps.wip.accrued.v1`、`fl.fin.ps.revenue.recognized.v1`。
- **依赖单元**：`P1-17` 项目成本收入、`P1-3` 应收、`P0-4` 总账、`PM-V03` 计费引擎。
- **对应缺口**：professional-services G-05。

### FIN-V06 资金池内部计价与内部结算

`P1`｜`EXT（FIN）`｜`M / 5-6 人周`｜适用：集团控股

- **职责**：资金归集、内部存款/贷款、内部计息、内部结算单、与法人往来对账、资金池头寸与收益分配。
- **核心实体**：`fin_cash_pool`、`fin_cash_pool_rate`、`fin_internal_loan`、`fin_internal_settlement`。
- **API**：`POST /api/fin/treasury/pool/settlements`；`POST /api/fin/treasury/pool/interest/accrue`；`GET /api/fin/treasury/pool/positions`。
- **事件**：`fl.fin.treasury.pool.settled.v1`、`fl.fin.treasury.interest.accrued.v1`。
- **依赖单元**：`P2-07` 资金与银企、`P0-4` 总账、`P1-3` 应收、`P1-4` 应付。
- **对应缺口**：holding-group G-04。

### FIN-V07 零售聚合支付与门店对账

`P1`｜`EXT（FIN）`｜`M / 4-6 人周`｜适用：零售连锁

- **职责**：微信/支付宝/银行卡/现金聚合支付、门店日结、平台账单对账、手续费、长短款与差异处理。
- **核心实体**：`fin_retail_payment`、`fin_retail_store_dayclose`、`fin_retail_channel_bill`、`fin_retail_recon_diff`。
- **API**：`POST /api/fin/retail/payments`；`POST /api/fin/retail/dayclose`；`POST /api/fin/retail/reconcile`。
- **事件**：`fl.fin.retail.payment.received.v1`、`fl.fin.retail.dayclose.completed.v1`、`fl.fin.retail.recon.diff.raised.v1`。
- **依赖单元**：`P1-3` 应收、`P0-4` 总账、`CRM-V01` POS、`CRM-V02` 全渠道订单。
- **对应缺口**：retail-chain G-01（支付与对账部分）。

---

## 2. HCM 人力（3 个）

### HCM-V01 劳务实名制与闸机考勤

`P0`｜`EXT（HCM）`｜`M / 4-6 人周`｜适用：建筑工程

- **职责**：劳务人员实名登记、班组、劳动合同/安全协议、闸机/人脸考勤、进退场、工资专户代发清单、与项目/分包关联。
- **核心实体**：`hcm_labor_worker`、`hcm_labor_team`、`hcm_labor_gate_device`、`hcm_labor_attendance`、`hcm_labor_exit`。
- **API**：`POST /api/hcm/labor/workers`；`POST /api/hcm/labor/attendance/import`；`GET /api/hcm/labor/payroll-list`。
- **事件**：`fl.hcm.labor.worker.registered.v1`、`fl.hcm.labor.attendance.synced.v1`、`fl.hcm.labor.worker.exited.v1`。
- **依赖单元**：`P0-2` 组织人事、`P0-3` 考勤、`P0-7` 薪酬、`P0-6` 合同。
- **对应缺口**：construction G-02；01 建筑×考勤缺失格。

### HCM-V02 执业资质与继续教育学分

`P1`｜`EXT（HCM）`｜`S / 3-4 人周`｜适用：医疗健康、教育、物流运输

- **职责**：医师/护士/教师/司机执业资质档案、有效期预警、继续教育学分、资质与排班/派工校验、到期提醒。
- **核心实体**：`hcm_practice_certificate`、`hcm_practice_credit`、`hcm_practice_requirement`、`hcm_practice_alert`。
- **API**：`POST /api/hcm/practice/certificates`；`GET /api/hcm/practice/expiring`；`POST /api/hcm/practice/credits`。
- **事件**：`fl.hcm.practice.certificate.expiring.v1`、`fl.hcm.practice.credit.earned.v1`。
- **依赖单元**：`P0-2` 组织人事、`P2-15` 培训与学习、`P1-1` 招聘。
- **对应缺口**：healthcare 运营边界、education 师资、logistics G-09（资质校验）。

### HCM-V03 多业态计薪（计件/提成/趟次）

`P1`｜`EXT（HCM）`｜`M / 4-5 人周`｜适用：制造、零售、物流

- **职责**：计件工资、门店提成、司机趟次/油耗、项目奖金、公式配置、算薪项目扩展、与考勤/产量/运单数据联动。
- **核心实体**：`hcm_pay_scheme`、`hcm_pay_piece_rate`、`hcm_pay_commission_rule`、`hcm_pay_trip_record`。
- **API**：`POST /api/hcm/payroll/schemes`；`POST /api/hcm/payroll/variable/calculate`。
- **事件**：`fl.hcm.payroll.variable.calculated.v1`。
- **依赖单元**：`P0-7` 薪酬、`P1-2` 绩效、`MOM-V01` 成本、`CRM-V01` POS、`SCM-V01` TMS。
- **对应缺口**：manufacturing 计件、retail-chain 提成、logistics 趟次（各 gaps.md 薪酬项）。

---

## 3. SCM 供应链（8 个）

### SCM-V01 TMS 运单与智能调度

`P0`｜`EXT（SCM）`｜`L / 10-12 人周`｜适用：物流运输

- **职责**：运输需求、智能调度与路径优化、司机排班、出车任务、车队管理、异常改派、多段运输、运力池。
- **核心实体**：`scm_tms_dispatch`、`scm_tms_route`、`scm_tms_driver_shift`、`scm_tms_vehicle`、`scm_tms_segment`。
- **API**：`POST /api/scm/tms/dispatches`；`POST /api/scm/tms/dispatches/{id}/assign`；`POST /api/scm/tms/routes/optimize`；`POST /api/scm/tms/dispatches/{id}/reassign`。
- **事件**：`fl.scm.tms.dispatch.confirmed.v1`、`fl.scm.tms.dispatch.reassigned.v1`、`fl.scm.tms.trip.started.v1`。
- **依赖单元**：`P2-11` 物流与运输、`P1-9` 库存、`P1-7` 供应商（承运商）、`P0-2` 组织。
- **对应缺口**：logistics G-01；01 物流×运输缺失格。

### SCM-V02 GPS 轨迹、电子围栏与冷链温控

`P0`｜`EXT（SCM）+ CON`｜`M / 6-8 人周`｜适用：物流运输

- **职责**：车联网/GPS 接入、实时轨迹、电子围栏、停留/偏航告警、冷链温度曲线、断链补传、司机 App 定位。
- **核心实体**：`scm_tms_position`、`scm_tms_geofence`、`scm_tms_alert`、`scm_tms_temperature`。
- **API**：`POST /api/scm/tms/telemetry`；`GET /api/scm/tms/shipments/{id}/track`；`POST /api/scm/tms/geofences`。
- **事件**：`fl.scm.tms.geofence.alert.v1`、`fl.scm.tms.temperature.excursion.v1`、`fl.scm.tms.track.updated.v1`。
- **依赖单元**：`P2-11` 物流与运输、`SCM-V01` TMS、`PLT-V04` 连接器。
- **对应缺口**：logistics G-02；01 物流×运输缺失格。

### SCM-V03 运费计费引擎

`P0`｜`EXT（SCM）`｜`M / 6-8 人周`｜适用：物流运输、商贸分销

- **职责**：计费规则（重货/泡货/体积重/阶梯价/最低收费/燃油/等待/装卸）、多计费方式、试算、结算行生成、差异追溯。
- **核心实体**：`scm_freight_rule`、`scm_freight_rate`、`scm_freight_calc`、`scm_freight_surcharge`。
- **API**：`POST /api/scm/freight/calculate`；`POST /api/scm/freight/rules`；`GET /api/scm/freight/calc/{id}/breakdown`。
- **事件**：`fl.scm.freight.calculated.v1`、`fl.scm.freight.rule.changed.v1`。
- **依赖单元**：`P2-11` 物流与运输、`P1-3` 应收、`P1-4` 应付。
- **对应缺口**：logistics G-03。

### SCM-V04 电子回单 POD 与影像归档

`P1`｜`EXT（SCM）+ CON`｜`S / 3-4 人周`｜适用：物流运输

- **职责**：移动签收、电子签名、拍照/影像、回单回收率、异常签收、回单归档与借阅。
- **核心实体**：`scm_pod_receipt`、`scm_pod_image`、`scm_pod_exception`。
- **API**：`POST /api/scm/pod/receipts`；`POST /api/scm/pod/receipts/{id}/images`；`GET /api/scm/pod/recovery-rate`。
- **事件**：`fl.scm.pod.signed.v1`、`fl.scm.pod.exception.raised.v1`。
- **依赖单元**：`P2-11` 物流与运输、`P1-21` 档案与知识、`PLT-V04` 连接器。
- **对应缺口**：logistics G-04。

### SCM-V05 批次效期、FEFO 与库存放行

`P0`｜`EXT（SCM）`｜`M / 5-6 人周`｜适用：流程制造、医疗健康

- **职责**：生产日期/有效期/复验期、FEFO 拣货、近效期预警、库存放行状态（待检/合格/隔离/不合格）、批次追溯与召回。
- **核心实体**：`scm_batch_expiry`、`scm_batch_release`、`scm_fefo_policy`、`scm_expiry_alert`。
- **API**：`POST /api/scm/inventory/batches/{id}/release`；`GET /api/scm/inventory/batches/expiring`；`POST /api/scm/inventory/fefo/allocate`。
- **事件**：`fl.scm.batch.released.v1`、`fl.scm.batch.expiring.v1`、`fl.scm.batch.blocked.v1`。
- **依赖单元**：`P1-9` 库存、`P2-04` 质量、`MOM-V06` EBR（流程）。
- **对应缺口**：process-manufacturing G-12、healthcare G-09（效期部分）；01 流程×库存缺失格。

### SCM-V06 项目限额领料与甲供材

`P1`｜`EXT（SCM）`｜`M / 4-5 人周`｜适用：建筑工程

- **职责**：项目/分部分项限额、领料申请与审批、超耗预警、甲供材标识与结算、退料与调拨、与分包领料区分。
- **核心实体**：`scm_project_quota`、`scm_project_issue`、`scm_owner_supplied_material`、`scm_over_quota_alert`。
- **API**：`POST /api/scm/project/quota`；`POST /api/scm/project/issues`；`GET /api/scm/project/{id}/consumption`。
- **事件**：`fl.scm.project.issue.approved.v1`、`fl.scm.project.over_quota.v1`。
- **依赖单元**：`P1-9` 库存、`P1-8` 采购、`P1-15/16` 项目、`PM-V01` 计量。
- **对应缺口**：construction G-04。

### SCM-V07 耗材 SPD 与 UDI 追溯

`P1`｜`EXT（SCM）`｜`L / 8-10 人周`｜适用：医疗健康

- **职责**：科室二级库、消耗结算、寄售/代销、高值耗材 UDI 逐件追溯、资质与效期校验、扫码消耗、补货。
- **核心实体**：`scm_spd_consignment`、`scm_spd_consumption`、`scm_udi_device`、`scm_spd_replenish`。
- **API**：`POST /api/scm/spd/consumptions`；`POST /api/scm/spd/udi/scan`；`GET /api/scm/spd/stock`。
- **事件**：`fl.scm.spd.consumed.v1`、`fl.scm.spd.replenished.v1`、`fl.scm.udi.traced.v1`。
- **依赖单元**：`P1-9` 库存、`P1-8` 采购、`P1-7` 供应商、`FIN-V01` 医保结算。
- **对应缺口**：healthcare G-09。

### SCM-V08 WMS 波次与拣选策略

`P1`｜`EXT（SCM）`｜`L / 8-10 人周`｜适用：物流运输、零售连锁

- **职责**：波次生成、拣选路径、上架策略、库位分配、越库、打包复核、波次绩效、与门店/分拨中心联动。
- **核心实体**：`scm_wms_wave`、`scm_wms_pick_task`、`scm_wms_location_policy`、`scm_wms_crossdock`。
- **API**：`POST /api/scm/wms/waves`；`POST /api/scm/wms/waves/{id}/release`；`POST /api/scm/wms/pick-tasks/{id}/confirm`。
- **事件**：`fl.scm.wms.wave.released.v1`、`fl.scm.wms.pick.confirmed.v1`。
- **依赖单元**：`P1-9` 库存、`P2-11` 物流与运输、`SCM-V01` TMS。
- **对应缺口**：logistics G-05、retail-chain 门店补货与周转。

---

## 4. CRM 客户（6 个）

### CRM-V01 POS 收银与门店日结

`P0`｜`EXT（CRM）`｜`L / 8-10 人周`｜适用：零售连锁

- **职责**：门店收银台、扫码/称重、挂单/取单、优惠/会员价、聚合支付、小票、日结、现金盘点、交班、离线补单。
- **交付状态**：`MVP 已交付`（套件单元 `CRM-V01`，P12）。后端 `/api/crm/retail/**`、`/api/crm/pos/**` 与契约 `crm-retail.yaml` 已交付，权限 `crm:retail:*`、`crm:pos:*` 已入 IAM；前端 pos 页签待交付，离线补单未实现。
- **核心实体**：`crm_pos_order`、`crm_pos_order_line`、`crm_pos_payment`、`crm_pos_shift`、`crm_pos_dayclose`。
- **API**：`POST /api/crm/pos/orders`；`POST /api/crm/pos/orders/{id}/checkout`；`POST /api/crm/pos/shifts/close`；`POST /api/crm/pos/dayclose`。
- **事件**：`fl.crm.pos.order.paid.v1`、`fl.crm.pos.dayclose.completed.v1`、`fl.crm.pos.refunded.v1`。
- **依赖单元**：`P1-13` 订单、`P1-14` 会员、`P1-9` 库存、`FIN-V07` 聚合支付。
- **对应缺口**：retail-chain G-01；01 零售×订单缺失格。

### CRM-V02 全渠道订单中心

`P0`｜`EXT（CRM）+ CON`｜`L / 10-12 人周`｜适用：零售连锁、商贸分销

- **职责**：线上/门店/自提/到家订单接入、渠道来源路由、拆单合单、库存分配、门店履约、自提核销、逆向退货、代发直运。
- **交付状态**：`MVP 已交付`（套件单元 `CRM-V02`，P12）。后端 `/api/crm/omni/**` 与契约 `crm-retail.yaml` 已交付，权限 `crm:omni:*` 已入 IAM；前端 omni 页签与电商连接器（`PLT-V04`）待交付。
- **核心实体**：`crm_omni_order`、`crm_omni_channel`、`crm_omni_fulfillment`、`crm_omni_split`、`crm_omni_pickup`。
- **API**：`POST /api/crm/omni/orders`；`POST /api/crm/omni/orders/{id}/route`；`POST /api/crm/omni/orders/{id}/split`；`POST /api/crm/omni/pickup/{code}/verify`。
- **事件**：`fl.crm.omni.order.accepted.v1`、`fl.crm.omni.order.routed.v1`、`fl.crm.omni.order.fulfilled.v1`。
- **依赖单元**：`P1-13` 订单、`P1-9` 库存、`P2-11` 物流、`PLT-V04` 电商连接器。
- **对应缺口**：retail-chain G-02、distribution G-02/G-10；01 零售×订单缺失格。

### CRM-V03 促销、价格与返利引擎

`P0`｜`EXT（CRM）`｜`M / 6-8 人周`｜适用：零售连锁、商贸分销

- **职责**：组合促销、阶梯折扣、会员价、限时特价、满减/满赠、渠道价与返利表达式、价格优先级、试算与冲突校验、促销/返利 ROI 回溯。
- **交付状态**：`MVP 已交付（零售口径）`（套件单元 `CRM-V03`，P12）。后端 `/api/crm/promotions/**` 与促销/价格试算已交付，权限 `crm:promo:*` 已入 IAM；渠道返利表达式（distribution G-01）与前端 promo 页签未交付。
- **核心实体**：`crm_promo_campaign`、`crm_promo_rule`、`crm_price_book`、`crm_price_calc_log`。
- **API**：`POST /api/crm/pricing/calculate`；`POST /api/crm/promotions`；`POST /api/crm/promotions/{id}/publish`。
- **事件**：`fl.crm.promotion.published.v1`、`fl.crm.price.calculated.v1`。
- **依赖单元**：`P1-12` 报价、`P1-13` 订单、`P1-14` 会员、`CRM-V04` 商品中心。
- **对应缺口**：retail-chain G-03、distribution G-01（返利计算）。

### CRM-V04 商品与品类中心

`P1`｜`EXT（CRM）`｜`M / 5-6 人周`｜适用：零售连锁、商贸分销

- **职责**：品类树、商品/SKU、在售状态、季节/生命周期、渠道价目表、最小起订量、选品评估、与物料主数据映射。
- **核心实体**：`crm_product_category`、`crm_product`、`crm_product_sku`、`crm_product_lifecycle`、`crm_channel_pricebook`。
- **API**：`POST /api/crm/products`；`POST /api/crm/categories`；`GET /api/crm/products/{id}/lifecycle`。
- **事件**：`fl.crm.product.created.v1`、`fl.crm.product.lifecycle.changed.v1`。
- **依赖单元**：`P1-7` 供应商（物料来源）、`P1-12` 报价、`P1-13` 订单。
- **对应缺口**：retail-chain G-04、distribution G-04。

### CRM-V05 会员消费明细与 RFM

`P1`｜`EXT（CRM）`｜`S / 3-4 人周`｜适用：零售连锁、商贸分销

- **职责**：订单-会员关联、消费明细、RFM 分层、复购/客单/生命周期、权益核销、会员数据集输出。
- **核心实体**：`crm_member_transaction`、`crm_member_rfm`、`crm_member_benefit_usage`。
- **API**：`GET /api/crm/members/{id}/transactions`；`POST /api/crm/members/rfm/recalculate`；`GET /api/crm/members/segments`。
- **事件**：`fl.crm.member.transaction.recorded.v1`、`fl.crm.member.rfm.updated.v1`。
- **依赖单元**：`P1-14` 会员、`P1-13` 订单、`P1-18` 驾驶舱。
- **对应缺口**：retail-chain G-05、distribution G-05。

### CRM-V06 经销商门户与渠道对账

`P1`｜`EXT（CRM）`｜`M / 6-8 人周`｜适用：商贸分销

- **职责**：经销商自助下单、库存上报、进销存对账、返利查询、对账单确认、外部账号与数据范围、渠道动销看板。
- **核心实体**：`crm_dealer_portal_account`、`crm_dealer_order`、`crm_dealer_inventory_report`、`crm_dealer_statement`。
- **API**：`POST /api/crm/dealer/orders`；`POST /api/crm/dealer/inventory-reports`；`POST /api/crm/dealer/statements/{id}/confirm`。
- **事件**：`fl.crm.dealer.order.submitted.v1`、`fl.crm.dealer.statement.confirmed.v1`、`fl.crm.dealer.inventory.reported.v1`。
- **依赖单元**：`P2-14` 渠道与经销、`P1-13` 订单、`P1-9` 库存、`P1-3` 应收。
- **对应缺口**：distribution G-03/G-09。

---

## 5. PM 项目（4 个）

### PM-V01 工程进度计量与产值结算

`P0`｜`EXT（PM）`｜`L / 10-12 人周`｜适用：建筑工程

- **职责**：工程量清单、月度计量、签证变更、业主结算书、产值确认、质保金、分包计量联动、与应收/收入对接。
- **交付状态**：`MVP 已交付`（套件单元 `PM-V01`，P12）。后端 `/api/pm/projects/{id}/boq-items`、`/api/pm/measurement/sheets`、`/api/pm/change-orders`、`/api/pm/settlements` 与契约 `pm.yaml` 已交付；前端 measurement 页签待交付，`GRC-V01` 分包合同仍缺。
- **核心实体**：`pm_boq_item`、`pm_measurement_sheet`、`pm_change_order`、`pm_owner_settlement`、`pm_retention`。
- **API**：`POST /api/pm/measurement/sheets`；`POST /api/pm/measurement/sheets/{id}/approve`；`POST /api/pm/settlements`；`GET /api/pm/projects/{id}/output-value`。
- **事件**：`fl.pm.measurement.approved.v1`、`fl.pm.settlement.confirmed.v1`、`fl.pm.output_value.recognized.v1`。
- **依赖单元**：`P1-15` 立项、`P1-17` 成本收入、`P0-6` 合同、`P1-3` 应收、`GRC-V01` 分包。
- **对应缺口**：construction G-01；01 建筑×成本缺失格。

### PM-V02 BIM 模型与图纸会审

`P1`｜`EXT（PM）+ CON`｜`L / 8-12 人周`｜适用：建筑工程

- **职责**：BIM 轻量化模型接入、版本、图纸会审、碰撞检查结果、竣工图签审、模型与构件关联、与项目档案联动。
- **核心实体**：`pm_bim_model`、`pm_bim_version`、`pm_drawing_review`、`pm_clash_issue`、`pm_asbuilt_drawing`。
- **API**：`POST /api/pm/bim/models`；`POST /api/pm/bim/models/{id}/versions`；`POST /api/pm/drawings/reviews`。
- **事件**：`fl.pm.bim.model.published.v1`、`fl.pm.drawing.review.completed.v1`。
- **依赖单元**：`P1-21` 档案、`P1-15` 立项、`PLT-V04` BIM 连接器。
- **对应缺口**：construction G-03。

### PM-V03 项目计费引擎

`P0`｜`EXT（PM）`｜`M / 6-8 人周`｜适用：专业服务

- **职责**：T&M/固定价/封顶价/里程碑计费、费率卡、折扣、封顶校验、开票计划、收入确认输入、计费差异追溯。
- **核心实体**：`pm_billing_rule`、`pm_rate_card`、`pm_billing_calc`、`pm_invoice_plan`。
- **API**：`POST /api/pm/billing/calculate`；`POST /api/pm/billing/rules`；`GET /api/pm/projects/{id}/invoice-plan`。
- **事件**：`fl.pm.billing.calculated.v1`、`fl.pm.invoice_plan.generated.v1`。
- **依赖单元**：`P1-12` 报价、`P1-16` 工时、`P1-17` 成本收入、`P1-3` 应收。
- **对应缺口**：professional-services G-01。

### PM-V04 资源排班与利用率

`P0`｜`EXT（PM）`｜`M / 6-8 人周`｜适用：专业服务

- **职责**：人员技能/等级、可用性、项目需求、排班与冲突校验、利用率目标、bench 管理、资源预测。
- **核心实体**：`pm_resource_profile`、`pm_resource_allocation`、`pm_resource_conflict`、`pm_utilization_target`。
- **API**：`POST /api/pm/resources/allocations`；`POST /api/pm/resources/allocate`；`GET /api/pm/resources/utilization`。
- **事件**：`fl.pm.resource.allocated.v1`、`fl.pm.resource.conflict.raised.v1`。
- **依赖单元**：`P0-2` 组织人事、`P1-16` 工时、`P1-2` 绩效。
- **对应缺口**：professional-services G-02。

---

## 6. MOM 制造（6 个）

### MOM-V01 制造成本核算

`P0`｜`EXT（MOM）`｜`L / 12-15 人周`｜适用：离散制造、流程制造

- **职责**：按工单归集材料/人工/制造费用，实际成本、标准成本、差异分析、联副产品分摊、在制与完工结转、凭证输出。
- **交付状态**：`MVP 已交付（工单口径）`（套件单元 `MOM-V01`，P12，离散/流程两套件共用）。后端 `/api/mom/cost/**`（标准成本、成本归集、成本运行）与契约已交付，权限 `mom:cost:read|run` 已入 IAM；联产品/副产品与步骤成本分摊、前端 cost 页签待交付。
- **核心实体**：`mom_cost_collect`、`mom_cost_standard`、`mom_cost_variance`、`mom_cost_allocation`、`mom_wip_balance`。
- **API**：`POST /api/mom/cost/collect`；`POST /api/mom/cost/run`；`GET /api/mom/cost/orders/{id}/variance`。
- **事件**：`fl.mom.cost.collected.v1`、`fl.mom.cost.settled.v1`、`fl.mom.cost.variance.raised.v1`。
- **依赖单元**：`P2-03` 生产执行、`P1-9` 库存、`P0-7` 薪酬、`P0-4` 总账、`P1-17` 项目成本。
- **对应缺口**：manufacturing G-01、process-manufacturing G-01。

### MOM-V02 有限产能 APS 与插单模拟

`P1`｜`EXT（MOM）`｜`L / 10-14 人周`｜适用：离散制造、流程制造

- **职责**：有限产能排程、多目标优化、插单 what-if、ATP/CTP 交期承诺、甘特与负荷、连续生产/清洗切换约束。
- **核心实体**：`mom_aps_scenario`、`mom_aps_constraint`、`mom_aps_solution`、`mom_atp_promise`。
- **API**：`POST /api/mom/aps/scenarios`；`POST /api/mom/aps/scenarios/{id}/solve`；`POST /api/mom/atp/check`。
- **事件**：`fl.mom.aps.solved.v1`、`fl.mom.atp.promised.v1`。
- **依赖单元**：`P2-02` 生产计划、`P2-01` BOM、`P1-9` 库存、`P2-05` 设备。
- **对应缺口**：manufacturing G-04、process-manufacturing G-04。

### MOM-V03 QMS 深化

`P1`｜`EXT（MOM）`｜`M / 6-8 人周`｜适用：离散制造、流程制造

- **职责**：供应商 OTD/来料质量联动、质量成本、检验标准库、SPC 扩展、质量追溯报告、客户投诉闭环。
- **核心实体**：`mom_qms_standard`、`mom_qms_supplier_score`、`mom_qms_cost`、`mom_qms_complaint`。
- **API**：`POST /api/mom/qms/supplier-scores/recalculate`；`POST /api/mom/qms/standards`；`POST /api/mom/qms/complaints`。
- **事件**：`fl.mom.qms.supplier.scored.v1`、`fl.mom.qms.complaint.closed.v1`。
- **依赖单元**：`P2-04` 质量、`P1-7` 供应商、`P1-8` 采购。
- **对应缺口**：manufacturing G-05、process-manufacturing G-05。

### MOM-V04 MES 深化与设备采集

`P1`｜`EXT（MOM）+ CON`｜`L / 10-14 人周`｜适用：离散制造、流程制造

- **职责**：PLC/OPC-UA/SCADA/DCS 采集驱动、点位配置、断线缓存、工位看板、PDA 扫码、条码模板、OEE 实时化。
- **核心实体**：`mom_mes_device`、`mom_mes_point`、`mom_mes_reading`、`mom_mes_workstation`、`mom_barcode_template`。
- **API**：`POST /api/mom/mes/devices`；`POST /api/mom/mes/readings`；`POST /api/mom/mes/barcode/print`。
- **事件**：`fl.mom.mes.reading.ingested.v1`、`fl.mom.mes.device.offline.v1`。
- **依赖单元**：`P2-05` 设备、`P2-03` 生产执行、`P2-04` 质量、`P0-5` 资产。
- **对应缺口**：manufacturing G-03/G-07/G-10、process-manufacturing G-03/G-07/G-10。

### MOM-V05 配方管理与版本比对

`P0`｜`EXT（MOM）`｜`M / 5-6 人周`｜适用：流程制造

- **职责**：配方头/版本、成分与用量、得率、放行指标区间、版本比对、审批生效、与 BOM/工艺路线映射。
- **核心实体**：`mom_recipe`、`mom_recipe_version`、`mom_recipe_item`、`mom_recipe_spec`、`mom_recipe_diff`。
- **API**：`POST /api/mom/recipes`；`POST /api/mom/recipes/{id}/versions`；`GET /api/mom/recipes/{id}/diff`。
- **事件**：`fl.mom.recipe.released.v1`、`fl.mom.recipe.version.changed.v1`。
- **依赖单元**：`P2-01` BOM、`P2-04` 质量。
- **对应缺口**：process-manufacturing G-02；01 流程×BOM缺失格。

### MOM-V06 电子批记录 EBR 与 GMP 签核

`P0`｜`EXT（MOM）`｜`L / 8-10 人周`｜适用：流程制造

- **职责**：批记录模板、工序签核、电子签名、审计追踪、批记录审核放行、数据完整性校验、与批次放行联动。
- **核心实体**：`mom_ebr_template`、`mom_ebr_batch_record`、`mom_ebr_signoff`、`mom_ebr_audit_trail`。
- **API**：`POST /api/mom/ebr/batches`；`POST /api/mom/ebr/batches/{id}/signoff`；`POST /api/mom/ebr/batches/{id}/release`。
- **事件**：`fl.mom.ebr.batch.released.v1`、`fl.mom.ebr.signoff.completed.v1`。
- **依赖单元**：`P2-03` 生产执行、`P2-04` 质量、`P2-05` 设备、`SCM-V05` 效期。
- **对应缺口**：process-manufacturing G-11；01 流程×执行缺失格。

---

## 7. EAM 资产（2 个）

### EAM-V01 医疗设备 IoT 与计量质控

`P1`｜`EXT（EAM）+ CON`｜`M / 5-6 人周`｜适用：医疗健康

- **职责**：设备运行数据接入、计量校准台账、质控记录、维保计划、停机与利用率、设备效益分析。
- **核心实体**：`eam_med_device`、`eam_med_calibration`、`eam_med_qc_record`、`eam_med_utilization`。
- **API**：`POST /api/eam/medical/devices`；`POST /api/eam/medical/calibrations`；`GET /api/eam/medical/devices/{id}/utilization`。
- **事件**：`fl.eam.medical.calibration.due.v1`、`fl.eam.medical.qc.failed.v1`。
- **依赖单元**：`P0-5` 固定资产、`P1-9` 库存、`PLT-V04` 设备连接器。
- **对应缺口**：healthcare G-08。

### EAM-V02 大型机械租赁与监测

`P2`｜`EXT（EAM）+ CON`｜`M / 5-6 人周`｜适用：建筑工程

- **职责**：塔吊/施工电梯租赁计费、进退场、安拆、运行监测告警、维保、结算。
- **核心实体**：`eam_machine_rental`、`eam_machine_movement`、`eam_machine_monitor`、`eam_machine_settlement`。
- **API**：`POST /api/eam/machinery/rentals`；`POST /api/eam/machinery/readings`；`POST /api/eam/machinery/settlements`。
- **事件**：`fl.eam.machinery.alert.raised.v1`、`fl.eam.machinery.settled.v1`。
- **依赖单元**：`P0-5` 固定资产、`P1-8` 采购、`P1-4` 应付、`PLT-V04` 设备连接器。
- **对应缺口**：construction G-08。

---

## 8. GRC 合同风控（1 个）

### GRC-V01 分包合同与结算

`P1`｜`EXT（GRC）`｜`M / 6-8 人周`｜适用：建筑工程

- **职责**：分包合同类型、工程量/计价方式、分包计量、结算、代付、质保金、发票与付款联动。
- **核心实体**：`grc_subcontract`、`grc_subcontract_measurement`、`grc_subcontract_settlement`、`grc_subcontract_retention`。
- **API**：`POST /api/grc/subcontracts`；`POST /api/grc/subcontracts/{id}/settlements`；`POST /api/grc/subcontracts/{id}/payments`。
- **事件**：`fl.grc.subcontract.signed.v1`、`fl.grc.subcontract.settled.v1`。
- **依赖单元**：`P0-6` 合同、`P1-4` 应付、`PM-V01` 计量、`P1-8` 采购。
- **对应缺口**：construction G-05。

---

## 9. OAC 协同（3 个）

### OAC-V01 家校沟通与班主任工作台

`P1`｜`EXT（OAC）`｜`M / 5-6 人周`｜适用：教育

- **职责**：家长端、班级工作台、通知回执、请假/考勤告知、作业与成绩发布、家校问卷、消息通道。
- **核心实体**：`oac_home_school_notice`、`oac_home_school_receipt`、`oac_class_workbench`、`oac_parent_account`。
- **API**：`POST /api/oac/home-school/notices`；`POST /api/oac/home-school/notices/{id}/receipts`；`GET /api/oac/class/{id}/workbench`。
- **事件**：`fl.oac.home_school.notice.published.v1`、`fl.oac.home_school.receipt.confirmed.v1`。
- **依赖单元**：`P0-8` 协同办公、`EDU-V02` 学籍、`EDU-V04` 成绩。
- **对应缺口**：education G-04。

### OAC-V02 现场安全巡检与隐患整改

`P1`｜`EXT（OAC）`｜`M / 4-5 人周`｜适用：建筑工程

- **职责**：巡检计划/检查表、移动拍照、隐患分级、整改派单、复查闭环、安全教育培训记录、与劳务实名联动。
- **核心实体**：`oac_safety_inspection`、`oac_safety_checklist`、`oac_safety_hazard`、`oac_safety_rectification`。
- **API**：`POST /api/oac/safety/inspections`；`POST /api/oac/safety/hazards`；`POST /api/oac/safety/hazards/{id}/verify`。
- **事件**：`fl.oac.safety.hazard.raised.v1`、`fl.oac.safety.hazard.closed.v1`。
- **依赖单元**：`P0-8` 协同办公、`HCM-V01` 劳务、`P1-21` 档案。
- **对应缺口**：construction G-07（智慧工地现场部分）。

### OAC-V03 受控工艺文件与工位签收

`P2`｜`EXT（OAC）`｜`S / 3-4 人周`｜适用：制造

- **职责**：受控文件分类、版本发放、工位展示、签收留痕、过期回收、与工艺路线/工单关联。
- **核心实体**：`oac_controlled_doc`、`oac_doc_distribution`、`oac_doc_signoff`、`oac_doc_recall`。
- **API**：`POST /api/oac/controlled-docs`；`POST /api/oac/controlled-docs/{id}/distribute`；`POST /api/oac/controlled-docs/{id}/signoff`。
- **事件**：`fl.oac.controlled_doc.distributed.v1`、`fl.oac.controlled_doc.recalled.v1`。
- **依赖单元**：`P1-21` 档案、`P2-01` BOM、`P2-03` 生产执行。
- **对应缺口**：manufacturing G-02/G-10、process-manufacturing G-10。

---

## 10. BI 数据（2 个）

### BI-V01 行业数据集与指标包

`P1`｜`EXT（BI）`｜`M / 6-8 人周（首批 8 个数据集）`｜适用：全行业

- **职责**：预置行业数据集（质量、OEE、运输、运费、项目、资金、合并、审计、招生、学费、会员、渠道、补货、临床、医保）、指标口径、ETL 任务、质量规则、订阅模板。
- **核心实体**：`bi_dataset_pack`、`bi_industry_metric`、`bi_etl_job`、`bi_data_quality_rule`。
- **API**：`POST /api/bi/dataset-packs/{code}/install`；`GET /api/bi/dataset-packs`；`POST /api/bi/metrics/validate`。
- **事件**：`fl.bi.dataset_pack.installed.v1`、`fl.bi.industry_metric.published.v1`。
- **依赖单元**：`P1-18/19/20`、各行业模块。
- **对应缺口**：全部套件 G-06（行业数据集缺失）。

### BI-V02 行业监管上报

`P2`｜`EXT（BI）`｜`S / 3-4 人周`｜适用：教育、医疗健康、集团控股

- **职责**：教育主管部门报表、医保/卫健上报、集团监管报表、模板版本、数据校验、报送留痕。
- **核心实体**：`bi_regulatory_template`、`bi_regulatory_submission`、`bi_regulatory_validation`。
- **API**：`POST /api/bi/regulatory/submissions`；`GET /api/bi/regulatory/templates`。
- **事件**：`fl.bi.regulatory.submitted.v1`、`fl.bi.regulatory.rejected.v1`。
- **依赖单元**：`P1-20` 指标资产、`BI-V01` 数据集、`CLN-V06` 病案。
- **对应缺口**：education G-12、healthcare G-05（病案上报）。

---

## 11. 垂直新域 CLN 临床（6 个）

> 新域代码 `CLN`，服务 `fl-biz-cln`，独立库；与现有域只通过 API/事件协作。医嘱、病历、检验、影像的 SoR 在 CLN，不在 CRM/OAC。

### CLN-V01 患者主索引 EMPI

`P0`｜`DOM`｜`M / 4-5 人周`｜适用：医疗健康

- **职责**：患者唯一主索引、身份合并/拆分、就诊卡、医保/身份证匹配、隐私字段加密、跨院区主索引。
- **核心实体**：`cln_patient`、`cln_patient_identifier`、`cln_patient_merge_log`。
- **API**：`POST /api/cln/patients`；`POST /api/cln/patients/match`；`POST /api/cln/patients/{id}/merge`。
- **事件**：`fl.cln.patient.created.v1`、`fl.cln.patient.merged.v1`。
- **依赖单元**：`PLT-V03` 数据分级、`PLT-V02` 数据范围。
- **对应缺口**：healthcare G-01。

### CLN-V02 挂号与就诊

`P0`｜`DOM`｜`M / 5-6 人周`｜适用：医疗健康

- **职责**：号源、预约/现场挂号、签到、分诊、门诊/住院就诊、退号、排队叫号、与收费/医保联动。
- **核心实体**：`cln_schedule_slot`、`cln_registration`、`cln_visit`、`cln_queue_ticket`。
- **API**：`POST /api/cln/registrations`；`POST /api/cln/visits`；`POST /api/cln/registrations/{id}/cancel`。
- **事件**：`fl.cln.registration.created.v1`、`fl.cln.visit.started.v1`、`fl.cln.visit.finished.v1`。
- **依赖单元**：`CLN-V01` EMPI、`P0-2` 组织、`FIN-V01` 医保结算。
- **对应缺口**：healthcare G-01。

### CLN-V03 医嘱与门诊电子病历 EMR

`P0`｜`DOM`｜`L / 8-10 人周`｜适用：医疗健康

- **职责**：医嘱录入/审核/执行、门诊病历模板、主诉/现病史/诊断、处方、电子签名、护理记录（住院二期）。
- **核心实体**：`cln_order`、`cln_order_execution`、`cln_emr_document`、`cln_diagnosis`、`cln_prescription`。
- **API**：`POST /api/cln/orders`；`POST /api/cln/emr/documents`；`POST /api/cln/orders/{id}/execute`。
- **事件**：`fl.cln.order.created.v1`、`fl.cln.emr.signed.v1`、`fl.cln.prescription.issued.v1`。
- **依赖单元**：`CLN-V01`、`CLN-V02`、`P1-9` 库存、`SCM-V07` SPD、`FIN-V01`。
- **对应缺口**：healthcare G-01/G-04。

### CLN-V04 LIS 检验

`P1`｜`DOM + CON`｜`L / 8-10 人周`｜适用：医疗健康

- **职责**：检验申请、标本、条码、结果录入/仪器接口、审核、报告、危急值；优先对接第三方 LIS，最小自建。
- **核心实体**：`cln_lis_request`、`cln_lis_specimen`、`cln_lis_result`、`cln_lis_report`、`cln_critical_value`。
- **API**：`POST /api/cln/lis/requests`；`POST /api/cln/lis/results`；`POST /api/cln/lis/reports/{id}/release`。
- **事件**：`fl.cln.lis.result.ready.v1`、`fl.cln.lis.critical.raised.v1`。
- **依赖单元**：`CLN-V03`、`PLT-V04` 检验仪器/第三方 LIS 连接器。
- **对应缺口**：healthcare G-02。

### CLN-V05 PACS 影像

`P1`｜`DOM + CON`｜`L / 10-12 人周`｜适用：医疗健康

- **职责**：检查申请、DICOM 影像索引、报告、影像调阅、第三方 PACS 连接、存储策略；不承诺自研影像处理。
- **核心实体**：`cln_pacs_study`、`cln_pacs_series`、`cln_pacs_report`、`cln_pacs_link`。
- **API**：`POST /api/cln/pacs/studies`；`GET /api/cln/pacs/studies/{id}`；`POST /api/cln/pacs/reports`。
- **事件**：`fl.cln.pacs.study.indexed.v1`、`fl.cln.pacs.report.released.v1`。
- **依赖单元**：`CLN-V03`、`PLT-V04` PACS/DICOM 连接器、`P1-21` 档案。
- **对应缺口**：healthcare G-02。

### CLN-V06 病案与 ICD 质控

`P1`｜`DOM`｜`M / 5-6 人周`｜适用：医疗健康

- **职责**：病案首页、ICD-10/ICD-9-CM3 编码、质控规则、缺陷整改、归档、上报。
- **核心实体**：`cln_medical_record`、`cln_icd_code`、`cln_record_qc`、`cln_record_archive`。
- **API**：`POST /api/cln/medical-records`；`POST /api/cln/medical-records/{id}/qc`；`POST /api/cln/medical-records/{id}/archive`。
- **事件**：`fl.cln.medical_record.coded.v1`、`fl.cln.medical_record.qc.failed.v1`。
- **依赖单元**：`CLN-V03`、`BI-V02` 监管上报、`P1-21` 档案。
- **对应缺口**：healthcare G-05。

---

## 12. 垂直新域 EDU 教务（4 个）

> 新域代码 `EDU`，服务 `fl-biz-edu`，独立库；学生、课程、班级、成绩的 SoR 在 EDU，不在 CRM。

### EDU-V01 教务排课与考务

`P0`｜`DOM`｜`L / 10-12 人周`｜适用：教育

- **职责**：课程库、教学计划、班级、教师授课、教室/实验室排课、课表、考试安排、监考、调课。
- **核心实体**：`edu_course`、`edu_teaching_plan`、`edu_class`、`edu_schedule`、`edu_exam`。
- **API**：`POST /api/edu/academic/courses`；`POST /api/edu/academic/schedules`；`POST /api/edu/academic/exams`。
- **事件**：`fl.edu.schedule.published.v1`、`fl.edu.exam.arranged.v1`。
- **依赖单元**：`P0-2` 组织、`P2-16` 设施空间、`EDU-V04` 成绩。
- **对应缺口**：education G-01。

### EDU-V02 学籍与异动

`P0`｜`DOM`｜`M / 6-8 人周`｜适用：教育

- **职责**：学生档案、学籍注册、异动（转专业/休学/复学/退学）、毕业结业、学籍卡、数据上报。
- **核心实体**：`edu_student`、`edu_student_status`、`edu_status_change`、`edu_graduation`。
- **API**：`POST /api/edu/students`；`POST /api/edu/students/{id}/status-changes`；`POST /api/edu/graduation`。
- **事件**：`fl.edu.student.registered.v1`、`fl.edu.student.status_changed.v1`、`fl.edu.student.graduated.v1`。
- **依赖单元**：`EDU-V03` 招生、`FIN-V02` 收费、`BI-V02` 上报。
- **对应缺口**：education G-02。

### EDU-V03 招生与录取

`P0`｜`DOM`｜`M / 6-8 人周`｜适用：教育

- **职责**：招生计划、报名、资料审核、考试/面试、录取、缴费确认、报到、渠道来源、与 CRM 线索互通。
- **核心实体**：`edu_admission_plan`、`edu_application`、`edu_admission_exam`、`edu_offer`、`edu_enrollment`。
- **API**：`POST /api/edu/admissions/applications`；`POST /api/edu/admissions/offers`；`POST /api/edu/admissions/{id}/confirm`。
- **事件**：`fl.edu.admission.applied.v1`、`fl.edu.admission.offered.v1`、`fl.edu.admission.confirmed.v1`。
- **依赖单元**：`P1-11` 线索、`FIN-V02` 收费、`EDU-V02` 学籍。
- **对应缺口**：education G-02。

### EDU-V04 成绩与教学评价

`P1`｜`DOM`｜`M / 5-6 人周`｜适用：教育

- **职责**：成绩录入/审核/发布、绩点、补考重修、教学评价、教学工作量统计、成绩单。
- **核心实体**：`edu_score`、`edu_gpa`、`edu_retake`、`edu_teaching_evaluation`。
- **API**：`POST /api/edu/scores`；`POST /api/edu/scores/{id}/publish`；`POST /api/edu/evaluations`。
- **事件**：`fl.edu.score.published.v1`、`fl.edu.evaluation.submitted.v1`。
- **依赖单元**：`EDU-V01` 教务、`EDU-V02` 学籍、`P1-2` 绩效。
- **对应缺口**：education G-01（成绩部分）。

---

## 13. 平台能力 PLT（4 个）

### PLT-V01 套件安装器增强

`P0`｜`PLT`｜`L / 8-10 人周`｜适用：全部套件

- **职责**：feature flag 下发、菜单/角色模板、主数据/KPI/样例单据编排、扩展包与连接器绑定、失败回滚与幂等、安装报告。
- **核心实体**：`plt_suite_manifest`、`plt_install_plan`、`plt_install_step`、`plt_feature_flag_binding`。
- **API**：`POST /api/backend/platform/suite-installs`；`GET /api/backend/platform/suite-installs/{id}`；`POST /api/backend/platform/suite-installs/{id}/retry`。
- **事件**：`fl.platform.suite.install.completed.v1`、`fl.platform.suite.install.failed.v1`。
- **依赖单元**：平台 `backend/platform/tenant` 套件注册与安装编排、`PLT-V02` 数据范围、`PLT-V04` 连接器。
- **对应缺口**：全部套件 G-08（套件安装器）。

### PLT-V02 行级数据范围 DataScope

`P0`｜`PLT`｜`L / 8-10 人周`｜适用：建筑、零售、分销、物流、集团、教育、医疗

- **职责**：数据范围定义（法人/板块/区域/门店/项目部/网点/院区）、角色绑定、SQL 下推、缓存与越权校验。
- **核心实体**：`plt_data_scope`、`plt_data_scope_rule`、`plt_role_data_scope`。
- **API**：`POST /api/platform/data-scopes`；`POST /api/platform/roles/{id}/data-scopes`；`GET /api/platform/data-scopes/effective`。
- **事件**：`fl.platform.data_scope.changed.v1`。
- **依赖单元**：`P0-2` 组织、IAM 权限中心（四层权限）。
- **对应缺口**：construction G-12、retail-chain G-07、distribution G-07、logistics G-10、holding-group G-03、education G-11。

### PLT-V03 患者/学生数据分级与脱敏

`P1`｜`PLT`｜`M / 5-6 人周`｜适用：医疗健康、教育

- **职责**：敏感数据分类分级、字段加密、动态脱敏、访问授权与审计、导出管控、隐私授权记录。
- **核心实体**：`plt_sensitive_field`、`plt_masking_policy`、`plt_access_grant`、`plt_export_request`。
- **API**：`POST /api/platform/sensitive-policies`；`POST /api/platform/masking/preview`；`POST /api/platform/exports`。
- **事件**：`fl.platform.sensitive_data.accessed.v1`、`fl.platform.export.approved.v1`。
- **依赖单元**：平台审计中心、IAM、`CLN-V01` EMPI、`EDU-V02` 学籍。
- **对应缺口**：healthcare G-12、education 数据范围/隐私。

### PLT-V04 行业连接器框架与首批连接器

`P0`｜`PLT + CON`｜`L / 10-12 人周`｜适用：全行业

- **职责**：连接器注册/认证/版本、鉴权、字段映射、同步任务、Webhook、幂等、死信与回放、沙箱与监控；首批覆盖 HIS/LIS/PACS、医保、GPS/车联网、电商、BIM、银企。
- **核心实体**：`plt_connector`、`plt_connector_version`、`plt_connector_binding`、`plt_mapping_rule`、`plt_sync_job`。
- **API**：`POST /api/platform/connectors`；`POST /api/platform/connectors/{id}/bindings`；`POST /api/platform/sync-jobs`。
- **事件**：`fl.platform.connector.bound.v1`、`fl.platform.sync.failed.v1`。
- **依赖单元**：平台 iPaaS（`fl-mid-ipaas`）、`PLT-V01`。
- **对应缺口**：healthcare G-01/G-02、logistics G-02、construction G-03、retail-chain G-02。

---

## 14. 首批未纳入的缺口候补

以下缺口在套件 `gaps.md` 中存在，但**不进入本轮 56 个模块目录**，原因是价值长尾、依赖客户项目或优先由连接器承接。它们保留为候补，不得在售前承诺。

| 候补编号 | 名称 | 来源缺口 | 建议形态 | 触发条件 |
| --- | --- | --- | --- | --- |
| CAND-01 | 客户交付门户与交付物签收 | professional-services G-03 | EXT（OAC） | 专业服务 MVP 上线后，客户要求外部审阅 |
| CAND-02 | 审计作业与质控复核 | professional-services G-04 | EXT（PM）或连接器 | 会计师事务所客户 |
| CAND-03 | 集团共享服务工单 | holding-group G-07 | EXT（OAC） | 集团 SSC 立项 |
| CAND-04 | 集团租户模型与法人切换 | holding-group G-09 | PLT | 跨租户集团客户 |
| CAND-05 | 零售门店主数据与坪效 | retail-chain G-07 | EXT（CRM/SCM） | 连锁客户要求门店维度经营分析 |
| CAND-06 | 门店巡检与陈列 | retail-chain G-09 | EXT（OAC） | 连锁督导场景 |
| CAND-07 | 制造模具/工装与 PLM 图文档 | manufacturing G-02 | EXT（MOM/OAC） | 模具寿命或 PLM 集成项目 |
| CAND-08 | 建筑工程关键路径 CPM | construction G-10 | EXT（PM） | 总包进度管控项目 |
| CAND-09 | 工程项目预缴与异地税务 | construction G-09 | EXT（FIN） | 跨区域施工客户 |
| CAND-10 | 流程制造罐区计量与地磅 | process-manufacturing G-13 | EXT（SCM） | 液体原料/大宗物料客户 |
| CAND-11 | 物流多式联运单证与报关 | logistics G-07 | EXT（SCM/OAC） | 国际物流客户 |
| CAND-12 | 物流大客户 EDI/对账单 | logistics G-08 | CON | 大客户对接 |
| CAND-13 | 教育实训室预约与一卡通 | education G-07/G-10 | EXT（EAM）/CON | 院校实训与校园一卡通 |
| CAND-14 | 在线教学与课程资源 | education G-05 | CON | 院校现有教学平台 |
| CAND-15 | 医疗院感监测 | healthcare G-06 | EXT（CLN） | 院感上报合规要求 |
| CAND-16 | 医疗科研项目与经费 | healthcare G-11 | EXT（PM） | 附属医院科研管理 |
| CAND-17 | 备件/包材补货策略 | manufacturing G-09、process G-09 | EXT（SCM） | 设备关键度/包材消耗补货项目 |
| CAND-18 | 体检套餐与报告 | healthcare G-07 | EXT（CLN/CRM） | 体检中心或团检业务 |
| CAND-19 | 患者随访与满意度 | healthcare G-10 | EXT（CRM/CLN） | 院后随访、专科随访 |
| CAND-20 | 门店排班优化（客流预测） | retail-chain G-11 | EXT（HCM） | 连锁门店客流预测排班 |
| CAND-21 | 渠道返利开票与个税 | distribution G-11 | EXT（FIN/CRM） | 经销商返利结算与税务 |
| CAND-22 | 项目利润分成与合伙人分配 | professional-services G-10 | EXT（PM/FIN） | 合伙制机构利润分配 |
| CAND-23 | 知识文档浏览/引用统计 | professional-services G-07 | EXT（OAC/BI） | 知识运营度量 |

> 候补项不计入 56 个模块与工作量合计；进入路线前必须补齐 02 的 8 个字段。

---

## 附录 A：套件缺口 → 模块映射

> 只列 P0/P1；P2 与未覆盖项标注「候补」。括号内为优先级。
> 已交付单元（P12，状态「MVP 已交付」）：manufacturing/process-manufacturing `G-01→MOM-V01`、retail-chain `G-01→CRM-V01`、`G-02→CRM-V02`、`G-03→CRM-V03`、construction `G-01→PM-V01`。其中 process-manufacturing G-01、distribution G-01（与 CRM-V03 同源返利）为部分交付。

| 套件 | 映射 |
| --- | --- |
| manufacturing 离散制造 | G-01→MOM-V01(P0)；G-02→OAC-V03(P2)/候补 CAND-07；G-03→MOM-V04(P1)；G-04→MOM-V02(P1)；G-05→MOM-V03(P1)；G-06→BI-V01(P1)；G-07→MOM-V04(P1)；G-08→PLT-V01(P0)；G-09→候补 CAND-17；G-10→OAC-V03(P2) |
| process-manufacturing 流程制造 | G-01→MOM-V01(P0)；G-02→MOM-V05(P0)；G-03→MOM-V04(P1)；G-04→MOM-V02(P1)；G-05→MOM-V03(P1)；G-06→BI-V01(P1)；G-07→MOM-V04(P1)；G-08→PLT-V01(P0)；G-09→候补 CAND-17；G-10→OAC-V03(P2)；G-11→MOM-V06(P0)；G-12→SCM-V05(P0)；G-13→候补 CAND-10 |
| distribution 商贸分销 | G-01→CRM-V03(P0)；G-02→CRM-V02(P0)；G-03→CRM-V06(P1)；G-04→CRM-V04(P1)；G-05→CRM-V05(P1)；G-06→BI-V01(P1)；G-07→PLT-V02(P0)；G-08→PLT-V01(P0)；G-09→CRM-V06(P1)；G-10→CRM-V02(P0)；G-11→候补 CAND-21 |
| retail-chain 连锁零售 | G-01→CRM-V01(P0)；G-02→CRM-V02(P0)；G-03→CRM-V03(P0)；G-04→CRM-V04(P1)；G-05→CRM-V05(P1)；G-06→BI-V01(P1)；G-07→候补 CAND-05；G-08→PLT-V01(P0)；G-09→候补 CAND-06；G-10→PLT-V04(P0)；G-11→候补 CAND-20 |
| construction 建筑工程 | G-01→PM-V01(P0)；G-02→HCM-V01(P0)；G-03→PM-V02(P1)；G-04→SCM-V06(P1)；G-05→GRC-V01(P1)；G-06→BI-V01(P1)；G-07→OAC-V02(P1)；G-08→EAM-V02(P2)；G-09→候补 CAND-09；G-10→候补 CAND-08；G-11→PLT-V01(P0)；G-12→PLT-V02(P0) |
| professional-services 专业服务 | G-01→PM-V03(P0)；G-02→PM-V04(P0)；G-03→候补 CAND-01；G-04→候补 CAND-02；G-05→FIN-V05(P1)；G-06→BI-V01(P1)；G-07→候补 CAND-23；G-08→候补；G-09→PLT-V02(P0)；G-10→候补 CAND-22 |
| holding-group 集团控股 | G-01→FIN-V03(P0)；G-02→FIN-V04(P0)；G-03→PLT-V02(P0)；G-04→FIN-V06(P1)；G-05→候补（预算滚动预测，P1）；G-06→BI-V01(P1)；G-07→候补 CAND-03；G-08→PLT-V01(P0)；G-09→候补 CAND-04 |
| healthcare 医疗健康 | G-01→CLN-V01/V02/V03(P0)；G-02→CLN-V04/V05(P1)+PLT-V04(P0)；G-03→FIN-V01(P0)；G-04→CLN-V03(P0) 处方/SCM-V07(P1)；审方与合理用药→候补；G-05→CLN-V06(P1)；G-06→候补 CAND-15；G-07→候补 CAND-18；G-08→EAM-V01(P1)；G-09→SCM-V07(P1)/SCM-V05(P0)；G-10→候补 CAND-19；G-11→候补 CAND-16；G-12→PLT-V03(P1) |
| education 教育 | G-01→EDU-V01(P0)/EDU-V04(P1)；G-02→EDU-V02(P0)/EDU-V03(P0)；G-03→FIN-V02(P0)；G-04→OAC-V01(P1)；G-05→候补 CAND-14；G-06→BI-V01(P1)；G-07→候补 CAND-13；G-08→候补（出库按班级/学期维度扩展）；G-09→候补；G-10→候补 CAND-13；G-11→PLT-V02(P0)；G-12→BI-V02(P2) |
| logistics 物流运输 | G-01→SCM-V01(P0)；G-02→SCM-V02(P0)；G-03→SCM-V03(P0)；G-04→SCM-V04(P1)；G-05→SCM-V08(P1)；G-06→BI-V01(P1)；G-07→候补 CAND-11；G-08→候补 CAND-12；G-09→HCM-V02(P1)；G-10→PLT-V02(P0) |

> education G-08（教材按班级发放）应映射到 `SCM-V06` 的「项目限额领料」不成立，实为库存出库维度扩展，列入候补；不得误标为已覆盖。

---

## 附录 B：优先级与工作量汇总

| 域 | 模块数 | P0 | P1 | P2 | 工作量（人周） |
| --- | --- | --- | --- | --- | --- |
| FIN | 7 | 4 | 3 | 0 | 46-57 |
| HCM | 3 | 1 | 2 | 0 | 11-15 |
| SCM | 8 | 4 | 4 | 0 | 50-63 |
| CRM | 6 | 3 | 3 | 0 | 38-48 |
| PM | 4 | 3 | 1 | 0 | 30-40 |
| MOM | 6 | 3 | 3 | 0 | 51-67 |
| EAM | 2 | 0 | 1 | 1 | 10-12 |
| GRC | 1 | 0 | 1 | 0 | 6-8 |
| OAC | 3 | 0 | 2 | 1 | 12-15 |
| BI | 2 | 0 | 1 | 1 | 9-12 |
| CLN | 6 | 3 | 3 | 0 | 40-49 |
| EDU | 4 | 3 | 1 | 0 | 27-34 |
| PLT | 4 | 3 | 1 | 0 | 31-38 |
| **合计** | **56** | **27** | **26** | **3** | **约 361-458** |

> 合计取中位约 **410 人周**，不含第三方连接器认证、等保测评、行业合规咨询与客户实施。批次编排与并行策略见 [04-roadmap.md](04-roadmap.md)；本目录不做日历排期承诺。

---

## 附录 C：模块准入检查清单

任何模块进入路线或套件前，必须回答：

- [ ] 宿主域与 SoR 是否明确？是否新增了第二个写入方？
- [ ] 是否必须修改内核表？如必须，是否已降级为扩展表/JSONB？
- [ ] 核心实体是否带 `tenant_id`、审计字段、逻辑删除、版本号？
- [ ] API 是否遵循 `/api/{domain}/{vertical}/{resource}`，开放端点是否只做协议适配？
- [ ] 事件是否为过去式、是否带 `revision`/`effectiveAt`、是否登记 Schema？
- [ ] 依赖单元是否已开通？未开通时的降级行为是否定义？
- [ ] 是否可在私有化环境离线运行？连接器不可用时是否可手工补录？
- [ ] 是否有对应的套件清单字段（见 05 §2）与安装步骤？
- [ ] 工作量是否含测试、联调、文档与迁移脚本？
