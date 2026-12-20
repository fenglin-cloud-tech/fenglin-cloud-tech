# 00 · 统一约定（Common Contract）

> 适用范围：`docs/vertical-prd/` 下全部模块 PRD 与 `contracts/*.yaml`。
> 上位依据：[docs/architecture/01-三层架构详细设计.md](../architecture/01-三层架构详细设计.md) §4.3、[docs/architecture/05-数据标准与事件机制.md](../architecture/05-数据标准与事件机制.md) §3-§11、`ecosystem/contracts/` 既有契约。
> 原则：**新模块不新增风格**。凡本文未覆盖的细节，按现有域契约（`ecosystem/contracts/openapi/scm.yaml`、`fin.yaml`）执行。

---

## 1. 文档结构模板（模块 PRD 必含九节）

| 章节 | 必填内容 |
| --- | --- |
| 1 范围与边界 | 目标、目标客户与规模、明确不做的事、与既有单元的边界 |
| 2 角色与权限 | 角色码（复用 IAM）、行业岗位映射、权限码、数据范围维度、敏感字段可见性 |
| 3 主流程 | 编号步骤 + 参与角色 + 系统动作 + 触发事件；一条可演示的端到端链路 |
| 4 异常流程 | 异常、触发条件、系统处理、是否阻断主链、返回错误码、降级方式 |
| 5 状态机 | 状态枚举、允许动作、前置条件、迁移后状态、副作用事件、非法迁移错误码 |
| 6 核心实体与字段 | 表名、字段、类型、必填、约束、索引/唯一键、SoR 归属、副本规则 |
| 7 REST API | 方法/路径/权限/幂等/并发控制、关键请求与响应字段、错误码清单 |
| 8 领域事件 | 事件类型、触发时机、payload 字段、生产/消费方、幂等键、`revision` 语义 |
| 9 页面清单 | page_id、标题、路由、权限、关键操作、空态/错误态/降级态 |
| 10 验收标准 | Given/When/Then 或编号表格，可被测试执行 |
| 11 依赖关系 | 依赖单元、扩展包/独立域、套件工厂安装步骤、连接器与降级、数据范围与合规 |

> 编号固定为「模块编号 + 中文名」；同一模块拆两篇时用 `a`/`b` 后缀，不新增模块编号。

---

## 2. 标识与编码

### 2.1 主键

| 对象 | 前缀 | 说明 |
| --- | --- | --- |
| 患者 | `pat_` | ULID，26 位，CLN 生成 |
| 患者标识 | `pid_` | 一个患者可有多个标识（身份证/医保/就诊卡） |
| 挂号单 | `reg_` | |
| 就诊 | `vis_` | |
| 医嘱 | `ord_` | |
| 病历文书 | `emr_` | |
| 处方 | `rx_` | |
| 收费单 | `chg_` | |
| 支付流水 | `mpp_` | 医疗支付 |
| 医保结算单 | `stl_` | |
| 医保申报单 | `clm_` | |
| 学生 | `stu_` | |
| 报名申请 | `apl_` | |
| 录取通知 | `ofr_` | |
| 课程 | `crs_` | |
| 教学班 | `cls_` | |
| 排课 | `sch_` | |
| 学费账单 | `tbl_` | |
| 缴费 | `tpy_` | |
| 退费 | `trf_` | |
| TMS 订单 | `tms_` | |
| 调度单 | `dsp_` | |
| 车次/行程 | `trip_` | |
| 计费单 | `fcl_` | |
| 对账单 | `frc_` | |

模块内辅助实体前缀（随模块契约登记）：`slot_`（号源）、`qt_`（队列票）、`mci_`（收费项目）、`chl_`（收费明细）、`lrs_`（检验结果索引）、`tsp_`（轨迹点）。

> 新前缀须在 `fl-mid-id` 注册后方可使用；**禁止**用外部系统 ID 作主键，外部 ID 存 `external_ref jsonb` 或 `fl_mid_mdm.id_mapping`。

### 2.2 业务单据号

`{域}{类型}{yyyyMMdd}{6 位序列}`，租户级号段（Redis 号段 + 数据库兜底），示例：

| 单据 | 规则 | 示例 |
| --- | --- | --- |
| 挂号单 | `REG` | `REG20261220000123` |
| 收费单 | `CHG` | `CHG20261220000123` |
| 医保结算单 | `STL` | `STL20261220000123` |
| 学费账单 | `TBL` | `TBL20261220000123` |
| 运输订单 | `TMS` | `TMS20261220000123` |
| 调度单 | `DSP` | `DSP20261220000123` |

### 2.3 枚举

- 全部**大写蛇形**：`PENDING_PAYMENT`、`PARTIALLY_REFUNDED`。
- 字典中心维护多语言与展示顺序；API 只传 code，不传中文。
- 状态枚举一经发布不得改名，只能新增；废弃状态保留并以 `DEPRECATED_` 前缀标注。

---

## 3. 字段类型与表结构

| 语义 | 类型 | API 表现 | 备注 |
| --- | --- | --- | --- |
| 金额 | `numeric(20,4)` | JSON number（4 位小数） | 币种单独字段 `currency char(3)`，默认 `CNY` |
| 单价/费率 | `numeric(20,6)` | JSON number | 医保比例、计费单价 |
| 数量 | `numeric(20,4)` | JSON number | 带 `unit` |
| 时间 | `timestamptz` | ISO-8601 UTC | 展示层转时区 |
| 业务日期 | `date` | `yyyy-MM-dd` | 挂号日、就诊日、账期 |
| 布尔 | `boolean` | `true/false` | 前缀 `is_`/`has_` |
| 枚举 | `varchar(32)` | string | 大写蛇形 |
| 扩展 | `jsonb` | object | 必须带 JSON Schema 约束 |

所有业务表必备字段（与架构 05 §4.2 一致）：

```sql
tenant_id    char(26)    NOT NULL,
id           char(26)    PRIMARY KEY,
created_at   timestamptz NOT NULL DEFAULT now(),
created_by   char(26)    NOT NULL,
updated_at   timestamptz NOT NULL DEFAULT now(),
updated_by   char(26)    NOT NULL,
version      integer     NOT NULL DEFAULT 0,   -- 乐观锁，API 以 If-Match / body.version 提交
deleted_at   timestamptz NULL,
deleted_by   char(26)    NULL,
src_system   varchar(32) NULL,                 -- 副本/连接器来源
synced_at    timestamptz NULL
```

约束：

1. 唯一键必须包含 `tenant_id`，如 `UNIQUE (tenant_id, registration_no)`。
2. 联合索引租户字段首位；高频查询按 `(tenant_id, status, business_date)` 建索引。
3. 不建数据库外键，应用层保证引用完整性。
4. 大表（挂号、轨迹、流水）按月分区或按租户哈希分区；轨迹、位置表按 `shipment_id` 聚簇。
5. 敏感字段（身份证、医保号、手机号、监护人）密文列 + `hash` 盲索引列，禁止明文。

---

## 4. API 约定

### 4.1 路径

| 形态 | 规则 | 示例 |
| --- | --- | --- |
| 内部 API（独立域） | `/api/{domain}/{resource}` | `/api/cln/patients`、`/api/edu/students` |
| 内部 API（扩展包） | `/api/{domain}/{vertical}/{resource}` | `/api/fin/medical/charges`、`/api/scm/tms/dispatches` |
| 开放 API | `/open/v1/{domain}/{vertical}/{resource}` | `/open/v1/cln/patients` |
| 动作 | 子资源 + 动词 | `POST /api/cln/registrations/{id}/cancel` |

资源复数、kebab-case；一个资源只允许一个写入路径；批量与复杂查询允许 `POST .../search`。

### 4.2 请求头

| Header | 必填 | 说明 |
| --- | --- | --- |
| `Authorization` | 是 | `Bearer <JWT>`，含 `tid`/`sub`/`cid`/`scope` |
| `X-FL-Tenant` | 是（服务间） | 网关从 JWT 派生并覆盖，客户端不可伪造 |
| `X-FL-Request-Id` | 是 | 全链路透传，落日志与响应体 |
| `X-FL-App-Id` | 是 | 调用方应用，如 `fl-cln-registration` |
| `Idempotency-Key` | 写接口必填 | 24h 内同键同参返回首次结果，参数不一致返回 `FLxxxx03` |
| `If-Match` 或 body `version` | 更新接口必填 | 乐观锁；不一致返回 `409 + FLxxxx03` |
| `X-FL-Api-Version` | 开放 API 可选 | 缺省取路径版本 |

### 4.3 响应体

```json
{ "code": "OK", "message": "success", "requestId": "b4f17812-fc2a-4a50-a2ba-890080b1ad51", "data": { } }
```

- 成功固定 `code=OK`；失败 `code` 为业务错误码，`data=null`，`message` 为可展示中文。
- 不返回堆栈；`requestId` 必返，用于工单定位。
- 分页响应 `data = { items, total, page, size, pages }`；`page` 缺省 1，`size` 缺省 20、上限 100，越界 `400 / FL100400`。
- 过滤 `filter[status]=PAID`、排序 `sort=-created_at`；字段白名单，未登记字段忽略。
- 并发写返回 `version`；客户端下次更新必须回传。

### 4.4 时间、金额与幂等

- 时间统一 UTC 传输；业务日期（挂号日、账期、学期）单独字段，禁止用时间戳代替。
- 金额不允许浮点累加；服务端以 `BigDecimal` 计算并做尾差调整（收费、计费、退费必须有尾差规则）。
- 写接口幂等键建议：`{resource}:{business_no}`，如 `cln.registration:REG20261220000123`。
- 重试语义：`GET/PUT/DELETE` 天然幂等；`POST` 必须带 `Idempotency-Key`，重复提交返回首次结果而非报错。

---

## 5. 错误码

### 5.1 结构

沿用现有 6 位结构：`FL` + `模块 2 位` + `0`（保留位）+ `类别 1 位` + `序号 2 位`。

| 类别位 | 语义 | HTTP |
| --- | --- | --- |
| 1 | 参数/格式/校验失败 | 400 |
| 2 | 业务状态冲突（重复、状态不允许） | 409 |
| 3 | 并发/一致性/版本冲突 | 409 或 422 |
| 4 | 未认证/越权/数据范围外 | 401 / 403 |
| 5 | 资源不存在（含跨租户不可见） | 404 |
| 6 | 权益/前置条件不满足（未订阅、未实名、未授权连接器） | 422 或 403 |
| 7 | 依赖不可用（连接器、下游域、队列） | 503 |
| 8 | 容量/限流/队列满 | 429 或 503 |
| 9 | 其他内部错误 | 500 |

### 5.2 段位分配（本目录占用）

| 段 | 归属 | 说明 |
| --- | --- | --- |
| `FL21` | CLN 临床域 | EMPI、挂号、就诊、医嘱/EMR、LIS/PACS 本地索引 |
| `FL22` | EDU 教务域 | 招生、学籍、教务排课、考务 |
| `FL23` | SCM 垂直扩展 | TMS 订单/调度、轨迹围栏、运费计费对账 |
| `FL24` | FIN 垂直扩展 | 医疗收费与医保结算、教育收费与退费 |

> 段位需在开放平台「错误码中心」登记后生效；`FL10/FL11/FL12` 等既有段不得复用。通用错误（`FL100400/401/403/404/409/422/500/503`）由平台统一返回，模块不得重复定义。

### 5.3 公共错误码（所有模块复用）

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL100400` | 400 | 参数或请求体格式非法 |
| `FL100401` | 401 | 未认证或租户上下文缺失 |
| `FL100403` | 403 | 无权限或数据范围外 |
| `FL100404` | 404 | 资源不存在（含跨租户不可见） |
| `FL100409` | 409 | 唯一键冲突或状态冲突 |
| `FL100422` | 422 | 业务前置条件不满足 |
| `FL100429` | 429 | 触发限流 |
| `FL100500` | 500 | 服务内部错误 |
| `FL100503` | 503 | 下游依赖不可用 |

---

## 6. 领域事件

### 6.1 信封

沿用 `ecosystem/contracts/events/event-envelope.schema.json`（必含 `eventId`/`eventType`/`schemaVersion`/`source`/`occurredAt`/`payload`，可选 `tenantId`/`actorId`/`actorName`/`clientId`/`requestId`）。业务字段放 `payload`，其中**必须**含：

| 字段 | 说明 |
| --- | --- |
| `revision` | 聚合版本号（与表 `version` 对齐），消费方丢弃小于已处理版本的乱序事件 |
| `effectiveAt` | 业务生效时间（如退费生效日、排课生效周），与 `occurredAt` 分离 |
| 业务主键 | 如 `patientId`、`registrationId`、`shipmentId` |

### 6.2 规则

1. 命名过去式：`created`/`updated`/`confirmed`/`signed`/`cancelled`/`delivered`/`reconciled`。
2. 生产：业务写入与 Outbox **同事务**；`topic = eventType`；分区键 `tenant_id + aggregate_id`。
3. 消费：按 `eventId` 幂等表 + `revision` 比较；失败指数退避，超过 5 次进 `.v1.dlq`（保留 30 天）。
4. 内容：只放事实与标识，不放证件号明文、不整表快照；单条 ≤ 64KB，超出用 `detailUrl`。
5. 兼容：新增可选字段升次版本；新增必填/删字段/改语义升主版本 + 双写过渡 ≥ 6 个月。
6. Schema 登记在 `ecosystem/contracts/events/`，CI 做兼容性检查；未登记事件不得上线。

### 6.3 Topic 与消费组

| 项 | 规则 | 示例 |
| --- | --- | --- |
| Topic | 与 eventType 一致 | `fl.cln.patient.created.v1` |
| 消费组 | `fl.{app}.{purpose}` | `fl.fin.medical-billing` |
| 死信 | `{topic}.dlq` | `fl.fin.medical.claim.submitted.v1.dlq` |

---

## 7. 权限与数据范围

### 7.1 权限

- 四层权限：菜单 → 操作 → 数据 → 字段。本目录只定义**操作权限码**与**数据范围维度**；字段级（敏感字段）由 PLT-V03 下发。
- 权限码在 IAM 登记后方可写入套件清单；未登记权限码导致 `VALIDATE` 失败（`FL110107`）。
- 角色码复用 IAM 既有角色（`TENANT_ADMIN`、`FINANCE_MANAGER` 等），行业岗位仅作展示映射；新增行业角色须先在 IAM 落库，不得只写在套件里。

### 7.2 数据范围（PLT-V02）

| 维度 | 医疗 | 教育 | 物流 |
| --- | --- | --- | --- |
| `legal_entity` | ✅ 法人/院区法人 | ✅ 法人/校区法人 | ✅ 法人 |
| `campus` | ✅ 院区 | ✅ 校区 | — |
| `department` | ✅ 科室 | ✅ 院系/教研室 | — |
| `site` | — | — | ✅ 网点/分拨中心 |
| `region` | — | — | ✅ 区域 |

规则：默认「总部看全部、分支机构看本节点、个人看本人」；应用层校验 + SQL 下推 + RLS 兜底三层一致；缓存 key 含数据范围指纹。

### 7.3 敏感数据

| 数据 | 处理 | 依据 |
| --- | --- | --- |
| 患者身份证/医保号/手机号 | AES-256-GCM 字段加密 + 盲索引 + 动态脱敏 + 访问审计 | PLT-V03、等保三级 |
| 病历/医嘱/处方 | 独立域存储；最小必要授权；导出审批；修改留痕 | 电子病历合规 |
| 学生/监护人 | 字段加密 + 数据范围；家长端仅见本人子女 | 未成年人信息保护 |
| 司机身份证/银行卡 | 加密 + 白名单接口 | 个人信息最小必要 |

**红线**：患者/学生明细数据不得进入 BI 明细层，BI 只接脱敏聚合结果。

---

## 8. 页面与菜单

| 项 | 规则 | 示例 |
| --- | --- | --- |
| 应用 ID | `fl-{domain}-{vertical}` | `fl-cln-registration` |
| 入口路由 | `/apps/{app}?tab={module}` | `/apps/cln?tab=registration` |
| 页签键 | `view_key` 小写下划线 | `queue_board` |
| 菜单权限 | 与操作权限一致，不新造展示权限 | `cln:registration:write` |
| 页面必备态 | 空态、加载态、错误态（带 `requestId`）、无权限态、降级态（连接器不可用） | — |
| 工作台 | 待办、消息、快捷入口由工作台聚合，不在业务页重复实现 | — |

新增应用与菜单由套件安装步骤 `MATERIALIZE_APPS` 物化；本目录只登记**页面清单**，不直接写 `wb_app`。

---

## 9. 套件工厂与连接器衔接

### 9.1 模块清单（`extension.yaml`）

每个模块必须可被 `RESOLVE_EXTENSIONS` 解析，字段见 `industry-matrix/03-extension-architecture.md` §3.2。本目录在各模块「依赖关系」节给出可直接复制的片段，至少包含：`code`、`host_domain`、`host_version`、`delivery_form`、`requires_units`、`requires_extensions`、`optional_connectors`、`entities`、`apis`、`events`、`permissions`、`feature_flags`、`data_scope_dimensions`。

### 9.2 套件安装步骤

本目录模块涉及的步骤与失败处理：

| 步骤 | 本目录关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | 单元/模块/权限/连接器是否登记 | 终止 |
| `RESOLVE_EXTENSIONS` | 模块依赖闭包与宿主版本 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 独立域建库；扩展包建扩展表 | 回滚 |
| `BIND_CONNECTORS` | HIS/LIS/PACS/医保/GPS 绑定 | 可跳过，能力降级 |
| `BOOTSTRAP_MASTER_DATA` | 收费项目、医保目录、课程、计费规则 | 回滚 |
| `APPLY_DATA_SCOPE` | 院区/校区/网点默认规则 | 回滚 |
| `VERIFY_CAPABILITIES`（升级） | `core` 能力仍可用 | 阻断激活 |

### 9.3 能力声明（`capabilities`）

`closure: core` 的模块未交付时，套件状态只能为 `BOUNDARY_ONLY`。本目录的 `core` 能力：

| 套件 | core 能力 |
| --- | --- |
| `healthcare` | `patient.master_index`(CLN-V01)、`outpatient.registration`(CLN-V02a)、`outpatient.visit`(CLN-V02b)、`outpatient.order_emr`(CLN-V03)、`medical.charge`(FIN-V01a)、`medical.insurance.settlement`(FIN-V01b) |
| `education` | `admission.enroll`(EDU-V03)、`student.status`(EDU-V02)、`academic.scheduling`(EDU-V01)、`tuition.billing`(FIN-V02) |
| `logistics` | `tms.order`(SCM-V01a)、`tms.dispatch`(SCM-V01b)、`tms.tracking`(SCM-V02)、`freight.billing`(SCM-V03) |

### 9.4 连接器

| 连接器 | 能力 | 认证级别 | 不可用时降级 |
| --- | --- | --- | --- |
| `his-generic` | 患者、挂号、收费回写 | C2 | 手工建档/手工补录，本地闭环继续 |
| `lis-generic` | 检验申请、结果、危急值 | C2 | 结果手工录入，报告延后，不阻断收费 |
| `pacs-dicom` | 检查申请、影像索引、报告 | C2 | 只记录申请与报告状态 |
| `insurance-platform` | 医保目录、结算、申报、回款 | C3 | 离线批处理 + 手工对账 |
| `gps-jt808` | 定位、轨迹、报警 | C1 | 司机 App 定位/手工节点，轨迹完整率 ≥ 80% |
| `tms-vendor` | 运单、调度、回单 | C2 | 手工导入运单 |
| `e-invoice` | 开票、查验、红冲 | C2 | 手工登记票号 |
| `bank-enterprise` | 余额、支付、回单 | C3 | 线下支付登记 |

连接器只持有映射与同步状态（`plt_connector*`），**不得写业务表**；业务写入一律走域 API。

---

## 10. 并发、幂等与一致性

| 场景 | 方案 |
| --- | --- |
| 同一患者重复建档 | 身份匹配（证件号 hash + 姓名 + 性别 + 出生日期）+ 唯一约束；冲突走合并，不自动覆盖 |
| 号源并发抢号 | 号源行 `version` 乐观锁 + 唯一键 `(tenant_id, slot_id, patient_id)` 防重复挂号；余量扣减失败返回 `FL210201` |
| 收费重复提交 | `Idempotency-Key` + 收费单号唯一键；重复请求返回首次结果 |
| 医保申报重发 | 申报批次号幂等 + 医保平台返回流水去重 |
| 排课冲突 | 教师/班级/教室三唯一约束 + 事务内冲突检测；冲突返回 `FL220201` |
| 调度重复派车 | 调度单 `version` + 车辆/司机时段唯一约束；冲突返回 `FL230201` |
| 跨域一致性 | 全部走「本地事务 + Outbox + 消费幂等」，禁止跨库分布式事务；失败补偿由各域定时任务重试 |

---

## 11. 术语

| 术语 | 含义 |
| --- | --- |
| EMPI | 患者主索引，Enterprise Master Patient Index |
| 号源 | 某医生/科室某时段可挂号名额 |
| 分诊 | 按病情与科室规则分配就诊队列 |
| 医嘱 | 医生下达的诊疗指令（检查、检验、处置、用药） |
| 收费项目 | 可计价的最小医疗服务/药品/耗材项 |
| 医保目录 | 医保可报销项目与支付比例的地方政策版本 |
| 结算清单 | 一次就诊的费用明细汇总，用于医保结算 |
| DRG/DIP | 按病种/病组付费方式（MVP 仅做模拟与预留） |
| 学籍 | 学生在校身份与状态 |
| 教学班 | 一门课程在某学期面向一组学生的授课单元 |
| 排课 | 教师、班级、教室、时段四要素的占用安排 |
| TMS | 运输管理系统 |
| 调度 | 将运输订单分配给车辆/司机并生成行程 |
| 电子围栏 | 地理边界，用于进出告警与偏航判断 |
| 计费规则 | 按重量/体积/里程/阶梯/附加费的运费计算规则 |
| 对账单 | 与客户或承运商按账期核对的运费明细 |
