# 丰麟云医疗（门诊诊疗 MVP）· UI/UX 设计说明

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-CLN-DOC-05 |
| 文档名称 | 丰麟云医疗（门诊诊疗 MVP）UI/UX 设计说明 |
| 产品名称 | 丰麟云医疗 · 门诊诊疗 MVP（垂直产品，套件 `healthcare` 2.0.0） |
| 基线 | `fenglin-cloud-tech` main `3bc3683` |
| 事实来源 | `frontend/apps/cln/src`（`App.vue`、`constants.js`、`permissions.js`、`api.js`、`backend.js`、`styles.css`、8 个视图组件、6 个 spec 文件共 49 个用例）；`industry-suites/healthcare/menus.yaml`、`roles.yaml`；`backend/domains/cln` 的 `ClnErrors`、`ChargeService`、`RegistrationService`、`OrderService` |
| 版本 | v1.0.0 |
| 状态 | 已评审（交付冻结） |
| 编写 | 业务域产品经理 |
| 评审 | 产品规划师（信息架构）、前端负责人（组件与令牌）、临床顾问（临床安全与文案） |
| 编制日期 | 2026-12-22 |

## 目录

- [1. 设计目标与原则](#1-设计目标与原则)
- [2. 信息架构](#2-信息架构)
- [3. 页面设计](#3-页面设计)
- [4. 核心交互流程](#4-核心交互流程)
- [5. 状态与反馈规范](#5-状态与反馈规范)
- [6. 视觉规范](#6-视觉规范)
- [7. 表单与校验规范](#7-表单与校验规范)
- [8. 可访问性与响应式](#8-可访问性与响应式)
- [9. 已知体验问题与改进建议](#9-已知体验问题与改进建议)
- [10. 变更记录](#10-变更记录)

---

## 1. 设计目标与原则

### 1.1 设计目标

本产品的界面目标是「一名挂号员、一名医生、一名收费员在不停手的情况下，不用培训超过 30 分钟即可完成当日主链」。因此不做通用后台式设计，而是按门诊真实工位（挂号窗口、诊室、收费窗口、医保办公室）组织页面；所有交互最终必须落到「数据已写入、事件已发出、金额可追溯」三个可验证结果上。

### 1.2 四条原则与落地证据

| 原则 | 含义 | 界面落地 | 代码证据 |
| --- | --- | --- | --- |
| 临床安全优先 | 任何有法律或诊疗风险的写操作都必须二次确认或前置校验，宁可阻断也不静默通过 | 病历签名前弹确认框；结束就诊前展示「结束就诊前检查」阻断清单；分诊降级必须填理由 | `EmrView.vue#signEmr` 的 `window.confirm`；`permissions.js#visitFinishBlockers`；`VisitView.vue` 分诊表单 `overrideReason` |
| 少点击 | 一个业务动作在一屏内完成，跨页用「带入」而不是让用户重新检索 | 挂号台三步同屏；结束就诊后自动带 `chargeId` 跳转收费台；患者时间线可直接跳就诊 | `RegistrationView.vue` 的「① 选择患者 / ② 选择号源 / ③ 确认挂号」；`VisitView.vue#submitFinish` 的 `navigate('charge', {chargeId})` |
| 状态显性 | 每个单据当前处于哪一步、下一步能做什么，必须在界面上可读，而不是靠记忆 | 状态徽标统一走 `StatusBadge` + `LABELS` 色调；按钮灰化时在 `title` 或按钮下方给出原因 | `StatusBadge.vue`；`chargeActionState.pay.reason` 渲染在收费台按钮下方 |
| 错误可恢复 | 失败必须告诉用户「改哪一步」，且不丢已填数据 | 错误条就地渲染在卡片内；表单值不清空；409 重复建档后自动触发一次查重并列出候选 | `PatientView.vue#submitCreate` 捕获 409 后调用 `checkDuplicate()`；各视图 `cln-alert danger` 局部渲染 |

### 1.3 设计边界（本期不提供）

| 项 | 现状 | 处理方式 |
| --- | --- | --- |
| 打印（挂号条、发票、病历） | 无打印样式与打印组件，`@media print` 未定义 | 界面上不出现「打印」按钮，避免承诺；凭条为屏幕内 `.cln-receipt` 区块 |
| 候诊大屏 / 语音叫号 | 无大屏视图，叫号结果仅在队列看板内可见 | 叫号后 toast 提示，靠 `fl.cln.queue.called.v1` 事件由外部大屏消费 |
| 电子签名板 / CA 签章 | 无手写板、无 CA；签名仅为内容摘要留痕 | 签名提交 `signatureMethod: PASSWORD` 并记录，界面文案写「签名留痕」不写「电子签章」 |
| 深色模式 / 高对比度主题 | 仅一套浅色主题 + 深色顶栏与侧栏 | 不支持，作为后续项 |
| 移动端 App | 仅响应式 Web，900px 以下折叠导航 | 声明为「窄屏可读」，不声明「移动端可用」 |

---

## 2. 信息架构

### 2.1 五个导航组与八个页签

导航由 `constants.js` 的 `NAV_GROUPS` 声明，页签可见性由 `tab.anyOf` 与当前权限集求交（`permissions.js#visibleTabs`）。页签 key 同时是 URL 参数 `?tab=` 的取值。

| 导航组 | 组 key | 页签 | 页签 key | 可见所需权限（任一） | 承载组件 |
| --- | --- | --- | --- | --- | --- |
| 诊疗运营 | `operation` | 诊疗总览 | `overview` | `cln:patient:read`、`cln:visit:read`、`fin:medical:read` | `OverviewView.vue` |
| 患者中心 | `patient` | 患者主索引 | `patient` | `cln:patient:read` | `PatientView.vue` |
| 门诊业务 | `outpatient` | 号源与挂号 | `registration` | `cln:registration:read`、`cln:schedule:read` | `RegistrationView.vue` |
| 门诊业务 | `outpatient` | 就诊与叫号 | `visit` | `cln:visit:read` | `VisitView.vue` |
| 临床诊疗 | `clinical` | 医嘱与病历 | `emr` | `cln:order:read`、`cln:emr:read` | `EmrView.vue` |
| 临床诊疗 | `clinical` | 检验与影像 | `results` | `cln:lis:read`、`cln:pacs:read` | `ResultsView.vue` |
| 财务医保 | `finance` | 医疗收费 | `charge` | `fin:medical:read` | `ChargeView.vue` |
| 财务医保 | `finance` | 医保结算 | `insurance` | `fin:medical:read` | `InsuranceView.vue` |

### 2.2 信息架构图

```mermaid
flowchart LR
    APP[丰麟云医疗 门诊诊疗 MVP] --> G1[诊疗运营]
    APP --> G2[患者中心]
    APP --> G3[门诊业务]
    APP --> G4[临床诊疗]
    APP --> G5[财务医保]
    G1 --> T1[诊疗总览]
    G2 --> T2[患者主索引]
    G3 --> T3[号源与挂号]
    G3 --> T4[就诊与叫号]
    G4 --> T5[医嘱与病历]
    G4 --> T6[检验与影像]
    G5 --> T7[医疗收费]
    G5 --> T8[医保结算]
    T1 --> T1A[今日号源结构]
    T1 --> T1B[今日候诊队列]
    T1 --> T1C[门诊闭环入口]
    T2 --> T2A[患者检索]
    T2 --> T2B[患者建档与查重]
    T2 --> T2C[患者详情与时间线]
    T2 --> T2D[合并与拆分]
    T3 --> T3A[号源看板]
    T3 --> T3B[挂号台]
    T3 --> T3C[挂号记录]
    T4 --> T4A[队列看板]
    T4 --> T4B[就诊列表]
    T4 --> T4C[就诊工作台]
    T5 --> T5A[待处理就诊]
    T5 --> T5B[医嘱与门诊病历]
    T6 --> T6A[检验结果]
    T6 --> T6B[影像报告]
    T6 --> T6C[患者结果时间线]
    T7 --> T7A[收费台]
    T7 --> T7B[待收费与已收费]
    T7 --> T7C[收费项目与价表]
    T7 --> T7D[日结]
    T8 --> T8A[结算台]
    T8 --> T8B[结算单]
    T8 --> T8C[申报批次]
    T8 --> T8D[回款对账]
    T8 --> T8E[医保目录]
    T8 --> T8F[DRG 模拟]
```

### 2.3 角色与页签可见性矩阵

数据来自 `constants.js#PERSONAS` 的权限清单，经 `visibleTabs` 推导；「推导模式」列来自 `resolveViewMode`。● 可见，— 不可见。

| 演示角色 | 总览 | 患者主索引 | 号源与挂号 | 就诊与叫号 | 医嘱与病历 | 检验与影像 | 医疗收费 | 医保结算 | 推导模式 | 生效权限数 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 信息科管理员 | ● | ● | ● | ● | ● | ● | ● | ● | `full` | 33 |
| 挂号员 | ● | ● | ● | ● | — | — | — | — | `frontdesk` | 8 |
| 门诊医生 | ● | ● | — | ● | ● | ● | ● | ● | `clinical` | 13 |
| 分诊护士 | ● | ● | — | ● | ● | ● | — | — | `frontdesk` | 8 |
| 收费员 | ● | ● | — | ● | — | — | ● | ● | `readonly`（见 §5.2） | 6 |
| 医保专员 | ● | ● | — | ● | — | — | ● | ● | `readonly`（见 §5.2） | 7 |
| 质控只读 | ● | ● | — | ● | ● | ● | ● | ● | `readonly` | 7 |

> 两处必须注意：① 门诊医生具备 `fin:medical:read`，因此能看到「医疗收费」「医保结算」两个页签，进入后所有写按钮均隐藏或灰化；② 收费员与医保专员按现行 `resolveViewMode` 判定落不到 `finance`，属语义缺陷，详见 §5.2 与 §9 的 UX-04。

### 2.4 路由与上下文约定

| 参数 | 作用 | 缺省行为 | 代码位置 |
| --- | --- | --- | --- |
| `?tab=` | 直接打开某个页签 | 取当前权限下第一个可见页签，否则 `overview` | `App.vue` `initialTab` / `allowedTabs` |
| `?persona=` | 演示模式下切换演示视角 | `admin` | `App.vue#initialPersona`，仅 `PERSONAS` 中存在的 key 生效 |
| `?clnMock=0/1`（兼容 `?mock=`） | 切换演示数据与真实接口 | 有令牌走真实接口，无令牌走演示数据 | `api.js#isMockEnabled` |
| 院区 / 科室 / 医生 | 不写死在页面，来自 `GET /api/cln/schedule-slots` 当日聚合 + `GET /api/cln/org/options` | 字典不可用时回退为号源聚合结果 | `App.vue#loadOrg` |
| 页内二级视图 | `号源看板/挂号台/挂号记录` 等子导航，不进入 URL | 默认第一个子视图 | 各视图 `view` 变量 |

---

## 3. 页面设计

八个小节均按「目标用户 / 布局分区 / 核心信息 / 主操作 / 空态·加载·错误态 / 权限态与禁用原因 / 关键字段与校验 / 关联接口与错误码」八项展开，区域名称取自 `.vue` 模板中的真实标题。

### 3.1 诊疗总览（`overview`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 全角色；门诊主任与信息科用于开场演示与晨会看板 |
| 布局分区 | 顶部页头（kicker `OUTPATIENT OVERVIEW` + 日期 chip + 「刷新组织」）→ 四张统计卡（今日号源 / 当前候诊 / 今日挂号 / 待收自付）→ 双列区（今日号源结构、今日候诊队列）→ 门诊闭环入口 → 闭环状态说明 |
| 核心信息 | 号源总数与已发布数、余量、候诊人数与预计等待、今日挂号与已签到人次、待收自付金额与已结算基金；按科室汇总的号源数与可约余量 |
| 主操作 | 「进入号源」「进入叫号」两个卡片级跳转；七张「门诊闭环入口」动作卡（按权限过滤）；顶部「刷新组织」重新拉取院区科室 |
| 空态 / 加载 / 错误态 | 加载：`加载中…` 占位；号源空态「今日暂无号源，请先在「号源与挂号」生成并发布号源。」；队列空态「暂无科室上下文，请先在号源中维护科室。」与「当前没有候诊患者。」；错误：顶部 `cln-alert danger` + 「重试」按钮 |
| 权限态 | 动作卡按 `can(permission)` 过滤（如无 `cln:patient:read` 不出现「患者建档与查重」）；统计卡不做权限区分，全部角色可见；组织加载失败时页头出现「组织上下文未就绪」标签，`title` 带原始错误 |
| 关键字段与校验 | `available = capacity − booked − held`；`estimatedWaitMinutes = 候诊数 × 5`；待收自付只累计 `PENDING_PAYMENT`/`DRAFT` 收费单的 `selfPayAmount`；基金只累计 `CONFIRMED/CLAIMED/RECONCILED` 结算单 |
| 关联接口与错误码 | `GET /api/cln/schedule-slots`、`GET /api/cln/queues`、`GET /api/cln/org/options`；失败直出 `message`，常见 403 `FL210401`（院区范围）、503 `FL210731`（组织/依赖不可用） |

### 3.2 患者主索引（`patient`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 挂号员（建档与查重）、病案数据管理员（合并/拆分）、医生（查既往就诊） |
| 布局分区 | 左列「患者检索」（关键字 + 主索引状态 + 查询/重置 + 分页 + 表格）；右列「患者建档」或「患者详情」二态切换；三个弹窗「合并主索引」「拆分主索引」「追加患者标识」 |
| 核心信息 | 患者号、姓名、性别/年龄、脱敏证件号、医保类型、状态徽标；详情页的证件号/手机号脱敏值、出生日期、主院区、合并指向、版本号、就诊时间线、疑似重复主索引 |
| 主操作 | 「新建建档」→「查重」→「保存建档」；「使用该患者」；「合并」「拆分」「追加标识」；时间线中「查看就诊」跳转 |
| 空态 / 加载 / 错误态 | 列表空态「没有匹配的患者。可调整关键字，或使用「新建建档」并先查重。」；详情空态「从左侧选择患者查看主索引、标识与就诊时间线。」；查重结果区展示 `matchType`（EXACT/CANDIDATES/NONE）与候选匹配度百分比；错误就地红条，409 时自动重新查重 |
| 权限态 | 「新建建档」「追加标识」需 `cln:patient:write`；「合并」「拆分」需 `cln:patient:merge`，无权限时按钮不渲染；`cln:patient:export` 前端无入口（导出未实现） |
| 关键字段与校验 | 姓名、性别、出生日期、证件类型、证件号为必填；「已向患者说明隐私政策并取得授权（必需）」未勾选时前端直接拦截「需取得患者隐私授权后才能建档」；身份证 `/^\d{17}[\dXx]$/`，其他证件 `/^[A-Za-z0-9-]{4,64}$/`；出生日期 `max=今天`；合并必须勾选「我已知晓合并不可直接逆向，需通过拆分回滚」 |
| 关联接口与错误码 | `GET/POST /api/cln/patients`、`POST /patients/match`、`PUT /patients/{id}`、`/merge`、`/split`、`/identifiers`、`GET /timeline`；`FL210201`（重复建档）、`FL210202`（合并目标非法）、`FL210203`（进行中就诊禁止合并）、`FL210205`（主标识冲突）、`FL210301`（版本冲突）、`FL210422`（授权/监护人/校验位） |
| 已知限制 | 建档表单无「过敏摘要」「地址省市区」结构化输入（仅一个「详细地址」文本框，写入 `address.detail`）；患者照片字段恒为 NULL，界面不展示 |

### 3.3 号源与挂号（`registration`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 挂号员、导医；号源的生成与发布通常由信息科或号源管理员完成 |
| 布局分区 | 子导航「号源看板 / 挂号台 / 挂号记录」；号源看板为筛选条 + `.cln-slot-grid` 号源卡；挂号台为左右双列「① 选择患者」「② 选择号源」与「③ 确认挂号」+「挂号凭条」；挂号记录为表格页；三个弹窗「批量生成号源」「退号」「改约」 |
| 核心信息 | 号源卡：医生、状态、科室/院区/时段与起止时间、号别、挂号费、余量比值与进度条；凭条：挂号单号、科室医生、就诊时段、排队号、挂号费、收费状态、收费单号 |
| 主操作 | 「批量生成号源」「发布」「停诊」「去挂号」；「检索」患者 → 选号源 → 「确认挂号」→「去收费」「签到」「退号」「改约」；「按标识查询」挂号单 |
| 空态 / 加载 / 错误态 | 号源空态「{日期} 暂无号源。可切换日期，或由号源管理员批量生成并发布。」；挂号台空态「该日期没有可约号源。」；检索无结果「未找到患者，请先在「患者主索引」建档」；错误在卡片内红条，退号/改约错误在弹窗内红条且不清空已填原因 |
| 权限态 | 「批量生成号源」需 `cln:schedule:write`；「发布」「停诊」同样只判 `schedule:write`（后端要求 `cln:schedule:publish`，见 UX-01）；「签到」「改约」需 `cln:registration:write`；「退号」需 `cln:registration:cancel`；灰化按钮通过 `title` 给出原因，如「患者已签到，退号前需先取消就诊」 |
| 关键字段与校验 | 生成号源：院区/科室/医生/医生姓名/日期/时段/号别必填，号源数输入 `min=1 max=200`（后端上限 10000），挂号费 `min=0`；退号：原因必填 + 「同步退还挂号费」勾选；改约：目标号源必选、仅列当日 `PUBLISHED` 且余量 > 0 |
| 关联接口与错误码 | `GET/POST /api/cln/schedule-slots`、`/publish`、`/{id}/close`、`POST/GET /api/cln/registrations`、`/cancel`、`/reassign`、`/{id}/check-in`；`FL210111`、`FL210211`、`FL210212`、`FL210213`、`FL210214`、`FL210215`、`FL210221`、`FL210222`、`FL210611` |
| 已知限制 | 「停诊」原因使用浏览器 `window.prompt` 采集，无法校验长度与措辞；号源看板不支持批量勾选发布（接口支持 `slotIds[]`，界面仅单条发布） |

### 3.4 就诊与叫号（`visit`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 分诊护士（叫号、过号、分诊）、门诊医生（接诊、结束就诊、转诊） |
| 布局分区 | 子导航「队列看板 / 就诊列表」；页头含科室/日期/刷新与「30 秒自动刷新」勾选；队列看板含「当前叫号」条、叫号卡片区、`候诊队列` 网格；就诊列表为表格；弹窗「就诊工作台」（含「结束就诊前检查」）、「分诊记录」、「转诊」 |
| 核心信息 | 当前叫号号码串与预计等待；每张队列票的排队号、患者、医生、优先级、叫号次数与叫号时间；就诊工作台的就诊类型、分诊级别、医嘱数、病历状态、收费单、开始/结束时间 |
| 主操作 | 「叫号」「过号」「完成」「分诊」「接诊」；工作台「进入医嘱与病历」「结束就诊」「转诊」；「精确查询」按就诊标识定位 |
| 空态 / 加载 / 错误态 | 「请选择科室查看队列。科室列表来自号源数据，如为空请先维护号源。」；「暂无正在叫号的患者。」；「当前没有候诊患者。」；加载时 `队列加载中…`；错误顶部红条；无阻断项时「暂无阻断项，可以结束就诊。」（绿条） |
| 权限态 | 叫号/过号/完成需 `cln:queue:call`；「分诊」判断字符串 `cln:visit:triage`（后端为 `cln:triage:write`）；「接诊」需 `cln:visit:start`；「结束就诊」「转诊」仅按状态判断、**未受权限控制**（`finishActionVisible` 已计算但模板未使用，见 UX-03） |
| 关键字段与校验 | 分诊：分诊级别必填，体温/脉搏/呼吸/收缩压/舒张压/身高/体重/疼痛评分为数字输入（前端未做范围校验，仅疼痛评分 `min=0 max=10`），降级理由为文本；结束就诊：诊断摘要、是否复诊、复诊天数（勾选复诊后必填）；转诊：目标科室与原因必填 |
| 关联接口与错误码 | `GET /api/cln/queues`、`POST /queue-tickets/{id}/call|skip|complete`、`POST /api/cln/visits`、`GET /visits/{id}`、`POST /visits/{id}/triage|finish|transfer`；`FL210223`、`FL210224`、`FL210225`、`FL210321`、`FL210421`、`FL210621`、`FL210622`、`FL210623` |

### 3.5 医嘱与病历（`emr`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 门诊医生（主）、分诊护士（执行）、质控只读（查阅） |
| 布局分区 | 左右双列：左「待处理就诊」（就诊标识定位 + 就诊中优先、其次候诊的列表）；右「医嘱与门诊病历」含 `医嘱（n）` 表格、`门诊病历` 区、`诊断` 行编辑区、「历史版本」；弹窗「开医嘱」（收费项目检索 + 单条录入 + `待提交医嘱（n）` 表格） |
| 核心信息 | 医嘱类型、项目名、数量单位、金额、状态；病历状态徽标、版本号与签名时间；诊断的 ICD 编码/名称/主要次要/确诊疑似；历史版本 `v{n} · 原因 · 时间` |
| 主操作 | 「开医嘱」→「加入医嘱」→「批量提交医嘱」；行内「提交」「执行」「停嘱」「作废」；「保存草稿」「病历签名」「修订病历」；「套用」模板 |
| 空态 / 加载 / 错误态 | 「暂无待处理就诊。」；「选择就诊后在此开医嘱、写病历与签名。」；「暂无医嘱。」；「尚未创建病历」；部分成功时红条列出「第 n 条：原因」并 toast「部分医嘱被拒绝：n 条」；已签名后提示「病历已签名，只读；如需修改请使用「修订病历」生成新版本。」 |
| 权限态 | 「开医嘱」需 `cln:order:write` 且就诊为 `IN_PROGRESS`；四个医嘱动作分别判 `order:write`/`order:cancel`/`order:execute`，灰化时 `title` 给出「医嘱{状态}，不可提交」等；「保存草稿」需 `cln:emr:write`；「病历签名」需 `cln:emr:sign` 且 `emrState.sign.allowed`；「修订病历」需 `cln:emr:write` 且病历为 `SIGNED/AMENDED` |
| 关键字段与校验 | 收费项目必选；数量 `min=0.01`；处方类必须填剂量与频次（前端不拦，后端行级返回 `FL210131`）；天数 `min=1`；单次提交 ≤50 行（前端未限，超限整体返回 `FL210131`「单次最多提交 50 行医嘱」）；签名前端不校验主诉/诊断，后端返回 `FL210632` |
| 关联接口与错误码 | `POST /api/cln/orders`、`/orders/{id}/submit|execute|stop|cancel`、`GET /visits/{id}/orders`、`POST/GET/PUT /api/cln/emr/documents`、`/sign`、`/amend`、`GET /emr/templates`、`GET /api/fin/medical/items`；`FL210131`、`FL210231`、`FL210232`、`FL210233`、`FL210234`、`FL210236`、`FL210331`、`FL210431`、`FL210632` |
| 已知限制 | 病历六字段中界面仅提供主诉、现病史与诊断，既往史、体格检查、治疗计划无输入控件（接口支持）；真实模式无就诊医嘱列表接口，页面只显示本次会话新开医嘱 |

### 3.6 检验与影像（`results`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 门诊医生（主）、分诊护士、质控只读；「回写」按钮面向连接器管理员 |
| 布局分区 | 「患者结果检索」卡（关键字 + 检索 + 选中患者条 + 右上「检验结果回写」「影像报告回写」）→ 双列「检验结果（LIS）」「影像报告（PACS）」→ 跨列「患者结果时间线」；两个回写弹窗 |
| 核心信息 | 检验报告的标本号、报告时间、`危急值` 标签、项目/结果/单位/参考范围/标记；影像报告的模态、版本、结论、StudyInstanceUID、报告外链；时间线事件标题、详情、时间与类型 |
| 主操作 | 「检索」并选择患者；「打开影像报告」外链；「提交回写」（连接器或手工补录） |
| 空态 / 加载 / 错误态 | 「未找到患者」；「选择患者后查看检验与影像结果。」；「暂无检验结果。可点击「检验结果回写」由连接器或手工补录。」；「暂无时间线事件。」；回写成功 toast 区分「已接收」与「已存在，按幂等返回」 |
| 权限态 | 卡片渲染需 `cln:lis:read` / `cln:pacs:read`；回写按钮判 `cln:lis:write` / `cln:pacs:write`，而后端为 `cln:connector:write`，两码不一致（UX-01） |
| 关键字段与校验 | 回写：标本号必填、结果号必填；影像：StudyInstanceUID 必填、就诊标识必填（否则「影像报告需关联就诊标识，便于患者时间线归集」）；异常标记枚举 `N/H/L/HH/LL` |
| 关联接口与错误码 | `GET /api/cln/lis/results`、`/lis/results/{id}`、`/pacs/reports`、`/pacs/reports/{id}`、`POST /api/cln/lis/results`、`/pacs/reports`、`GET /patients/{id}/timeline`；`FL210131`（缺 patientId/visitId）、`FL210141`、`FL210532`、`FL210533`、`FL210541`、`FL210641` |
| 已知限制 | 真实模式明细查询不在契约内，仅展示时间线索引并给出提示；无「仅看异常」开关（接口支持 `abnormalOnly`）；无危急值强提醒弹窗，仅红色标签 |

### 3.7 医疗收费（`charge`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 收费员（主）、收费主管（退费审批）、医保专员（查看自付口径） |
| 布局分区 | 子导航「收费台 / 待收费 已收费 / 收费项目与价表 / 日结」；收费台含调单条 + `收费台` 主体（金额五宫格 + 明细表 + 左「试算与支付」「混合支付」+ 右「退费记录」）；「收费凭条」；四张弹窗「新建收费单」「新增收费项目」「调价」「发起退费」「作废收费单」 |
| 核心信息 | 收费单号与患者、开单版本、收费状态与票据状态；合计/医保基金/个人自付/已收/已退五段金额；明细的医保类别、自付比例、明细状态；试算的合计/基金/个人账户/自付/尾差 |
| 主操作 | 「调单」「新建收费单」；「收费试算」；「增加支付方式」→「确认收款」；「发起退费」「开票」「作废」；「调价」；「生成日结」 |
| 空态 / 加载 / 错误态 | 「输入收费单标识调单；或在「待收费 / 已收费」中演示模式选择单据。」；「暂无退费单。」；「暂无日结单。」；支付不平就地红字「（需一致）」并在提交前拦截「支付合计 X 与应收自付 Y 不一致」；灰化时按钮下方输出 `chargeActionState.pay.reason` |
| 权限态 | 「新建收费单」「试算」「收款」「开票」判 `fin:medical:charge`；「发起退费」「作废」「新增项目」「调价」判 `fin:medical:write`；退费审批「通过/驳回」判 `fin:medical:refund:approve` 且仅对 `PENDING_APPROVAL` 显示 |
| 关键字段与校验 | 支付金额 `step=0.01` 且合计须与界面应收一致（判定阈值 ±0.01）；退费金额默认取「实收 − 已退」，原因必填；日结须填收费员标识；项目新增需编码、名称、类别、医保类别；调价需新价格与生效日期 |
| 关联接口与错误码 | `GET /api/fin/medical/charges`、`/{id}`、`/charges/draft-lines`、`/charges/{id}/preview`、`/pay`、`/cancel`、`/refunds`、`/refunds/{id}/approve`、`/charges/{id}/invoice`、`/day-closes`、`/items`、`/items/{id}/prices`；`FL240101`、`FL240201`、`FL240202`、`FL240203`、`FL240204`、`FL240205`、`FL240206`、`FL240301`、`FL240401`、`FL240601` |
| 已知限制 | 界面应收口径取 `selfPayAmount`，后端校验口径为 `totalAmount`（UX-02）；日结未提供长短款金额与原因输入（UX-09）；收费单列表与退费记录在真实模式下依赖契约外查询 |

### 3.8 医保结算（`insurance`）

| 维度 | 内容 |
| --- | --- |
| 目标用户 | 医保专员（主）、医保主管、医保办审核 |
| 布局分区 | 子导航六项「结算台 / 结算单 / 申报批次 / 回款对账 / 医保目录 / DRG 模拟」；结算台含调单条 + 收费单/就诊/地区/政策四字段筛选 + 「医保结算单」凭条；回款对账为左右双列「回款登记」「对账差异」；弹窗「生成申报批次」「处理对账差异」「新增医保目录版本」「收费项目医保映射」 |
| 核心信息 | 预结算四色分段带（合计、医保基金、个人账户、个人自付、起付线、报销比例）与明细（医保编码、等级、金额、基金、自付、拒付原因）；结算单的基金/账户/自付与 `平台流水`；批次结算单数、总额、基金、平台批次号、拒付原因；差异的类型、金额、状态 |
| 主操作 | 「预结算」→「生成结算单」→「正式结算」「撤销结算」；「查看收费单」；「生成申报批次」「提交申报」；「登记回款」；差异「处理」；「新增目录」「项目映射」；「开始模拟」 |
| 空态 / 加载 / 错误态 | 「暂无结算单。」「暂无申报批次。」「暂无对账差异。」「暂无可申报的已结算单。」「该就诊暂无可用病组，需先完成主诊断与费用归集。」；预结算校验缺项时提示「收费单与就诊标识必填，可从医疗收费带入」「医保地区编码必填」 |
| 权限态 | 预结算/「生成结算单」/「正式结算」判 `fin:medical:settle`；「生成申报批次」「提交申报」判 `fin:medical:claim`；「登记回款」与差异处理判 `fin:medical:reconcile`；「新增目录」「项目映射」判 `fin:medical:catalog:write`；结算单动作另受 `settlementActionState` 状态约束并在按钮下方输出原因 |
| 关键字段与校验 | 收费单标识、就诊标识、地区编码必填；政策版本可空（取参保地生效版本）；目录唯一键为参保地+政策版本+目录类型+医保编码；自付比例 `min=0 max=1`；核销须填凭证号（后端 `FL240111`） |
| 关联接口与错误码 | `/api/fin/medical/insurance/settlements/preview`、`/settlements/estimate`、`/insurance/settlements`、`/{id}/confirm`、`/void`、`/insurance/claims`、`/claims/{id}/submit`、`/insurance/receipts`、`/insurance/recon/diffs`、`/insurance/recon/diffs/{id}/resolve`、`/insurance/catalogs`、`/items/{id}/insurance-mapping`、`/insurance/drg/simulate`；`FL240111`、`FL240211`、`FL240212`、`FL240213`、`FL240214`、`FL240215`、`FL240611`、`FL240612`、`FL240613` |
| 已知限制 | 全部金额为本地规则试算（`source=LOCAL_RULE`），`起付线` 与 `个人账户` 恒为 0；`平台流水` 为 `SIM` 前缀模拟值；DRG 仅按权重×费率测算，不做入组 |

---

## 4. 核心交互流程

### 4.1 建档 → 挂号 → 签到

```mermaid
flowchart TD
    A1[输入姓名或患者号检索] --> A2{是否命中主索引}
    A2 -->|命中| A5[选择既有患者]
    A2 -->|未命中| A3[点击新建建档]
    A3 --> A31[填写姓名 性别 出生日期 证件]
    A31 --> A32[点击查重]
    A32 --> A33{证件是否已存在}
    A33 -->|是 409 FL210201| A34[列出候选主索引并提示复用]
    A34 --> A5
    A33 -->|否| A35[勾选隐私授权并保存建档]
    A35 --> A5
    A5 --> B1[挂号台选择日期与科室]
    B1 --> B2[选择已发布且有余量号源]
    B2 --> B3{余量是否大于零}
    B3 -->|否| B4[提示 FL210211 换时段]
    B4 --> B2
    B3 -->|是| B5[确认挂号]
    B5 --> B6{渠道是否为线上}
    B6 -->|是| B7[待支付 占号 600 秒]
    B7 --> B8[收费台完成挂号费收款]
    B8 --> C1
    B6 -->|否| C1[点击签到]
    C1 --> C2{就诊日是否为今天且已支付}
    C2 -->|否| C3[提示 FL210222 或 挂号费未支付]
    C3 --> B1
    C2 -->|是| C4[生成就诊与队列票并显示前方人数]
```

关键分支说明：

| 分支 | 界面表现 | 服务端行为 | 失败后用户动作 |
| --- | --- | --- | --- |
| 查重命中 EXACT | toast「命中既有主索引 Pxxxx，建议直接使用」+ 候选列表 | `POST /patients/match` 返回 `EXACT` | 点「使用该患者」进入挂号台 |
| 保存建档冲突 | 红条显示 `FL210201` 文案并自动再次查重 | 一证一人唯一索引拦截，响应带已存在 `patientId` | 改用既有主索引或走合并 |
| 号源抢完 | 红条「号源已满，可选择其他时段或候补」 | 条件 UPDATE 失败，同事务置 `FULL` | 换号源或改约 |
| 线上待支付 | 凭条状态「待支付」、收费状态「未支付」；「签到」灰化并提示「挂号费未支付，完成收费后方可签到」 | `hold_expires_at = now + 600s` | 去收费台收款；**系统当前不会自动释放占号** |
| 签到成功 | 绿条「已签到：{就诊号}，排队号 {号}，前方 {n} 人」 | 建 `cln_visit` 与队列票，挂号转 `CHECKED_IN` | 到队列看板叫号 |

### 4.2 接诊 → 医嘱 → 病历签名 → 结束就诊 → 收费

```mermaid
flowchart TD
    D1[队列看板点击叫号] --> D2[点击接诊]
    D2 --> D3{科室范围与本人校验}
    D3 -->|不符| D31[403 FL210421 或 FL210223]
    D31 --> D2
    D3 -->|通过| D4[就诊转为 IN_PROGRESS]
    D4 --> D5[开医嘱 逐条加入待提交]
    D5 --> D6[批量提交医嘱]
    D6 --> D7[生成待收费明细]
    D7 --> D8[书写病历 可套用模板]
    D8 --> D9[添加或修改诊断]
    D9 --> D10[点击病历签名并确认]
    D10 --> D11{主诉诊断齐全且为接诊医生}
    D11 -->|否| D12[422 FL210632 或 403 FL210431]
    D12 --> D8
    D11 -->|是| D13[处方转 ISSUED 并写入签名摘要]
    D13 --> D14[点击结束就诊]
    D14 --> D15{无草稿医嘱且病历已签名}
    D15 -->|否| D16[422 FL210622 或 FL210621]
    D16 --> D5
    D15 -->|是| D17[就诊 FINISHED 并汇总收费单]
    D17 --> D18[自动跳转收费台并带入收费单]
    D18 --> D19[试算 并录入混合支付]
    D19 --> D20{支付合计是否等于应收}
    D20 -->|否| D21[422 FL240601]
    D21 --> D19
    D20 -->|是| D22[收费单转 PAID 并可开票]
    D22 --> D23[医保结算台预结算与正式结算]
```

关键分支说明：

| 分支 | 界面表现 | 服务端行为 | 备注 |
| --- | --- | --- | --- |
| 他人已接诊 | toast「患者已被接诊（医生 xxx）」 | `FL210223`，不改变就诊状态 | 需要原医生或管理员处理 |
| 医嘱部分成功 | 红条列出被拒行与原因，成功行已入列表 | 行级失败收集到 `rejected`，HTTP 仍 200 | 用户只需修正被拒行 |
| 病历已签名再编辑 | 输入框 `disabled`，提示改用「修订病历」 | `FL210236` | 修订必填理由并生成 `revision+1` |
| 结束就诊被拦截 | 「结束就诊前检查」列出「存在未提交医嘱」「门诊病历未签名」「缺少门诊病历」「未生成费用」 | `FL210621`/`FL210622` | 每项带「去处理」跳转 |
| 支付不平 | 红字与提交前拦截提示 | `FL240601`「实收金额 X 与应收 Y 不一致」 | 见 UX-02 的口径差异 |
| 收费完成 | 凭条显示实收/基金/自付/票据号/时间 | 写 `fin_med_payment`、明细转 `BILLED`、挂号单回写 `PAID` | 票号规则 `INV+收费单号` |

---

## 5. 状态与反馈规范

### 5.1 状态徽标与色调映射

徽标组件 `StatusBadge.vue` 从 `LABELS[kind][value]` 取 `label` 与 `tone`，`tone` 缺省回退 `gray`，渲染为 `.cln-tag.{tone}`。六种色调：`ok`（成功/正常）、`warn`（待处理/需注意）、`danger`（失败/危急/爽约）、`info`（进行中/已提交）、`copper`（就诊中/部分退费，品牌铜色）、`gray`（终态/只读）。

| 枚举组 | 值与色调 |
| --- | --- |
| 患者状态 | `ACTIVE` ok、`MERGED` gray、`INACTIVE` warn、`DECEASED` gray |
| 号源状态 | `DRAFT` gray、`PUBLISHED` ok、`FULL` warn、`CLOSED` danger |
| 挂号状态 | `PENDING_PAYMENT` warn、`REGISTERED` ok、`CHECKED_IN` info、`IN_VISIT` copper、`COMPLETED` gray、`CANCELLED` gray、`NO_SHOW` danger |
| 支付状态 | `UNPAID` warn、`PAID` ok、`REFUND_PENDING` info、`REFUNDED` gray |
| 就诊状态 | `WAITING` warn、`IN_PROGRESS` ok、`FINISHED` gray、`TRANSFERRED` info、`CANCELLED` gray |
| 队列票 | `WAITING` warn、`CALLED` info、`SERVING` ok、`DONE` gray、`SKIPPED` danger、`NO_SHOW` danger、`VOID` gray |
| 分诊级别 | `LEVEL_1` danger、`LEVEL_2` warn、`LEVEL_3` info、`LEVEL_4` ok |
| 医嘱状态 | `DRAFT` gray、`SUBMITTED` info、`EXECUTING` copper、`EXECUTED` ok、`STOPPED` warn、`CANCELLED` gray |
| 医嘱优先级 | `STAT` danger、`URGENT` warn、`ROUTINE` info |
| 病历状态 | `DRAFT` warn、`SIGNED` ok、`AMENDED` info、`ARCHIVED` gray |
| 检验标记 | `N` ok、`H` warn、`L` warn、`HH` danger、`LL` danger |
| 医保类别 | `A` ok、`B` info、`C` warn、`SELF` gray |
| 收费单状态 | `DRAFT` gray、`PENDING_PAYMENT` warn、`PAYING` info、`PAID` ok、`PARTIALLY_REFUNDED` copper、`REFUNDED` gray、`CANCELLED` gray |
| 票据状态 | `NONE` gray、`PENDING` warn、`ISSUED` ok、`VOIDED` gray |
| 收费明细状态 | `PENDING` warn、`BILLED` ok、`REFUNDED` gray、`VOID` gray |
| 退费单状态 | `DRAFT` gray、`PENDING_APPROVAL` warn、`APPROVED` info、`REFUNDING` copper、`REFUNDED` ok、`REJECTED` danger、`FAILED` danger |
| 结算单状态 | `DRAFT` gray、`CONFIRMED` ok、`FAILED` danger、`CLAIMED` info、`RECONCILED` ok、`VOIDED` gray |
| 申报批次状态 | `DRAFT` gray、`SUBMITTED` info、`ACCEPTED` ok、`REJECTED` danger、`RECONCILED` ok、`CANCELLED` gray |
| 对账差异状态 | `OPEN` danger、`PROCESSING` warn、`RESOLVED` ok、`WRITTEN_OFF` gray |
| 日结状态 | `OPEN` warn、`CONFIRMED` ok、`REOPENED` info |
| 无色调定义的枚举 | 性别、证件类型、医保类型、时段、号别、渠道、医嘱类型、支付方式、项目类别、诊断类型/确定性、差异类型、处理方式、DRG 来源，均回退 `gray` |

> 规范要求：新增枚举必须同时给出 `label` 与 `tone`；`danger` 只用于「需要立即处置或已失败」，不得用于普通提示，避免告警脱敏。

### 5.2 视图模式判定 `resolveViewMode`

| 模式 | 判定条件（按代码顺序） | 界面表现 | 当前是否被消费 |
| --- | --- | --- | --- |
| `denied` | 权限集中没有任何 `cln:*` 或 `fin:medical:*` | 整页替换为「无医疗门诊访问权限」卡片，列出缺失权限并指向租户管理员 | 是（`App.vue` 唯一分支） |
| `full` | 同时具备 `cln:order:write` + `cln:emr:sign` + `cln:visit:start`，且 `fin:medical:charge` + `fin:medical:settle` | 语义为「全量」 | 否，仅语义 |
| `clinical` | 具备 `order:write` + `emr:sign` + `visit:start`，不具备收费+结算 | 语义为「临床」 | 否 |
| `finance` | 具备 `fin:medical:charge` 且 `fin:medical:settle` | 语义为「财务」 | 否 |
| `frontdesk` | 具备 `registration:write`、`patient:write`、`queue:call` 中任一 | 语义为「前台」 | 否 |
| `readonly` | 以上都不满足 | 语义为「只读」 | 否 |

> 已知缺陷：`finance` 分支要求「收费 + 结算」同时具备，而 `PERSONAS` 中收费员只有 `fin:medical:charge`、医保专员只有 `fin:medical:settle`，两者都被判为 `readonly`。当前只有 `denied` 参与渲染，故无功能影响，但会误导后续按模式做的能力开关（UX-04）。

### 5.3 按钮可用性判定

所有动作状态统一为三元结构 `{visible, allowed, reason}`：`visible=false` 表示入口不渲染（缺权限）；`visible=true, allowed=false` 表示渲染但灰化，`reason` 必须落到 `title` 或辅助文案。

| 判定函数 | 覆盖动作 | 权限点 | 状态前置 | 典型灰化原因 |
| --- | --- | --- | --- | --- |
| `registrationActionState` | 退号 / 签到 / 改约 / 接诊 | `registration:cancel`、`registration:write`、`visit:start` | 退号：非 `CANCELLED/COMPLETED/NO_SHOW` 且未签到；签到：`REGISTERED` 且 `paymentStatus≠UNPAID`；改约：`REGISTERED/CHECKED_IN`；接诊：`REGISTERED/CHECKED_IN` | 「患者已签到，退号前需先取消就诊」「挂号费未支付，完成收费后方可签到」 |
| `ticketActionState` | 叫号 / 过号 / 完成 | `queue:call` | 叫号与完成：`WAITING/CALLED/SERVING`；过号：`WAITING/CALLED` | 「队列票{状态}，不可叫号」 |
| `visitFinishBlockers` | 结束就诊阻断 | `visit:finish`（模板未使用） | 无草稿医嘱、存在已签名病历、已生成费用 | 「存在未提交医嘱 · n 条草稿医嘱需提交或作废」 |
| `orderActionState` | 提交 / 作废 / 执行 / 停嘱 | `order:write`、`order:cancel`、`order:execute` | 提交：`DRAFT`；作废：`DRAFT/SUBMITTED`；执行：`SUBMITTED/EXECUTING`；停嘱：`SUBMITTED/EXECUTING` | 「医嘱{状态}，不可作废」 |
| `emrActionState` | 编辑 / 签名 / 修订 | `emr:write`、`emr:sign` | 编辑与签名：`DRAFT`；修订：`SIGNED/AMENDED` | 「病历已签名，需通过修订生成新版本」 |
| `chargeActionState` | 试算 / 收款 / 退费 / 作废 / 开票 | `fin:medical:charge`、`fin:medical:write` | 试算：`DRAFT/PENDING_PAYMENT`；收款：`PENDING_PAYMENT/DRAFT`；退费：`PAID/PARTIALLY_REFUNDED`；作废：`DRAFT/PENDING_PAYMENT`；开票：`PAID` | 「收费单{状态}，不可收款」 |
| `settlementActionState` | 正式结算 / 撤销 | `fin:medical:settle` | 结算：`DRAFT`；撤销：`DRAFT/CONFIRMED` | 「结算单{状态}，不可撤销」 |
| `claimActionState` | 提交申报 | `fin:medical:claim` | `DRAFT` | 「申报批次{状态}，不可重复提交」 |
| `reconDiffActionState` | 差异处理 | `fin:medical:reconcile` | `OPEN/PROCESSING` | 「该差异已处理」 |

### 5.4 反馈通道

| 通道 | 组件 / 类 | 用法 | 时长与位置 |
| --- | --- | --- | --- |
| 轻提示 | `.cln-toast` + `showToast()` | 动作成功、跨页跳转提示 | 底部居中，3600ms 自动消失，`role="status" aria-live="polite"` |
| 行内提示条 | `.cln-alert` / `.danger` / `.ok` / `.info` | 表单错误、业务冲突、降级说明 | 就地渲染，不自动消失，须用户自行处理 |
| 空态 | `.cln-empty` | 无数据、未选对象、加载中 | 虚线框居中，加载中复用同一容器 |
| 二次确认 | `window.confirm` | 病历签名 | 浏览器原生，无法定制文案样式 |
| 原因输入 | `window.prompt` | 停诊、过号、作废医嘱、停嘱、修订病历、撤销结算 | 浏览器原生，无长度校验、无必填校验 |
| 模块级拦截 | `.cln-denied` | 无医疗权限、登录态失效 | 整页居中卡片，含处置指引 |

> 规范要求：能落到 `.cln-alert` 的错误不得用 toast 承载（toast 会消失，错误需可复读）；确需临时反馈的成功动作才用 toast。

---

## 6. 视觉规范

### 6.1 色彩令牌

令牌定义在 `.cln-app` 作用域（`styles.css` 第 2–24 行），组件不得写死十六进制色值。

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `--cln-deep` | `#0a1f27` | 最深底色（顶栏渐变起点、遮罩基色） |
| `--cln-ink` | `#122b32` | 一级标题与数值文字 |
| `--cln-slate` | `#1c3d45` | 次级深色（预留） |
| `--cln-teal` | `#0f5f63` | 主色：主按钮底色、激活态、关键数字、链接 |
| `--cln-jade` | `#2f8f7a` | 辅助色：悬停边框、焦点环、进度条、统计卡左侧竖条 |
| `--cln-jade-soft` | `#e6f3ee` | 选中行、已选患者条底色 |
| `--cln-copper` | `#a9663a` | 强调色：kicker 小标题、凭条边框、`copper` 色调徽标 |
| `--cln-copper-soft` | `#f7ede3` | `copper` 徽标底色 |
| `--cln-body` | `#31474d` | 正文文字 |
| `--cln-muted` | `#6c8085` | 次要文字、表格表头、字段标签 |
| `--cln-line` | `#dbe5e1` | 边框、分隔线 |
| `--cln-line-soft` | `#eaf0ee` | 表格行分隔线 |
| `--cln-bg` | `#f2f6f4` | 页面底色 |
| `--cln-card` | `#ffffff` | 卡片底色 |
| `--cln-ok` / `--cln-ok-soft` | `#1d6f56` / `#e4f2ec` | 成功、正常、已结算 |
| `--cln-warn` / `--cln-warn-soft` | `#94620f` / `#fbf0dd` | 待处理、需注意 |
| `--cln-danger` / `--cln-danger-soft` | `#a63f2f` / `#fbe9e5` | 失败、危急值、爽约、错误条 |
| `--cln-info` / `--cln-info-soft` | `#2c5c78` / `#e8f1f6` | 进行中、已提交、说明条 |

顶栏渐变 `linear-gradient(115deg, #081a21 0%, #0e3038 48%, #16504e 100%)`，侧栏渐变 `linear-gradient(180deg, #0d262e 0%, #12343a 60%, #164044 100%)`，属营销视觉，不进入业务组件。

### 6.2 字体与字号阶

| 层级 | 字号 / 行高 / 字重 | 字体族 | 用途 |
| --- | --- | --- | --- |
| 根字号 | 13px / 1.55 | `PingFang SC`、`Hiragino Sans GB`、`Microsoft YaHei`、`Source Han Sans SC` | `.cln-app` 基准 |
| 页面标题 h1 | 22px / 600 | `Noto Serif SC`、`Songti SC`（衬线） | 页头标题 |
| 卡片标题 h3 | 15px / 600 / 字距 0.4px | 同衬线族 | 卡片头 |
| 区块小标题 | 12px / 600 | 无衬线 | `.cln-sub-title` |
| 统计数值 | 24px / 600 / tabular-nums | 无衬线 | 总览统计卡 |
| 叫号号码 | 26px / 600 | 无衬线 | 当前叫号 |
| 凭条单号 | 17px / 字距 0.6px | 等宽族 | 挂号/收费凭条 |
| 正文与表格 | 11.5–13px | 无衬线 | 表格 11.5px、紧凑表格 11px |
| 字段标签 | 11px / 字距 0.3px | 无衬线 | `.cln-field > span` |
| 按钮 | 12px（`small` 11.5px、`tiny` 10.5px） | 无衬线 | `.cln-btn` |
| 徽标 | 10.5px / 行高 1.7 | 无衬线 | `.cln-tag` |
| kicker | 9.5px / 字距 1.6px / 大写 | 无衬线 | 页面与卡片英文小标 |
| 等宽 | 11.5px / 字距 0.1px | `SF Mono`、`JetBrains Mono` | 单号、编码、标识 |
| 导航组标签 | 10px / 字距 1.2px | 无衬线 | 侧栏分组名 |

数字统一 `font-variant-numeric: tabular-nums`，金额一律 `¥` + 两位小数（`format.js#currency`），百分比一位小数（`percent`）。

### 6.3 间距、圆角与边框

| 项 | 值 | 说明 |
| --- | --- | --- |
| 主区内边距 | `20px 22px 40px` | `.cln-main` |
| 卡片内边距 | `15px 16px` | `.cln-card`，无圆角、1px 边框、极轻阴影 `0 1px 0 rgba(18,43,50,0.03)` |
| 栅格间距 | 14px（`cln-view`、`cln-split`、`cln-pane`）、12px（统计卡）、10px（号源卡、表单） | 统一 14/12/10 三档 |
| 侧栏宽 | 208px；顶栏高 62px | `grid-template-columns: 208px minmax(0,1fr)` |
| 内容双列 | `minmax(0,1.35fr) minmax(320px,1fr)`；病历页 `310px minmax(0,1fr)` | `.cln-split`、`.cln-split.emr` |
| 圆角 | 业务控件统一 2px；`.cln-chip` 12px；头像与状态点 50% | 直角为默认语言，胶囊仅用于科室筛选 chip |
| 控件高度 | 按钮 32/30/24px，输入框与下拉 30px，单元格输入 26px | 保证表格内可编辑 |
| 弹窗 | 560px（`wide` 860px），最大高 `66vh`，遮罩 `rgba(8,26,33,0.46)`，阴影 `0 18px 50px` | 遮罩顶部对齐，`padding: 5vh 16px` |
| 层级 | 遮罩 60，toast 70 | 全局仅两档 |

### 6.4 表格与卡片规范

| 规范 | 要求 |
| --- | --- |
| 表头 | 背景 `#f7faf9`，字色 `--cln-muted`，字重 500，`white-space: nowrap`，下边框 `--cln-line` |
| 单元格 | 内边距 `7px 8px`，行分隔 `--cln-line-soft`，悬停 `#fafcfb` |
| 紧凑表 | `.cln-table.compact` 内边距 `5px 7px`、字号 11px，用于医嘱、退费、回写明细 |
| 数值列 | `.num` 右对齐 + tabular-nums；金额、数量、比例必须加 |
| 可点击行 | `.cln-table.clickable` 手型光标；选中行底色 `--cln-jade-soft` |
| 分页 | `.cln-pager` 右侧对齐，「上一页 / 第 n 页 / 共 m 页 / 下一页」，首页与末页禁用 |
| 卡片头 | 左标题+说明，右主操作，`margin-bottom: 12px`；标题下说明用 `.cln-muted` 11.5px |
| 卡片嵌套 | 不允许卡片内再嵌卡片；页内分区用 `.cln-sub-title` + `.cln-split` |

### 6.5 组件清单

| 组件 / 类 | 类型 | 用途 | 出现页面 |
| --- | --- | --- | --- |
| `.cln-top` + `AppHeader` | 布局 | 品牌、演示视角下拉、视角标签、租户与用户、演示/真实切换 | 全部 |
| `.cln-side` / `.cln-nav-group` / `.cln-nav-item` | 导航 | 五组导航与页签，激活态左侧 2px 亮边 | 全部 |
| `.cln-page-head` / `.cln-kicker` | 布局 | 页头标题、英文小标、描述、日期 chip、刷新组织 | 全部 |
| `.cln-subnav` | 导航 | 页内二级视图切换，激活态底部 2px 下划线 | 号源、就诊、收费、医保 |
| `.cln-card` / `.cln-card-head` | 容器 | 业务卡片与卡片头 | 全部 |
| `.cln-stat` / `.cln-stat-grid` | 数据展示 | 四张统计卡，左侧 3px 竖条 | 诊疗总览 |
| `.cln-table` / `.compact` / `.clickable` / `.cln-pager` | 数据展示 | 列表、紧凑明细、可点击行与分页 | 全部 |
| `.cln-tag.{ok,warn,danger,info,copper,gray}` | 状态 | 状态徽标 | 全部 |
| `.cln-alert` / `.cln-empty` / `.cln-toast` / `.cln-denied` | 反馈 | 行内提示条、空态与加载、轻提示、整页拦截 | 全部 |
| `.cln-btn` / `.primary` / `.small` / `.tiny` | 控件 | 主次按钮与三档尺寸 | 全部 |
| `.cln-field` / `.cln-input-inline` / `.cln-cell-input` | 表单 | 字段容器、行内输入、表格内输入 | 全部 |
| `.cln-check` / `.cln-filter` / `.cln-form.grid-2` / `.span-2` | 表单 | 复选行、筛选条、两列栅格与跨列 | 建档、开医嘱、分诊、目录 |
| `.cln-modal-mask` / `.cln-modal` / `.wide` | 容器 | 弹窗与宽弹窗 | 全部 |
| `.cln-split` / `.pane` / `.emr` | 布局 | 双列内容区 | 患者、挂号台、结果、对账、病历 |
| `.cln-slot` / `.cln-slot-grid` / `.cln-slot-bar` / `.cln-chip` | 业务 | 号源卡、网格、余量进度条、科室胶囊 | 号源看板、挂号台 |
| `.cln-called` / `.cln-called-card` / `.cln-called-no` | 业务 | 当前叫号条与叫号卡 | 总览、队列看板 |
| `.cln-waiting-grid` / `.cln-ticket` / `.cln-ticket-no` | 业务 | 候诊票网格与号码 | 队列看板 |
| `.cln-receipt` / `.cln-receipt-no` | 业务 | 挂号凭条、收费凭条、日结单 | 挂号台、收费台、日结 |
| `.cln-money-grid` / `.cln-payment-row` | 业务 | 金额分段宫格、支付方式行 | 收费台、结算台、DRG |
| `.cln-split-band` | 业务 | 医保四色分段带 | 结算台 |
| `.cln-timeline` / `.cln-timeline-dot` | 业务 | 患者时间线 | 患者详情、检验影像 |
| `.cln-candidate-list` / `.selectable` / `.cln-detail-grid` | 业务 | 候选列表、可选行、键值详情栅格 | 查重、合并、改约、凭条 |
| `.cln-blockers` / `.cln-diagnosis` / `.cln-diagnosis-row` | 业务 | 结束就诊阻断清单、诊断行编辑 | 就诊工作台、医嘱与病历 |
| `.cln-result-block` / `.cln-pacs-card` / `.cln-patient-head` / `.cln-avatar` | 业务 | 检验报告块、影像报告卡、患者头部与首字头像 | 检验与影像、患者详情 |

---

## 7. 表单与校验规范

### 7.1 前端校验（提交前拦截）

| 表单 | 前端规则 | 提示文案 | 代码位置 |
| --- | --- | --- | --- |
| 患者建档 | 姓名与出生日期必填；证件类型必选且证件号非空；隐私授权必须勾选 | 「姓名与出生日期为必填项」「请填写证件号码（{提示}）」「需取得患者隐私授权后才能建档」 | `PatientView.vue#submitCreate`、`validateIdentifier` |
| 患者建档 | 身份证 `/^\d{17}[\dXx]$/`；其他证件 `/^[A-Za-z0-9-]{4,64}$/` | 「证件号码格式不正确（…）」 | `ID_PATTERNS` |
| 查重 | 姓名、证件号、手机号至少一项 | 「请先填写姓名、证件号或手机号」 | `checkDuplicate` |
| 合并 / 拆分 / 追加标识 | 目标主索引必选 + 确认勾选；拆分原因必填；标识号必填 | 「请选择目标主索引」「请勾选确认合并影响」「请填写拆分原因」「请填写标识号」 | `submitMerge`、`submitSplit`、`submitIdentifier` |
| 生成号源 | 院区、科室、医生、医生姓名必填 | 「院区、科室与医生为必填项」「医生姓名为必填项」 | `submitSlot` |
| 挂号 / 退号 / 改约 | 患者与号源必选；退号原因必填；改约目标号源必选 | 「请先选择患者」「请选择号源」「请填写退号原因」「请选择目标号源」 | `submitRegistration`、`submitCancel`、`submitReassign` |
| 转诊 | 目标科室与原因必填 | 「目标科室与转诊原因必填」 | `submitTransfer` |
| 开医嘱 | 至少一条医嘱且已选收费项目 | 「请先加入至少一条医嘱」「请选择收费项目」 | `submitOrders`、`addOrderLine` |
| 收费 / 退费 / 日结 | 支付合计与界面应收差 < 0.01；退费原因必填；收费员标识必填 | 「支付合计 X 与应收自付 Y 不一致」「请填写退费原因」「请填写收费员标识」 | `pay`、`submitRefund`、`createDayClose` |
| 预结算 / 申报 / 差异 | 收费单、就诊、地区编码必填；申报期间与地区必填；差异原因必填 | 「收费单与就诊标识必填，可从医疗收费带入」「医保地区编码必填」「请填写处理原因」 | `previewSettlement`、`submitClaim`、`submitResolve` |
| 检验回写 | 标本号必填 | 「标本号必填」 | `submitLis` |
| 影像回写 | StudyInstanceUID 与就诊标识必填 | 「检查号（StudyInstanceUID）必填」「影像报告需关联就诊标识…」 | `submitPacs` |
| 病历 | **无前端必填校验** | 主诉/诊断为空时由后端返回 `FL210632` | `saveEmr` / `signEmr` |
| 分诊 | 仅疼痛评分 `min=0 max=10`，其余无范围校验 | 越界由后端返回 `FL210131`/`FL210623` | 分诊表单 |

### 7.2 后端权威校验（前端必须承认其为准）

| 规则 | 口径 | 错误码 |
| --- | --- | --- |
| 身份证校验位 | GB 11643-1999 18 位校验位；其他证件 4–64 位；证件类型与号码须同时提供或同时缺省 | `FL210422` |
| 隐私授权 / 监护人 | `privacyConsent` 必须 `true`；未满 18 岁必须填监护人姓名 | `FL210422` |
| 一证一人 | 同租户同证件类型盲索引唯一 | `FL210201` |
| 号源参数 | 院区/科室须命中字典；日期 ≥ 今天；名额 1–10000 | `FL210111` |
| 挂号前置 | 患者 `ACTIVE` 且有身份标识；号源 `PUBLISHED` 且有余量 | `FL210611`、`FL210212`、`FL210211` |
| 退号窗口 | 就诊日时段开始前 30 分钟（硬编码） | `FL210214` |
| 过号 | `call_count ≥ 3` 转 `NO_SHOW` | — |
| 分诊体征 | 体温 30–45、脉搏 0–300、呼吸 0–100、收缩压 40–300、舒张压 20–200、身高 30–250cm、体重 0.5–500kg、疼痛 0–10 | `FL210131` |
| 分诊降级 | 级别数字变大必须填 `overrideReason` | `FL210623` |
| 医嘱批量 | 单次 ≤50 行 | `FL210131` |
| 处方 | 必须填剂量与频次 | `FL210131`（行级） |
| 病历签名 | 主诉与诊断必填；仅接诊医生或 `TENANT_ADMIN` | `FL210632`、`FL210431` |
| 支付 | 支付明细合计必须等于收费单总额；流水号租户内唯一 | `FL240601`、`FL240101` |
| 退费 | 0 < 金额 ≤ 实收 − 已退；已日结禁止；> 500 元转审批 | `FL240203`、`FL240202` |
| 日结 | 同收费员同日唯一；长短款必须登记原因 | `FL240205`、`FL240601` |
| 结算 | 一张收费单仅一张有效结算；确认需参保地生效目录 | `FL240211`、`FL240612` |
| 申报 | 明细合计必须等于批次基金额 | `FL240613` |

### 7.3 错误码到界面文案映射

| 错误码 | HTTP | 界面出现位置 | 展示文案 / 界面动作 |
| --- | --- | --- | --- |
| `FL210101` | 400 | 建档表单上方红条 | 建档信息不合法（动态文案）→ 定位到性别/证件类型/日期字段 |
| `FL210111` | 400 | 生成号源弹窗红条 | 号源参数不合法 → 检查院区/科室是否来自字典、日期与名额 |
| `FL210131` | 400 | 开医嘱弹窗红条 / 分诊弹窗红条 | 医嘱参数不合法、超过 50 行、处方缺剂量频次、体征越界 |
| `FL210201` | 409 | 建档表单红条 + 自动查重 | 重复建档：已存在患者 {patientId}，请复用或走合并流程 |
| `FL210203` | 409 | 合并弹窗红条 | 存在进行中就诊，禁止合并，请先结束就诊 |
| `FL210211` | 409 | 挂号卡片红条 | 号源已满，可选择其他时段或候补 |
| `FL210212` | 409 | 挂号卡片红条 / `发布`失败 toast | 号源未发布或已停诊，请改约 |
| `FL210213` | 409 | 改约弹窗红条 | 目标号源已有该患者有效挂号 |
| `FL210214` | 409 | 退号弹窗红条 | 就诊已开始，不可退号 / 已超过退号截止时间（就诊时段开始前 30 分钟） |
| `FL210215` | 409 | 退号弹窗或签到 toast | 当前状态不允许该操作（动态文案） |
| `FL210221` | 409 | 签到 toast | 无有效挂号，不可签到 → 先去收费台完成挂号费 |
| `FL210222` | 409 | 签到 toast | 非就诊日签到，请改期或退号 |
| `FL210223` | 409 | 接诊 toast | 患者已被接诊（医生 {doctorId}） |
| `FL210225` | 409 | 队列操作 toast | 队列票状态不允许该操作 |
| `FL210231` | 409 | 开医嘱/病历区红条 | 就诊状态不允许开医嘱或写入病历 |
| `FL210232` | 409 | 开医嘱弹窗（行级） | 收费项目已停用：{itemName} |
| `FL210234` | 409 | 医嘱行 toast | 医嘱状态不允许该操作 |
| `FL210236` | 409 | 病历区红条 | 病历状态不允许该操作 → 已签名请走修订 |
| `FL210321` | 409 | 队列 toast | 并发操作冲突，请刷新后重试 |
| `FL210401` | 403 | 列表/详情红条 | 无权访问该院区数据 → 检查 `X-FL-Campus` 与角色 |
| `FL210421` | 403 | 接诊 toast | 非本科室或非本人接诊患者 |
| `FL210431` | 403 | 病历区红条 | 非接诊医生或非本科室，禁止操作 |
| `FL210521` | 404 | 队列/就诊红条 | 挂号单、就诊或队列票不存在 |
| `FL210541` | 404 | 回写弹窗红条 | 关联患者、就诊或医嘱不存在 |
| `FL210611` | 422 | 挂号卡片红条 | 患者未实名或缺少监护人授权 |
| `FL210621` | 422 | 结束就诊红条 | 病历未签名，不可结束就诊 |
| `FL210622` | 422 | 结束就诊红条 | 存在草稿医嘱，请提交或作废后再结束就诊 |
| `FL210623` | 422 | 分诊弹窗红条 | 分诊降级必须填写理由 |
| `FL210631` | 422 | 发药（预留） | 发药数量超出可发范围（含缺药清单） |
| `FL210632` | 422 | 病历区红条 | 病历签名前置条件不满足（主诉/诊断缺失） |
| `FL210701` | 503 | 全局红条 | 主索引依赖不可用 → 稍后重试并联系信息科 |
| `FL240101` | 400 | 收费台红条 | 收费/支付参数不合法 → 支付方式、流水号、金额格式 |
| `FL240201` | 409 | 收费台红条 | 收费单状态不允许该操作 |
| `FL240202` | 409 | 退费弹窗红字 | 所属日结已确认，需先反结账（**当前无反结账入口**） |
| `FL240203` | 409 | 退费弹窗红字 | 退费金额超出可退余额 {金额} |
| `FL240204` | 409 | 项目新增/调价弹窗 | 收费项目已停用或价格未生效；编码重复复用此码 |
| `FL240205` | 409 | 日结卡红条 | 日结状态冲突 → 同收费员同日已日结 |
| `FL240211` | 409 | 结算台红条 | 该收费单已有有效结算单，请勿重复结算 |
| `FL240212` | 409 | 申报批次 toast | 结算单已在申报批次中，禁止重复申报 |
| `FL240213` | 409 | 撤销 toast | 已申报结算不可撤销，请先撤回批次 |
| `FL240301` | 409 | 收费台/退费 toast | 并发收款/退费冲突，请刷新后重试 |
| `FL240401` | 403 | 收费台红条 | 非本院区或无收费权限 |
| `FL240601` | 422 | 收费台红条 / 日结红条 | 收费前置条件不满足 → 支付合计不等于应收、长短款无原因 |
| `FL240612` | 422 | 结算台红条 | 参保地无生效政策版本，仅允许本地试算 |
| `FL240613` | 422 | 申报弹窗红条 | 申报金额不一致（明细合计 ≠ 批次基金额） |
| `FL100401` | 401 | 整页「登录态已失效」 | 令牌过期 → 收起全部入口，回工作台重新登录 |
| `FL100403` | 403 | 动作 toast | 缺少权限点 → 联系管理员授权 |
| `FL100409` | 409 | 动作 toast | 幂等键冲突（同键不同请求体）→ 换键重试 |

### 7.4 错误呈现位置规范

| 场景 | 必须呈现的位置 | 禁止的做法 |
| --- | --- | --- |
| 表单字段级错误 | 字段下方或表单顶部 `.cln-alert danger`，并保留用户输入 | 清空表单、跳转页面 |
| 弹窗内动作失败 | 弹窗内底部红条，弹窗不关闭 | 关闭弹窗后只在 toast 提示 |
| 列表/详情加载失败 | 卡片内红条 + 「重试」 | 白屏、无限骨架 |
| 状态冲突（409） | 就地提示 + 建议下一步动作 | 只显示错误码 |
| 权限类（403） | 提示权限点名称并给出申请路径 | 静默失败 |
| 依赖不可用（503） | 说明「哪一环不可用 + 可手工补录的替代路径」 | 提示「系统错误」 |
| 会话失效（401） | 整页 `.cln-denied` + 重新登录指引 | 保留可点击操作入口 |

---

## 8. 可访问性与响应式

### 8.1 键盘与焦点

| 项 | 现状 | 结论 |
| --- | --- | --- |
| Tab 顺序 | 依赖 DOM 顺序，导航、筛选、表格按钮均可聚焦 | 基本可用，未做显式 `tabindex` 编排 |
| 焦点可见性 | 输入框/下拉/文本域有 `:focus` 边框 + 2px 光环 | 已实现（`.cln-field input:focus` 等） |
| 按钮焦点环 | 无 `:focus-visible` 样式，仅浏览器默认 | **未实现** |
| 弹窗焦点管理 | 无 focus trap、无 `Esc` 关闭、打开后焦点不进入弹窗 | **未实现** |
| 快捷键 | 无（叫号、收款、签名均需鼠标） | **未实现**，高频工位建议后续补 `F2` 叫号、`Enter` 提交 |
| 跳过导航 | 无「跳到主内容」链接 | **未实现** |

### 8.2 语义与 ARIA

| 项 | 实现 |
| --- | --- |
| 侧栏 | `<aside aria-label="医疗门诊导航">` |
| 弹窗 | `role="dialog"` + `aria-label`（如「合并患者」「开医嘱」「退费」），遮罩点击自身关闭 |
| 轻提示 | `role="status" aria-live="polite"` |
| 装饰图标 | `aria-hidden="true"`（导航图标、品牌标记、头像、状态点） |
| 表单标签 | 全部通过 `<label class="cln-field"><span>标签</span><input></label>` 包裹，隐式关联 |
| 下拉语义 | 筛选类下拉补 `aria-label`（如「患者状态」「号源院区」「队列科室」「切换演示视角」） |
| 表格 | 使用原生 `<table>/<thead>/<th>`，数值列仅通过 `.num` 做视觉右对齐 | 
| 缺口 | 表格无 `scope` 属性、无 `caption`、可点击行未声明 `role="button"`、错误条未挂 `role="alert"`、进度条无 `role="progressbar"` |

### 8.3 对比度（估算，未用工具实测）

| 组合 | 估算对比度 | 判定 |
| --- | --- | --- |
| `--cln-body` `#31474d` on `#ffffff` | ≈ 8.9:1 | 通过 AA / AAA |
| `--cln-ink` `#122b32` on `#ffffff` | ≈ 14.4:1 | 通过 |
| `--cln-muted` `#6c8085` on `#ffffff` | ≈ 4.1:1 | 未达 AA 4.5:1（用于 10.5–12px 次要文字，需注意） |
| `--cln-teal` `#0f5f63` on `#ffffff`（主按钮反色） | ≈ 7.2:1 | 通过 |
| `--cln-danger` `#a63f2f` on `#fbe9e5` / `--cln-warn` `#94620f` on `#fbf0dd` | ≈ 5.6:1 / 4.9:1 | 通过 |
| `#d6e5e2` on 侧栏深色 `#12343a` | ≈ 10.5:1 | 通过 |

> 计算方法：sRGB 相对亮度 + `(L1+0.05)/(L2+0.05)`，为工程估算值，交付前应用 axe 或 Lighthouse 复测并归档。

### 8.4 响应式

| 断点 | 触发条件 | 变化 |
| --- | --- | --- |
| 容器宽度 ≤ 1080px | `.cln-app` 声明 `container-type: inline-size`，用 `@container` | `.cln-split`、`.cln-split.emr` 变单列；统计卡 4 列变 2 列；总览双列变单列 |
| 视口 ≤ 900px | `@media` | 侧栏由竖排改横排并允许换行；导航组标签隐藏、底部租户信息隐藏；主区内边距 `14px 12px 30px`；页头改纵向；两列表单变单列、`.span-2` 取消跨列；诊断行变 2 列；支付行变 `120px 100px 1fr` |
| 表格 | 无横向滚动容器、无粘性表头、无列隐藏 | 窄屏下宽表格（挂号记录 8 列、收费明细 7 列）会压缩或溢出，**未实现**优雅降级 |
| 弹窗 | 宽度 `min(560px,100%)` / `min(860px,100%)`，主体 `max-height:66vh` 内滚动 | 窄屏可用 |

### 8.5 可访问性未实现清单

| 编号 | 项 | 影响 |
| --- | --- | --- |
| A11Y-01 | 按钮与导航项无 `:focus-visible`；弹窗无焦点陷阱与 `Esc` 关闭 | 键盘与读屏用户难以判断焦点，可能迷失在背景内容 |
| A11Y-02 | 无 `prefers-reduced-motion`；无高对比度/大字模式 | 动画影响轻微；低视力用户受限 |
| A11Y-03 | 表格无 `scope` / `caption`，可点击行无按钮语义 | 读屏无法获知列归属 |
| A11Y-04 | 错误条未声明 `role="alert"` | 失败瞬间无播报 |
| A11Y-05 | `.cln-muted` 对比度约 4.1:1 | 小字号次要信息可读性不足 |

---

## 9. 已知体验问题与改进建议

| 编号 | 问题 | 证据 | 影响 | 建议 |
| --- | --- | --- | --- | --- |
| UX-01 | **前端权限码与后端权限点不一致，入口可见但操作 403** | 见下表 | 演示时点击即失败，客户对「权限已配好」产生怀疑 | 交付前统一权限码（以前端常量为准改后端或用映射表），并在 IAM 角色补齐；演示环境按后端权限串配置 |
| UX-02 | **收费「应收」口径与后端不一致** | `ChargeView.vue#payBalanced` 以 `selfPayAmount` 判定并预填；`ChargeService#pay` 校验 `sum == totalAmount` | 有医保基金或已完成结算的收费单，按界面提示金额收款必报 `FL240601`；收费员只能试错 | 界面改为「应收合计」为主指标，自付仅作参考；或后端支持按自付收款并落差额凭证；交付前二选一并同步文案 |
| UX-03 | 结束就诊、转诊按钮未受权限控制 | `VisitView.vue` 计算了 `finishActionVisible` 但模板未使用，按钮仅判 `status === 'IN_PROGRESS'` | 无 `cln:visit:finish`/`cln:visit:transfer` 的角色可直接触发并收到 403 | 模板改为 `v-if="finishActionVisible && ..."`；转诊补权限常量 `cln:visit:transfer` |
| UX-04 | `finance` 视图模式判定不可达 | `resolveViewMode` 要求 `FIN_CHARGE` 与 `FIN_SETTLE` 同时具备；`PERSONAS.cashier` 仅 `charge`、`insurance` 仅 `settle` | 收费员与医保专员被判 `readonly`；后续若按模式做能力开关会误关 | 改为「任一财务写权限即 `finance`」，与 `frontdesk` 的 `anyOf` 风格一致 |
| UX-05 | 病历文书字段覆盖不全 | `EmrView.vue` 仅提交 `chiefComplaint`、`presentIllness`、`diagnosis`；接口支持既往史、体格检查、治疗计划 | 门诊病历不完整，质控与病案无法举证 | 补三个多行输入 + 模板套用；（当前应以「字段未覆盖」写入交付说明） |
| UX-06 | **无打印、无候诊大屏、无电子签名板** | 无打印样式/组件；无大屏视图；签名仅 `signatureMethod: PASSWORD` + SHA-256 摘要 | 挂号条与发票需外部系统打印；叫号依赖外部大屏订阅事件；签名法律效力需合同约定 | 明确列入「未实现」，售前不承诺；二期补打印模板与签章板 |
| UX-07 | **检验申请单无落库入口** | `cln_lis_request` 仅有 UPDATE 路径（`V5`、`OrderService`）；`POST /lis/specimens` 只更新状态 | 医生开 LAB 医嘱后，平台内无法追踪申请与标本流转，只能靠第三方系统 | 在提交 LAB 医嘱时初始化申请单，界面上给出「申请单号」；在此之前界面不展示「申请单」概念 |
| UX-08 | **待支付占号无自动释放，且前端无任何提示** | `RegistrationService#expirePending` 无调度入口；界面凭条只显示「待支付」，不显示 `holdExpiresAt` | 线上号源被长期占用，号源看板余量与真实可售不一致 | 界面显示「占号至 HH:mm」倒计时并提示「超时需人工退号」；研发挂 60s 调度 |
| UX-09 | 日结无长短款录入 | `ChargeView.vue#createDayClose` 仅提交 `closeDate`、`cashierId`；接口支持 `differenceAmount`/`differenceReason` | 账实不符时只能绕过界面调接口，日结失去对账意义 | 日结表单补差异金额与原因，提交前强校验 `FL240601` 规则 |
| UX-10 | 号源数上限不一致 | 前端 `max=200`，后端 1–10000 | 大批量号源只能改前端或调接口 | 前端改 1–10000 并与后端提示文案对齐 |
| UX-11 | 医嘱 50 行无前端提示 | `EmrView` 无行数上限；后端超限整体 `FL210131` | 一次性录入 51 行整体失败，已录入内容需重来 | 加入第 51 行时即提示并禁用「加入医嘱」 |
| UX-12 | 关键原因采集用 `window.prompt` | 停诊、过号、作废医嘱、停嘱、修订病历、撤销结算 | 无必填校验、无长度限制、样式与产品割裂、移动端体验差 | 统一替换为「原因输入」弹窗组件，必填 + 200 字上限 |
| UX-13 | 真实模式下多处列表为空 | 就诊列表、医嘱列表、收费单列表、退费记录、结算单、申报批次、日结单均依赖契约外查询 | 演示（演示数据）与真实环境观感差异大，客户易判定「功能缺失」 | 真实模式明确空态文案 + 「按标识查询」主路径；二期把这些查询补进 OpenAPI 契约 |
| UX-14 | 金额精度展示不一致 | 后端 `DECIMAL(20,4)` + `HALF_UP`；前端 `currency()` 固定两位 | 四分位尾差在界面不可见，对账时需查接口 | 明细行加 4 位小数 tooltip 或「显示更多小数」开关 |
| UX-15 | 医生可见财务页签 | 医生拥有 `fin:medical:read`，导航出现「医疗收费」「医保结算」 | 与岗位心智不符，误入后全是灰按钮 | 导航按「页签是否含可写动作」再收一层，或给医生单独的只读财务入口 |
| UX-16 | `TENANT_ADMIN` 在行业套件权限清单中未列 `cln:*` | `industry-suites/healthcare/roles.yaml` 的 `TENANT_ADMIN` 176 项权限中无 `cln:*`；演示视角 `admin` 为前端自定义全量 | 真实 IAM 下信息科管理员可能直接看到「无医疗门诊访问权限」整页卡 | 交付前在 IAM 为管理员补医疗权限点；演示与真实授权清单对齐 |

### UX-01 前端权限码与后端权限点差异明细

| 前端常量与取值 | 后端 `@RequirePermission` | 后果 |
| --- | --- | --- |
| `CLN_PERMISSIONS.VISIT_TRIAGE` = `cln:visit:triage`（`VisitView` 亦硬编码同值） | `cln:triage:write` | 分诊护士（roles.yaml 仅授 `cln:visit:triage`）点「分诊」必 403 |
| `FIN_CHARGE` = `fin:medical:charge` | `fin:medical:charge:pay`、`fin:medical:charge:write`、`fin:medical:charge:read` | 收费员虽见「确认收款」，仍 403 |
| `FIN_SETTLE` = `fin:medical:settle` | `fin:medical:settlement:write`、`:confirm`、`:read` | 医保专员见「预结算」「正式结算」，均 403 |
| `FIN_CLAIM` = `fin:medical:claim` | `fin:medical:claim:write`、`:read` | 申报批次生成与提交 403 |
| `FIN_RECON` = `fin:medical:reconcile` | `fin:medical:recon:read`、`:write` | 回款登记与差异处理 403 |
| `LIS_WRITE` = `cln:lis:write`、`PACS_WRITE` = `cln:pacs:write` | `cln:connector:write` | 「检验结果回写」「影像报告回写」按钮对连接器账号不可见，对管理员可见但 403 |
| `SCHEDULE_WRITE` 同时控制「发布」「停诊」 | `cln:schedule:publish` | 有 `schedule:write` 无 `publish` 的角色点发布即 403 |
| `REGISTRATION_WRITE` = `cln:registration:write` | `cln:registration:create`、`cln:registration:self` | 挂号员两码皆有，暂不暴露；自定义角色易踩 |
| 无 `cln:visit:transfer` 常量 | `cln:visit:transfer` | 转诊按钮不受权限约束（叠加 UX-03） |
| 无 `fin:medical:dayclose:write` 常量 | `fin:medical:dayclose:write` | 日结按钮对所有人可见；`roles.yaml` 中无任何角色持有该权限点 |

> 结论：上述 10 项必须在交付冻结前处理完毕，或按「演示环境以 IAM 实际授权为准」书面约定，否则演示脚本中的点按顺序会被 403 打断。

---

## 10. 变更记录

| 版本 | 日期 | 变更内容 | 作者 | 评审 |
| --- | --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 首次成稿：8 页签信息架构与角色可见性矩阵、8 个页面八维设计、2 张核心流程图、6 类色调与 9 个动作判定函数、真实设计令牌与 40 项组件清单、73 条错误码文案映射、可访问性与响应式现状、16 项体验问题与权限码差异明细 | 业务域产品经理 | 产品规划师、前端负责人、临床顾问 |
