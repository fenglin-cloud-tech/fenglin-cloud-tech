# 05 · 与套件工厂、连接器平台的衔接

> 目标：让 02 的模块**不是一堆文档**，而是能被套件工厂解析、安装、升级、计量，能被连接器平台绑定、认证、降级的能力单元。
> 现状基线：套件注册与安装编排已存在于 `backend/platform/tenant`（`suite_package` / `suite_package_version` / `suite_unit` / `suite_menu` / `suite_role_template` / `suite_kpi_template` / `suite_master_data` / `suite_sample_document` / `suite_feature_flag`，以及 `tenant_suite_install` / `tenant_suite_install_step` / `tenant_unit_subscription` / `tenant_entitlement` / `tenant_feature_flag`）；连接器平台对应中台 `fl-mid-ipaas`。本蓝图只定义**衔接契约**，不改代码、不建迁移。

---

## 1. 衔接总览

```
内容资产                     套件工厂                         运行时
────────────────────────────────────────────────────────────────────────────
02 模块目录  ──▶  extension.yaml / module manifest  ──▶  扩展包注册表
industry-suites/*/suite.yaml ──▶ suite manifest v2     ──▶  suite_package_version.manifest_json
                                 │
                                 ├─ VALIDATE / RESOLVE_EXTENSIONS
                                 ├─ MATERIALIZE_APPS / APPLY_ROLES
                                 ├─ APPLY_ENTITLEMENTS
                                 ├─ PROVISION_EXTENSION_SCHEMA
                                 ├─ BIND_CONNECTORS  ◀──▶  fl-mid-ipaas 连接器
                                 ├─ BOOTSTRAP_MASTER_DATA / KPI / SAMPLE_DOCS
                                 ├─ APPLY_DATA_SCOPE
                                 └─ PUBLISH_EVENT / ACTIVATE
                                 │
                                 ▼
                        tenant_suite_install / tenant_unit_subscription
                                 │
                                 ▼
                   工作台应用 + 域服务 + 扩展包 + 连接器 Worker
```

**三个事实源**：

| 事实源 | 位置 | 负责 | 消费方 |
| --- | --- | --- | --- |
| 单元目录 | `SuiteUnits`（47 个） | 平台研发 | 套件工厂、工作台、IAM |
| 模块目录 | `docs/industry-matrix/02-gap-module-catalog.md` + 各模块 `extension.yaml` | 产品规划 + 域研发 | 套件工厂、售前、实施 |
| 连接器目录 | `fl-mid-ipaas` 连接器注册表 | 平台研发 + 连接器组 | 套件工厂、行业模块 |

> 规则：套件只能引用**已登记**的单元、模块、连接器；未登记的能力不得写进 `suite.yaml`，否则 `VALIDATE` 直接失败。

---

## 2. 套件清单 v2（suite manifest）

### 2.1 为什么要升级

现有 `suite.yaml` 已能表达单元、菜单、角色、KPI、主数据、样例单据，但表达不了：

- 行业模块（扩展包/独立域）及其版本范围；
- 连接器依赖与降级策略；
- 能力要求（capability）与「是否闭环」；
- 数据范围维度、功能开关、兼容矩阵。

因此在不破坏现有字段的前提下，新增 `capabilities`、`extensions`、`domains`、`connectors`、`data_packs`、`data_scope`、`compatibility` 七组字段。旧套件不填这些字段时按「纯单元套件」处理，保持向后兼容。

### 2.2 字段定义

| 字段 | 必填 | 说明 | 示例 |
| --- | --- | --- | --- |
| `suite.code` | 是 | 套件编码，小写中划线 | `healthcare` |
| `suite.version` | 是 | 语义化版本 | `2.0.0` |
| `suite.industry_code` | 是 | 行业编码，与前端筛选一致 | `HEALTHCARE` |
| `suite.status` | 是 | `draft` / `review` / `published` / `deprecated` | `review` |
| `coverage.covered_units` | 是 | 必选单元数 | `29` |
| `capabilities[]` | 是 | 能力要求清单 | 见下 |
| `extensions[]` | 否 | 扩展包/独立域模块 | 见下 |
| `domains[]` | 否 | 独立域服务 | 见下 |
| `connectors[]` | 否 | 连接器依赖 | 见下 |
| `data_packs[]` | 否 | 行业数据集/指标包 | 见下 |
| `data_scope.dimensions[]` | 否 | 数据范围维度 | `legal_entity`、`campus` |
| `compatibility` | 是 | 平台/域版本范围 | 见下 |

#### capabilities

```yaml
capabilities:
  - code: patient.master_index
    name: 患者主索引
    module: CLN-V01
    required: true
    closure: core          # core | supporting
  - code: outpatient.visit
    name: 门诊就诊
    module: CLN-V02
    required: true
    closure: core
  - code: medical.insurance.settlement
    name: 医保结算
    module: FIN-V01
    required: true
    closure: core
```

> `closure: core` 表示该能力是「行业核心闭环」的组成部分。若任一 `core` 能力未交付，套件状态只能是 `BOUNDARY_ONLY`（仅运营后台），不得以「行业闭环」售卖。

#### extensions

```yaml
extensions:
  - code: FIN-V01
    version: "1.0.x"
    required: true
    host_domain: FIN
    host_version: ">=1.6.0 <2.0.0"
  - code: SCM-V05
    version: "1.0.x"
    required: true
    host_domain: SCM
    host_version: ">=1.4.0 <2.0.0"
```

#### domains

```yaml
domains:
  - code: CLN
    version: "1.0.x"
    required: true
    isolation: L2          # 医疗推荐独立实例
  - code: EDU
    version: "1.0.x"
    required: false
    isolation: L1
```

#### connectors

```yaml
connectors:
  - code: his-generic
    version: ">=2.0.0"
    required: false
    capability: patient.demographics
    fallback: manual_entry
  - code: lis-generic
    version: ">=1.5.0"
    required: true
    capability: lab.result
    fallback: manual_entry
  - code: insurance-platform
    version: ">=1.0.0"
    required: true
    capability: medical.insurance.claim
    fallback: offline_batch
```

#### data_packs

```yaml
data_packs:
  - code: ds_clinical
    version: "1.0.0"
    datasets: [ds_outpatient, ds_insurance]
    required: true
  - code: ds_medical_finance
    version: "1.0.0"
    datasets: [ds_medical_revenue]
    required: false
```

#### compatibility

```yaml
compatibility:
  platform: ">=2.4.0 <3.0.0"
  domains:
    FIN: ">=1.6.0 <2.0.0"
    SCM: ">=1.4.0 <2.0.0"
    CLN: ">=1.0.0 <2.0.0"
  connectors:
    lis-generic: ">=1.5.0"
```

### 2.3 兼容策略

| 场景 | 处理 |
| --- | --- |
| 旧套件无新字段 | 按「纯单元套件」加载，`extensions/domains/connectors` 为空，状态仍可 `published` |
| 新套件缺 `capabilities` | `VALIDATE` 失败；不允许发布 |
| `core` 能力模块未交付 | 套件可安装，但状态写为 `BOUNDARY_ONLY`，售前必须提示 |
| 新增可选能力 | 小版本升级，不改变已售组合 |
| 移除能力 | 大版本 + 双版本并行 ≥ 6 个月 |

---

## 3. 套件工厂安装编排

### 3.1 安装步骤（v2，14 步已实现）

安装步骤（`SuiteInstallService.INSTALL_STEPS`，已在 `feat/vertical-suites` 落地为 14 步）：

`VALIDATE` → `CREATE_INSTALL` → `RESOLVE_EXTENSIONS` → `MATERIALIZE_APPS` → `APPLY_ROLES` → `APPLY_ENTITLEMENTS` → `PROVISION_EXTENSION_SCHEMA` → `BIND_CONNECTORS` → `BOOTSTRAP_MASTER_DATA` → `BOOTSTRAP_KPI` → `SAMPLE_DOCS` → `APPLY_DATA_SCOPE` → `PUBLISH_EVENT` → `ACTIVATE`

**新步骤不改变原步骤语义**；旧套件未声明扩展与连接器时，对应步骤按 `SKIPPED` 处理。步骤排序同步更新于 `SuiteInstallRepository.findSteps` 与 `frontend/admin/src/mock/fixtures.js`。

| 顺序 | 步骤 | 新增 | 作用 | 失败处理 |
| --- | --- | --- | --- | --- |
| 1 | `VALIDATE` |  | 清单、单元、模块、版本、权限、连接器校验 | 终止，不建单 |
| 2 | `CREATE_INSTALL` |  | 建安装单，幂等键去重 | 终止 |
| 3 | `RESOLVE_EXTENSIONS` | ✅ | 解析扩展包/独立域依赖闭包，检查宿主版本 | 终止 |
| 4 | `MATERIALIZE_APPS` |  | 物化应用与菜单，含扩展包应用入口 | 回滚 |
| 5 | `APPLY_ROLES` |  | 下发角色模板与权限 | 回滚 |
| 6 | `APPLY_ENTITLEMENTS` |  | 写单元/扩展/域权益快照 | 回滚 |
| 7 | `PROVISION_EXTENSION_SCHEMA` | ✅ | 独立域建库/建 schema；扩展包建扩展表 | 回滚 |
| 8 | `BIND_CONNECTORS` | ✅ | 绑定连接器、映射、凭据引用；未就绪标记待配置 | 可跳过（能力降级） |
| 9 | `BOOTSTRAP_MASTER_DATA` |  | 导入主数据包（含扩展包主数据） | 回滚 |
| 10 | `BOOTSTRAP_KPI` |  | 启用指标与 KPI 卡（含行业数据集） | 回滚 |
| 11 | `SAMPLE_DOCS` |  | 样例单据与演示流程 | 可跳过 |
| 12 | `APPLY_DATA_SCOPE` | ✅ | 下发数据范围维度与默认规则 | 回滚 |
| 13 | `PUBLISH_EVENT` |  | 发布安装完成/失败事件 | 记录 |
| 14 | `ACTIVATE` |  | 激活租户套件实例与订阅 | 终止 |

### 3.2 升级步骤

现有升级步骤：`VALIDATE_UPGRADE` → `SNAPSHOT_CONFIG` → `APPLY_UNIT_ADD` → `APPLY_UNIT_DEPRECATE` → `APPLY_CONFIG` → `APPLY_ROLES` → `APPLY_KPI` → `PUBLISH_EVENT` → `FINALIZE`

v2 增加：

| 插入位置 | 步骤 | 作用 |
| --- | --- | --- |
| `SNAPSHOT_CONFIG` 后 | `CHECK_EXTENSION_COMPAT` | 检查扩展包/域/连接器版本矩阵 |
| `APPLY_CONFIG` 后 | `UPGRADE_EXTENSIONS` | 先升扩展包，再升宿主域；记录版本 |
| `UPGRADE_EXTENSIONS` 后 | `REBIND_CONNECTORS` | 连接器版本切换与双跑 |
| `APPLY_KPI` 后 | `VERIFY_CAPABILITIES` | 校验 `core` 能力仍可用，否则阻断激活 |

### 3.3 卸载步骤

现有：`VALIDATE` → `DISABLE_APPS` → `REVOKE_ENTITLEMENTS` → `DISABLE_ROLES` → `MARK_DISABLED` → `PUBLISH_EVENT` → `FINALIZE`

v2 增加：

| 插入位置 | 步骤 | 作用 |
| --- | --- | --- |
| `DISABLE_APPS` 前 | `UNBIND_CONNECTORS` | 解绑连接器，停止同步任务，保留数据快照 |
| `DISABLE_APPS` 前 | `DISABLE_EXTENSIONS` | 停用扩展包/独立域，保留数据不删 |
| `FINALIZE` 前 | `EXPORT_DATA`（可选） | 按合同导出业务数据 |

### 3.4 校验规则（VALIDATE 必查）

| 编号 | 规则 | 失败错误 |
| --- | --- | --- |
| V1 | `suite.code` 唯一，版本语义化 | `FL110101` |
| V2 | 所有单元在 `SuiteUnits` 目录中 | `FL110102` |
| V3 | 所有 `extensions[].code` 在模块目录中，且 `delivery_form` 匹配 | `FL110103` |
| V4 | 所有 `domains[].code` 已注册服务 | `FL110104` |
| V5 | 宿主域版本满足 `host_version` / `compatibility` | `FL110105` |
| V6 | 扩展依赖闭包完整（模块 requires 的单元/扩展均存在） | `FL110106` |
| V7 | `core` 能力模块状态为 `delivered`，或 `certified` 且带 `preview` 标记；否则标记 `BOUNDARY_ONLY` | 警告 `FL110201` |
| V8 | `required: true` 的连接器已注册且有可用版本 | 警告 `FL110202`（允许待配置） |
| V9 | 所有权限码在 IAM 中已定义 | `FL110107` |
| V10 | 菜单 `app_id` 与单元/扩展一一对应，无重复路由 | `FL110108` |
| V11 | 主数据包 CSV 列数与 `schema.yaml` 一致 | `FL110109` |
| V12 | KPI 引用的指标存在于指标目录 | `FL110110` |
| V13 | `data_scope.dimensions` 在平台支持列表中 | `FL110111` |
| V14 | 清单 checksum 与内容一致 | `FL110112` |

> 错误码沿用现有 `SuiteErrors` 风格；新增码需在契约文档登记，不在本蓝图内实现。

### 3.5 幂等与回滚

- 幂等键：`tenant_id + suite_code + suite_version + idempotency_key`，重复请求返回同一安装单。
- 步骤抢占：`(install_id, step_code)` 唯一，重复执行不产生第二份数据。
- 回滚：按步骤逆序补偿；已写入的主数据不物理删除，标记 `install_id` + `voided`。
- 安装报告：`GET /api/tenant/suite-installs/{id}` 返回步骤状态、耗时、错误、产物摘要。

---

## 4. 能力解析与依赖

### 4.1 解析算法

```
输入：suite manifest
1. 展开 units[]（必选/可选）
2. 展开 extensions[] / domains[]
3. 对每个模块读取 extension.yaml 的 requires_units / requires_extensions
4. 做拓扑排序，检测环
5. 检查版本约束（宿主域、平台、连接器）
6. 标记 core 能力可达性
输出：install plan（步骤 + 模块 + 单元 + 连接器 + 数据包）
```

### 4.2 冲突处理

| 冲突 | 处理 |
| --- | --- |
| 两个模块 require 同一宿主域不同主版本 | 拒绝安装，提示升级/降级 |
| 两个模块建同名表 | 拒绝，要求模块前缀隔离 |
| 两个套件对同一单元版本要求不同 | 取交集；无交集则拒绝，提示分租户部署 |
| 连接器版本不满足 | 允许安装但能力降级，售前必须声明 |
| 数据包同名不同版本 | 取最高兼容版本，记录来源 |

### 4.3 安装模式

| 模式 | 说明 | 适用 |
| --- | --- | --- |
| `TRIAL` | 仅核心单元 + 样例数据，不含扩展 | 试用 |
| `STANDARD` | 必选单元 + 必选扩展 + 必选连接器 | 正式 |
| `BOUNDARY` | 仅运营后台单元，`core` 能力不承诺 | 客户已有 HIS/教务/TMS |
| `CUSTOM` | 标准 + 可选模块组合 | 中大型客户 |

> `BOUNDARY` 模式是医疗/教育/物流售前最重要的模式：客户已有核心系统时，只卖运营后台 + 连接器，明确不替代核心系统。

---

## 5. 连接器平台（iPaaS）衔接

### 5.1 连接器分类

| 类型 | 连接器 | 方向 | 认证级别 | 典型能力 |
| --- | --- | --- | --- | --- |
| 临床 | `his-generic` | 双向 | C2 | 患者、挂号、医嘱、收费回写 |
| 临床 | `lis-generic` | 双向 | C2 | 检验申请、结果、危急值 |
| 临床 | `pacs-dicom` | 双向 | C2 | 检查申请、影像索引、报告 |
| 医保 | `insurance-platform` | 双向 | C2 | 医保目录、结算、回款 |
| 物流 | `gps-jt808` | 入站 | C1 | 定位、轨迹、报警 |
| 物流 | `tms-vendor` | 双向 | C2 | 运单、调度、回单 |
| 零售 | `ecommerce-oms` | 双向 | C2 | 商品、订单、退款、库存 |
| 建筑 | `bim-ifc` | 入站 | C1 | 模型、构件、碰撞结果 |
| 财务 | `bank-enterprise` | 双向 | C2 | 余额、支付、回单 |
| 财务 | `e-invoice` | 双向 | C2 | 开票、查验、红冲 |
| 通用 | `edi-generic` | 双向 | C1 | 报文、对账单 |

### 5.2 连接器契约

每个连接器必须提供：

```yaml
code: lis-generic
version: 1.5.0
system: 第三方 LIS
protocol: HL7v2 / HTTP
direction: bidirectional
auth:
  type: oauth2
  scopes: [lab.read, lab.write]
endpoints:
  base_url: https://lis.example.com
mapping:
  canonical: cln_lis_result
  rules: mapping/lis-result.yaml
schedule:
  mode: webhook            # webhook | poll | batch
  interval: 60s
idempotency:
  key: specimen_no + result_no
retry:
  max_attempts: 5
  backoff: exponential
dlq:
  enabled: true
  replay: true
rate_limit:
  qps: 50
observability:
  metrics: [success_rate, lag_seconds, error_topn]
data_classification: PHI
```

### 5.3 绑定与运行

| 阶段 | 动作 | 产物 |
| --- | --- | --- |
| 注册 | 平台组登记连接器、版本、能力 | `plt_connector` / `plt_connector_version` |
| 认证 | 沙箱验证、接口测试、脱敏数据 | 认证报告（C0-C3） |
| 绑定 | 租户选择连接器与凭据，绑定能力 | `plt_connector_binding` |
| 映射 | 配置字段映射、值转换、校验 | `plt_mapping_rule` |
| 同步 | 全量/增量、Webhook、批处理 | `plt_sync_job` |
| 监控 | 成功率、延迟、错误 Top N、告警 | 连接器看板 |
| 降级 | 熔断、队列、手工补录、回放 | 降级记录 |

### 5.4 认证级别

| 级别 | 含义 | 可用于 |
| --- | --- | --- |
| C0 | 沙箱可用，未认证 | 演示，不可生产 |
| C1 | 只读认证 | 数据同步、报表 |
| C2 | 读写认证 | 生产闭环 |
| C3 | 读写 + 回放 + 对账 | 核心系统对接（医保/银行） |

> 套件中 `required: true` 的连接器必须达到 C2；医疗医保、银行支付建议 C3。

### 5.5 降级策略

| 场景 | 降级 | 验收 |
| --- | --- | --- |
| LIS 不可用 | 检验结果手工录入，报告延后 | 手工录入可追溯 |
| PACS 不可用 | 只记录检查申请与报告状态 | 不阻断收费 |
| GPS 不可用 | 司机 App 定位/手工节点 | 轨迹完整率 ≥ 80% |
| 医保平台不可用 | 离线批处理 + 手工对账 | 差异可追溯 |
| 电商平台不可用 | 手工导入订单 | 订单可补录 |
| BIM 服务不可用 | 图纸/模型只读，版本留痕 | 不阻断施工 |

---

## 6. 数据、主数据与数据包

### 6.1 主数据归属

| 主数据 | SoR | 是否进 MDM | 说明 |
| --- | --- | --- | --- |
| 客户/供应商/物料/科目/项目/合同 | 现有 MDM | 是 | 复用现有分发 |
| 门店/项目部/网点/院区/校区 | 组织或行业扩展 | 视跨域使用 | 跨域使用则注册 MDM |
| 药品/耗材/教材/商品 SKU | SCM/CRM 扩展 | 是（跨域） | 需统一编码与分类 |
| 收费项目/医保目录 | FIN 扩展 | 是（医疗） | 地方政策版本化 |
| 课程/班级/患者 | EDU/CLN | 否（域内） | 独立域 SoR，不出 MDM |
| 承运商/经销商/执业资质 | SCM/CRM/HCM 扩展 | 是（跨域） | 需资质有效期 |

### 6.2 行业主数据包

沿用 `suite_master_data` 与 `master-data/schema.yaml`：

```yaml
data_set: med_fee_item
natural_key: item_code
owner_domain: FIN
apply_order: 30
columns:
  - {name: item_code, type: string, required: true}
  - {name: item_name, type: string, required: true}
  - {name: insurance_code, type: string, required: false}
  - {name: price, type: decimal, required: true}
```

规则：

1. 业务键列由导入器解析为外键，禁止直接写 ID。
2. 导入顺序按 `apply_order`，前置主数据不存在则失败。
3. 导入幂等：`tenant_id + data_set + natural_key` 唯一。
4. 导入可回滚：按 `install_id` 标记，不物理删除。
5. 数据包版本与套件版本绑定，升级不自动覆盖客户已改数据。

### 6.3 数据范围

- 套件清单声明 `data_scope.dimensions`，安装步骤 `APPLY_DATA_SCOPE` 下发默认规则。
- 默认规则：总部/集团看全部，分支机构看本节点；项目/门店/网点/院区/校区按成员关系。
- 数据范围变更走 `PLT-V02`，不由套件各自实现。

### 6.4 ID 映射

- 外部系统 ID 统一存 `fl_mid_mdm.id_mapping`（`source_system`、`source_id`、`entity_type`、`entity_id`）。
- 连接器不得把外部 ID 当主键；本地实体一律使用 ULID。
- 映射冲突（一码多实体）必须人工裁决，不允许自动覆盖。

---

## 7. 治理与发布

### 7.1 模块生命周期

| 状态 | 含义 | 可否进套件 |
| --- | --- | --- |
| `draft` | 规划中，字段不全 | 否 |
| `review` | 契约评审中 | 否 |
| `certified` | 通过契约/隔离/安装测试 | 是（可标 `preview`） |
| `delivered` | 已发布，有客户使用 | 是 |
| `deprecated` | 停止新增，保留 N-1 | 仅存量 |
| `retired` | 下线 | 否 |

### 7.2 发布门禁

模块进入 `certified` 前必须通过：

- [ ] 契约测试：API Schema、事件 Schema、错误码。
- [ ] 隔离测试：租户越权、数据范围、RLS 兜底。
- [ ] 安装测试：安装/升级/卸载/回滚四件套。
- [ ] 离线测试：连接器断开后的降级。
- [ ] 性能测试：单模块 P95 达标，不拖垮宿主。
- [ ] 安全测试：敏感字段加密/脱敏、审计。
- [ ] 文档：模块清单、实施手册、验收口径。

### 7.3 版本与下线

- 模块主版本不兼容时，必须双版本并行 ≥ 6 个月。
- 套件版本锁定模块版本；客户升级套件时才升级模块。
- 下线前 6 个月通知客户与实施伙伴，提供迁移工具。

---

## 8. 实施流程与 RACI

### 8.1 售前到复购

```
售前矩阵扫描（01） → 模块状态核对（02） → 边界声明（BOUNDARY/STANDARD）
   → 方案清单（suite manifest v2） → 沙箱安装（PLT-V01）
   → 连接器认证（PLT-V04） → 生产开通 → G1 场景验收 → G2 付费上线
   → 复购/升级（CHECK_EXTENSION_COMPAT → UPGRADE_EXTENSIONS）
```

### 8.2 RACI

| 活动 | 产品规划 | 域产品 | 平台研发 | 连接器组 | 实施 | 售前 |
| --- | --- | --- | --- | --- | --- | --- |
| 矩阵与模块目录 | A/R | C | C | C | I | C |
| 套件清单 | A | R | C | C | C | C |
| 模块契约 | C | A/R | C | C | I | I |
| 套件安装编排 | C | C | A/R | C | I | I |
| 连接器认证 | I | C | C | A/R | C | I |
| 行业主数据包 | C | A/R | I | I | C | I |
| 售前边界声明 | A | C | I | I | C | R |
| 客户验收 | I | C | I | C | A/R | C |

> A=负责批准，R=负责执行，C=被咨询，I=被通知。

---

## 9. 自检清单

打包前必须逐项确认：

- [ ] 01 的 47 个单元与 `SuiteUnits` 完全一致，无新增/缺失。
- [ ] 01 的 9 个缺失格与 02 的 P0 模块一一对应。
- [ ] 02 的模块编号唯一，优先级与附录 B 汇总一致。
- [ ] 02 的 API 路径符合 `/api/{domain}/{vertical}/...`，事件符合 `fl.{domain}.{vertical}...v{n}`。
- [ ] 03 的四种形态与 02 的「交付形态」一致。
- [ ] 04 的批次覆盖 02 的全部 P0 模块，无遗漏、无重复。
- [ ] 04 的 MVP 模块集与 02 的模块编号一致。
- [ ] 05 的安装步骤覆盖新增模块的注册、授权、建表、绑定、数据范围。
- [ ] 所有 `core` 能力均有对应模块与验收口径。
- [ ] 未在售前承诺任何 `draft`/`review` 模块。
- [ ] 文档中的套件数量（7 首发 + 3 候选）与 `industry-suites/` 一致。

---

## 10. 与现有代码/表的映射

| 现有对象 | 位置 | v2 衔接 |
| --- | --- | --- |
| `suite_package` | `backend/platform/tenant` V120 | 增加模块/能力摘要字段或存于 `manifest_json` |
| `suite_package_version` | 同上 | `manifest_json` 存 v2 清单；`compatibility_json` 存兼容矩阵 |
| `suite_unit` | 同上 | 单元清单不变；扩展模块单独登记 |
| `suite_menu` | 同上 | 扩展包菜单一并物化 |
| `suite_role_template` | 同上 | 扩展包角色模板复用 |
| `suite_kpi_template` | 同上 | 行业 KPI 与数据集绑定 |
| `suite_master_data` | 同上 | 行业主数据包 |
| `suite_sample_document` | 同上 | 行业演示单据 |
| `suite_feature_flag` | 同上 | 扩展包开关默认值 |
| `tenant_suite_install` / `_step` | V122 | 新增步骤码；安装报告 |
| `tenant_unit_subscription` | V122 | 单元 + 扩展权益 |
| `tenant_entitlement` | V122 | 扩展/连接器/数据包权益 |
| `tenant_feature_flag` | V122 | 套件开关下发 |
| `SuiteCatalogLoader` | `backend/platform/tenant` | 解析 v2 清单；兼容旧格式 |
| `SuiteInstallService` | 同上 | 新增步骤；幂等/回滚 |
| `SuiteUnits` | 同上 | 47 单元唯一目录 |
| `SuiteIntegrationGateway` | 同上 | 扩展应用物化、角色下发 |
| `fl-mid-ipaas` | `platform` | 连接器注册、映射、同步、Webhook |
| `wb_app` / `wb_app_subscription` | `backend/domains/workbench` | 扩展应用入口与订阅 |
| `ecosystem/contracts` | 仓库根 | 模块 API/事件 Schema 登记 |

> 本蓝图不修改上述表结构与代码；v2 字段优先放入现有 `manifest_json` / `compatibility_json` / `config_json`，避免新增迁移。若确需新增列，按 [07-数据库迁移版本规范.md](../architecture/07-数据库迁移版本规范.md) 单独走 ADR 与迁移评审。
