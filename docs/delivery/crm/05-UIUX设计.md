# 丰麟云客户（CRM）UI/UX 设计

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-CRM-DOC-05 |
| 文档名称 | UI/UX 设计 |
| 产品单元 | 丰麟云客户 CRM |
| 所属产品 | 丰麟云枢（Fenglin Cloud Hub） |
| 文档版本 | V1.0 |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线提交 | `3bc3683` |
| 编写角色 | 业务域产品经理 |
| 评审角色 | 设计负责人、前端负责人、测试负责人 |
| 编写日期 | 2026-12-22 |
| 文档状态 | 待评审 |
| 适用范围 | 中大型企业客户经营与零售门店一体化 |

---

## 目录

- [1. 设计目标与原则](#1-设计目标与原则)
- [2. 信息架构总览](#2-信息架构总览)
- [3. CRM 导航与页签](#3-crm-导航与页签)
- [4. POS 导航与页签](#4-pos-导航与页签)
- [5. 视角与权限的界面表达](#5-视角与权限的界面表达)
- [6. CRM 关键页面设计](#6-crm-关键页面设计)
- [7. POS 收银台设计](#7-pos-收银台设计)
- [8. POS 弹窗与子流程](#8-pos-弹窗与子流程)
- [9. 组件清单与规模表](#9-组件清单与规模表)
- [10. 交互状态规范](#10-交互状态规范)
- [11. 视觉规范](#11-视觉规范)
- [12. Mock 演示模式与开关](#12-mock-演示模式与开关)
- [13. 多端与可用性](#13-多端与可用性)
- [14. 待整改项](#14-待整改项)
- [变更记录](#变更记录)

---

## 1. 设计目标与原则

本单元包含两个前端微应用：客户经营工作台 `frontend/apps/crm-app`（Vue 3 + Vite，104 个文件）与零售门店 POS `frontend/apps/pos`（61 个文件）。二者均以微应用形式挂在丰麟云枢工作台内，宿主通过 `VITE_CRM_APP_URL` 加载 `crm-app.js`，POS 侧再通过 `frontend/apps/pos/src/micro.js`、`standalone.js` 支持独立预览。UI/UX 设计围绕三条原则展开，每条原则都能在代码中找到对应实现，而非设计愿景描述。

### 1.1 原则一：单一工作入口，模块左侧纵向导航 + 页签内嵌

两个应用都不使用多级菜单树，而是"左侧模块条（一列）+ 模块内页签（子列表）+ 主区单页渲染"的两级结构：`frontend/apps/crm-app/src/App.vue` 与 `frontend/apps/pos/src/App.vue` 均由 `constants.js` 的 `MODULES` 驱动渲染 `navGroups`，模块点击展开其子页签（`crm-nav-sub` / `pos-nav-sub`）。模块与页签的可见性由权限点集合过滤（`navGroups` 中 `tabs.filter(tab => permissionSet.has(tab.permission))`），无权限的模块整体不渲染，而不是渲染后置灰。这样做的直接收益是：售前演示与真实交付的界面差异只体现在"可见模块数量"上，不存在"看得见点不动"的死角。

### 1.2 原则二：角色视角差异只体现在入口与动作，不改变信息结构

角色差异通过两条正交机制表达：

1. **入口级隐藏**：权限点缺失 → 模块/页签不渲染（`permissionSet.has()` 过滤）。
2. **动作级禁用**：权限点存在但状态不满足 → 按钮渲染但 `disabled` 且 `title` 给出原因。

该机制统一封装在 `frontend/apps/pos/src/permissions.js` 的 `actionState()` 与 `frontend/apps/crm-app/src/permissions.js` 同名函数中，返回 `{ visible, allowed, reason }` 三元组。例如收银台"开班"按钮：缺少 `crm:retail:write` 时 `visible=false`（按钮不存在）；有权限但已存在当班班次时 `visible=true, allowed=false, reason="该收银台已有当班班次"`。所有页面的按钮显隐都遵循这一约定，不允许出现"点了才报 403"的交互。

### 1.3 原则三：收银台以"效率优先"压制"完备性优先"

POS 收银台（`frontend/apps/pos/src/components/pos/WorkstationView.vue`，910 行）采用三栏布局：左栏扫码与商品、中栏购物车、右栏班次与结算。设计取舍如下：

| 取舍点 | 采用方案 | 代码依据 |
| --- | --- | --- |
| 扫码录入 | 单输入框支持 SKU / 条码精确匹配，回车即入车；名称与品类走模糊匹配 | `scan()` 先精确匹配 `skuCode`/`barcode`，再 `includes` 模糊匹配，多命中时回填搜索词并提示"匹配到 N 个商品，请从商品列表中选择" |
| 价格试算 | 购物车或会员变化后 160 ms 防抖自动试算，无需手动点"算价" | `watch` 中 `pricingTimer = setTimeout(refreshPricing, 160)` |
| 收款阻断 | 试算失败时"收款"按钮直接禁用，避免收银员在错误金额上收款 | 按钮 `:disabled="... || Boolean(pricing.error)"` |
| 挂单 | 一次点击生成 `PENDING_PAYMENT` 订单并清空购物车，不做本地暂存 | `holdOrder()` 调用 `createOrder(buildOrderBody())`，仅传订单体不传支付 |
| 离线 | 勾选后自动生成 `OFF-<门店号>-<时间戳36进制>` 的 `clientOrderNo`，随单提交 | `makeClientOrderNo()` 与 `toggleOffline()` |

> ⚠ 未实现（G-04）：POS 前端没有 IndexedDB / localStorage 订单本地队列，断网期间无法缓存多笔待传订单，仅支持"带 `offline=true` + `clientOrderNo` 人工重提"的幂等补传。界面文案已如实写为"离线单将在恢复网络后按 clientOrderNo 补传，重复提交返回原单、不重复扣库存"，不得在售前材料中表述为"断网可正常收银"。
>
> ⚠ 未实现（G-06）：挂单没有独立"挂单池"视图，挂单结果以提示条形式给出一条"最近挂单：`订单号` · 前往订单列表收款"的入口，恢复依赖"订单与退货"页签中的待支付筛选。

---

## 2. 信息架构总览

两个微应用合计 11 个业务模块（CRM 7 + POS 4）：CRM 页签数为 2+2+2+2+5+4+6 = 23 个，POS 为 3+2+2+2 = 9 个，合计 32 个页签位。信息架构以"业务链路"为纵轴、以"角色职责"为横轴组织：

```mermaid
graph TD
    HUB["丰麟云枢工作台<br/>VITE_CRM_APP_URL 加载 crm-app.js"]

    HUB --> CRM["frontend/apps/crm-app · 客户经营工作台"]
    HUB --> POS["frontend/apps/pos · 零售门店 POS"]

    CRM --> A1["account 客户 360<br/>list / timeline"]
    CRM --> A2["lead 线索与商机<br/>leads / board"]
    CRM --> A3["quote 报价与销售合同<br/>quotes / contracts"]
    CRM --> A4["order 订单与履约<br/>orders / fulfillment"]
    CRM --> A5["member 会员与营销<br/>members / points / coupons / campaigns / segments"]
    CRM --> A6["service 售后服务与工单<br/>requests / parts / records / contracts"]
    CRM --> A7["channel 渠道与经销<br/>dealers / policies / rebates / orders / inventory / portal"]

    POS --> P1["cashier 收银台<br/>workstation / stores / orders"]
    POS --> P2["promo 促销与分摊<br/>promotions / pricing"]
    POS --> P3["omni 全渠道履约<br/>orders / channels"]
    POS --> P4["stock 门店库存<br/>stocks / recons"]

    A1 -.->|"商机下钻"| A2
    A1 -.->|"报价 / 合同下钻"| A3
    A3 -.->|"转销售订单"| A4
    A4 -.->|"会员与活动"| A5
    A2 -.->|"成交后开票收款"| A4
    P1 -.->|"价格试算"| P2
    P1 -.->|"门店库存校验"| P4
    P3 -.->|"锁库 / 出库"| P4
```

跨模块下钻在代码中是显式实现的，不是设计稿示意：`frontend/apps/crm-app/src/App.vue` 提供 `openOpportunityFromAccount()`、`openQuoteFromAccount()`、`openContractFromAccount()` 三个跳转函数，先校验目标模块的只读权限（缺失则 toast "缺少商机查看权限 crm:opportunity:read"），通过后切换模块与页签并写入 `focus` 对象，由目标模块按 id 打开详情。这条设计约束保证了"客户 360 → 商机看板 → 报价 → 合同 → 订单"的连续浏览体验，同时避免下钻绕过权限。

POS 侧的下钻是"数据依赖"而非"页面跳转"：收银工作台的商品可用量来自 `stocks({ storeId })`，价格来自 `priceCalc(...)`，两者都走同一套 `/api/crm/**` 接口，因此收银台看到的库存与促销结果与"门店库存""价格试算"页签完全一致。

---

## 3. CRM 导航与页签

`MODULES` 定义于 `frontend/apps/crm-app/src/constants.js`（第 71–165 行），模块级 `permission` 决定模块是否出现，页签级 `permission` 决定页签是否出现。模块容器组件与规模如下表（行数为基线提交实测，含模板与脚本）：

| 模块 key | 名称 | icon | kicker | 页签（key · 名称 · 所需权限） | 容器组件路径 | 行数 |
| --- | --- | --- | --- | --- | --- | --- |
| `account` | 客户 360 | 客 | CUSTOMER 360 | `list` 客户列表 · `crm:account:read`；`timeline` 活动时间线 · `crm:account:read` | `frontend/apps/crm-app/src/components/account/AccountModule.vue` | 308 |
| `lead` | 线索与商机 | 线 | LEAD TO CASH | `leads` 线索池 · `crm:lead:read`；`board` 商机看板 · `crm:opportunity:read` | `frontend/apps/crm-app/src/components/lead/LeadModule.vue` | 474 |
| `quote` | 报价与销售合同 | 价 | QUOTE TO CONTRACT | `quotes` 报价单 · `crm:quote:read`；`contracts` 销售合同 · `crm:contract:read` | `frontend/apps/crm-app/src/components/quote/QuoteModule.vue` | 464 |
| `order` | 订单与履约 | 单 | ORDER TO CASH | `orders` 订单台账 · `crm:order:read`；`fulfillment` 履约看板 · `crm:order:read` | `frontend/apps/crm-app/src/components/order/OrderModule.vue` | 417 |
| `member` | 会员与营销 | 会 | MEMBER & GROWTH | `members` 会员档案 · `crm:member:read`；`points` 积分台账 · `crm:member:read`；`coupons` 优惠券 · `crm:campaign:read`；`campaigns` 营销活动 · `crm:campaign:read`；`segments` 客群分群 · `crm:campaign:read` | `frontend/apps/crm-app/src/components/member/MemberModule.vue` | 694 |
| `service` | 售后服务与工单 | 服 | SERVICE & TICKET | `requests` 服务工单 · `crm:service:read`；`parts` 备件领用 · `crm:service:read`；`records` 服务记录与回访 · `crm:service:read`；`contracts` 服务合同与保养 · `crm:service:read` | `frontend/apps/crm-app/src/components/service/ServiceModule.vue` | 494 |
| `channel` | 渠道与经销 | 渠 | CHANNEL & PARTNER | `dealers` 经销商与准入 · `crm:channel:read`；`policies` 等级与政策 · `crm:channel:read`；`rebates` 返利与结算 · `crm:channel:read`；`orders` 渠道订单 · `crm:channel:read`；`inventory` 渠道库存 · `crm:channel:read`；`portal` 渠道门户 · `crm:channel:read` | `frontend/apps/crm-app/src/components/channel/ChannelModule.vue` | 405 |

页签导航的运行时行为（三张图合起来即完整导航模型，此处用一张图覆盖页签级跳转与默认落点）：

```mermaid
graph LR
    subgraph 导航骨架
      NAV["左侧模块条 navGroups"] --> CUR["当前模块 activeModule"]
      CUR --> SUB["页签条 crm-nav-sub"]
      SUB --> AREA["主区渲染 &lt;模块容器 :sub=&quot;activeSub&quot;&gt;"]
    end
    subgraph 落点与深链
      Q["?tab=order"] --> CUR
      Q2["?sub=fulfillment"] --> SUB
      P["?persona=sales（仅 mock）"] --> NAV
      DEF["默认落点：account/list"] --> CUR
      FALL["权限过滤后首个可用页签"] --> SUB
    end
    subgraph 跨模块下钻
      ACC["客户 360 详情"] --> CHK{"目标只读权限校验"}
      CHK -->|"通过"| JUMP["切换模块 + 页签 + focus.id"]
      CHK -->|"缺失"| TOAST["toast：缺少 xxx 权限"]
    end
```

关键实现细节：

- **默认落点**：`activeSubs` 为每个模块预置落点（`account: 'list'`、`lead: 'leads'`、`quote: 'quotes'`、`order: 'orders'`、`member: 'members'`、`service: 'requests'`、`channel: 'dealers'`）。若预置落点被权限过滤掉，`activeSub` 的 getter 回退到该模块第一个可用页签；模块内无任何可用页签时整个模块从导航消失。
- **深链**：`?tab=` 与 `?sub=` 可直接定位，`initialSub` 仅在属于当前模块页签时生效，非法值静默忽略。
- **页签计数**：模块按钮右侧显示 `{{ module.tabs.length }} 个场景`，该数值为权限过滤后的页签数，因此不同角色看到的"场景数"不同，属于预期行为。
- **刷新语义**：顶部"刷新"按钮 `refreshAll()` 递增 `refreshKey`，容器组件以 `:key="模块-refreshKey-mockEnabled"` 强制重建，同时隐式刷新 `meta`（负责人、行业、税率字典）。

---

## 4. POS 导航与页签

`MODULES` 定义于 `frontend/apps/pos/src/constants.js`（第 45–95 行），4 个模块 9 个页签：

| 模块 key | 名称 | icon | kicker | 页签（key · 名称 · 所需权限） | 容器组件路径 | 行数 |
| --- | --- | --- | --- | --- | --- | --- |
| `cashier` | 收银台 | 收 | POS TERMINAL | `workstation` 收银工作台 · `crm:pos:read`；`stores` 门店与班次 · `crm:retail:read`；`orders` 订单与退货 · `crm:pos:read` | `frontend/apps/pos/src/components/pos/PosModule.vue` | 49 |
| `promo` | 促销与分摊 | 促 | PROMOTION & ALLOCATION | `promotions` 促销活动 · `crm:promo:read`；`pricing` 价格试算 · `crm:promo:read` | `frontend/apps/pos/src/components/promo/PromoModule.vue` | 114 |
| `omni` | 全渠道履约 | 渠 | OMNI FULFILLMENT | `orders` 全渠道订单 · `crm:omni:read`；`channels` 渠道管理 · `crm:omni:read` | `frontend/apps/pos/src/components/omni/OmniModule.vue` | 86 |
| `stock` | 门店库存 | 库 | STORE INVENTORY | `stocks` 门店库存 · `crm:inventory:read`；`recons` 渠道对账 · `crm:inventory:read` | `frontend/apps/pos/src/components/stock/StockModule.vue` | 242 |

### 4.1 `TAB_ALIASES` 兼容说明

套件单元 CRM-V01 的历史深链统一使用 `tab=pos` 指向收银台，而模块键已统一为 `cashier`。为保持旧链接可用，`constants.js` 提供别名表与归一化函数：

```js
export const TAB_ALIASES = { pos: 'cashier' }
export function normalizeTabKey(key = '') { return TAB_ALIASES[key] || key }
```

`App.vue` 对 `props.initialTab || ?tab=` 只做一次 `normalizeTabKey` 归一化，归一化结果不在 `allowedModules` 中时回落到首个可用模块（再兜底 `cashier`）。该别名只作用于模块级，页签级不做别名。前端用例 `frontend/apps/pos/src/App.smoke.spec.js` 中有专门断言"套件深链 tab=pos 归一化为收银台模块"，因此删除该别名会直接导致用例失败，属于受保护行为。

### 4.2 门店上下文（工作空间）

POS 与 CRM 的最大结构差异是"门店"这一全局上下文：顶部 `AppHeader` 提供门店下拉，选择结果写入 `localStorage` 的 `fl.pos.workspace`（键由 `App.vue` 的 `WORKSPACE_KEY` 定义，值为 `{ storeId, registerId }`）。`loadStores()` 的优先级为：当前内存 `workspace.storeId` → 持久化 `saved.storeId` → 首个 `ACTIVE` 门店 → 列表首项。切换门店会清空 `registerId`、递增 `refreshKey` 并 toast "已切换到 xxx"。收银台选择（`registerId`）则在收银工作台内选择，同样持久化。

这意味着 POS 的所有页签都隐式接收 `storeId`（`PosModule` / `PromoModule` / `OmniModule` / `StockModule` 均接收 `:store-id="workspace.storeId"`），未选门店时收银工作台展示"请选择营业门店"空态而不会报错。

---

## 5. 视角与权限的界面表达

前端权限为"入口隐藏 + 按钮禁用"，最终判定以后端 `@RequirePermission` 为准（`constants.js` 文件头注释已明确）。演示视角 `PERSONAS` 仅在 mock 模式下可切换，真实模式完全由登录态权限点决定；若登录态已带 `crm:` 前缀权限，`personaLocked` 为真，视角下拉被锁定并反查最接近的视角仅用于文案展示（`personaByPermissions()` 按"命中数优先、多余权限更少优先"打分）。

### 5.1 CRM 四个视角

| 视角 key | 名称 | 可见模块（页签数） | 明确缺失的能力（按钮不渲染或禁用） |
| --- | --- | --- | --- |
| `director` | 客户总监 | 7 个模块全量（23 页签） | 无（权限为 `Object.values(CRM_PERMISSIONS)` 全量） |
| `sales` | 销售代表 | 7 个模块（23 页签，含会员 5 页签与渠道 6 页签） | 报价审批（`crm:quote:approve`）、合同维护与签署（`crm:contract:write`）、会员维护与积分调整（`crm:member:write`）、营销活动与券/客群维护（`crm:campaign:write`）、服务派单（`crm:service:dispatch`）、渠道写与结算（`crm:channel:write`/`crm:channel:settle`） |
| `salesops` | 销售运营 | 7 个模块（23 页签） | 客户维护（`crm:account:write`）、线索维护与转客户（`crm:lead:write`）、报价新建与版本（`crm:quote:write`，仅保留审批 `crm:quote:approve`） |
| `viewer` | 只读查看 | 7 个模块（23 页签） | 全部写动作：客户/线索/商机/报价/合同/订单/会员/活动/服务/渠道的写按钮均不渲染；页面顶部出现权限说明条 |

视角导致的界面差异举例（可在 `frontend/apps/crm-app/src/permissions.spec.js` 中找到对应断言）：`viewer` 进入报价详情时看不到"审批""驳回""转合同"三个按钮，`quote` 模块的审批动作判定为 `审批需 crm:quote:approve`；`sales` 可见"新建报价""提交审批"但看不到"审批通过"；`salesops` 可见"审批通过"却看不到"新建报价"，二者形成职责分离（后端 `crm:quote:approve` 与 `crm:quote:write` 为独立权限点）。合同签署动作的双重判定为"`crm:contract:write` + 状态为 `PENDING`"，前端字典写作 `PENDING_SIGN`（见第 14 章 G-09）。

### 5.2 POS 四个视角

| 视角 key | 名称 | 可见模块（页签数） | 明确缺失的能力 |
| --- | --- | --- | --- |
| `manager` | 店长 | 4 模块 9 页签（`Object.values(POS_PERMISSIONS)` 全量） | 无 |
| `cashier` | 收银员 | `cashier`(3)、`promo`(2)、`omni`(2)、`stock`(2)，共 9 页签 | 门店日结（`crm:pos:dayclose`）、门店与收银台维护（`crm:retail:write`，因此"开班"按钮不渲染）、拆单（`crm:omni:split`）、履约发货与自提核销（`crm:omni:fulfill`）、库存调整（`crm:inventory:write`）、对账（`crm:inventory:reconcile`） |
| `omniops` | 全渠道运营 | 4 模块 9 页签 | 收银动作：开单（`crm:pos:write`）、收款（`crm:pos:checkout`）、退货（`crm:pos:refund`）、交班（`crm:pos:shift`）、日结（`crm:pos:dayclose`）、门店维护（`crm:retail:write`） |
| `viewer` | 只读查看 | 4 模块 9 页签（仅 5 个只读权限点） | 全部写动作 |

POS 的动作矩阵由 `frontend/apps/pos/src/permissions.js` 的 `cashierActionStates` / `promoActionStates` / `omniActionStates` / `stockActionStates` / `retailActionStates` 五个工厂函数产出，页面只消费 `{visible, allowed, reason}`：

| 动作 | 权限点 | 额外状态条件 | 禁用原因文案（代码原文） |
| --- | --- | --- | --- |
| 开班 | `crm:retail:write` | 已选收银台、收银台 `ACTIVE`、无 `OPEN` 班次 | 请先选择收银台 / 收银台已停用，不可开班 / 该收银台已有当班班次 |
| 交班 | `crm:pos:shift` | 班次 `OPEN` | 仅当班中的班次可交班 |
| 门店日结 | `crm:pos:dayclose` | 无 | 缺少日结权限 crm:pos:dayclose |
| 开单 | `crm:pos:write` | 无 | 缺少开单权限 crm:pos:write |
| 收款 | `crm:pos:checkout` | 订单 `PENDING_PAYMENT` | 仅待支付订单可收款 |
| 退货 | `crm:pos:refund` | 订单 `PAID` / `PARTIALLY_REFUNDED` | 仅已支付或部分退货订单可发起退货 |
| 全渠道路由/拆单 | `crm:omni:write` / `crm:omni:split` | 订单 `ACCEPTED` | 仅已接单订单可路由锁库 / 仅已接单订单可拆单 |
| 发货 / 备货 / 核销 | `crm:omni:fulfill` | 存在 `RESERVED` 且非 `PICKUP` 的履约单 / 存在 `PICKUP+RESERVED` | 当前没有待发货的履约单 / 当前没有待备货的自提履约单 |
| 库存调整 / 对账确认 | `crm:inventory:write` / `crm:inventory:reconcile` | 无 | 缺少库存维护权限 / 缺少库存对账权限 |

### 5.3 无权限与登录态失效两种"拒绝"界面

两者视觉相似但文案与恢复路径不同，避免用户误判：

| 场景 | 触发条件 | 界面文案要点 | 恢复动作 |
| --- | --- | --- | --- |
| 无权限 | `resolveViewMode()` 返回 `denied`（权限集中不含任何 `crm:` 或 `*`） | "无零售 POS 访问权限" / "无客户域访问权限"，并列出需要的权限点（POS 列出 `crm:retail:read`、`crm:pos:read`、`crm:promo:read`、`crm:omni:read`、`crm:inventory:read`） | "重新检查权限"按钮 → `retryPermissions()` |
| 登录态失效 | 接口返回鉴权错误，`onAuthError` 置位 `sessionExpired`（仅 POS 实现） | "登录态已失效"，说明令牌过期或令牌版本失效、本地会话已清理、收银台与操作入口已收起 | 返回工作台重新登录 |
| 部分动作收起 | 有读权限但缺部分写权限 | 页面顶部 `PermissionNote`（`frontend/apps/pos/src/components/PermissionNote.vue`、`frontend/apps/crm-app/src/components/PermissionNote.vue`）列出缺失权限点与中文说明 | 点击"刷新"重新拉取 |

---

## 6. CRM 关键页面设计

本章逐页给出"布局分区 / 关键字段 / 主操作 / 空态 / 错误态"。所有页面主区顶部统一为页头（kicker + 模块名 + 页签名 + 模块描述 + 刷新按钮），列表页统一使用 `.crm-table` 表格 + 分页器（`Pager.vue`，`DEFAULT_PAGE_SIZE = 10`，`PAGE_SIZES = [10, 20, 50]`），详情统一使用抽屉 `DrawerShell.vue`（默认 `min(680px, 96vw)`，`wide` 时 `min(820px, 96vw)`，Esc 或点击遮罩关闭）。

### 6.1 客户 360（`account`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `AccountModule.vue` 承载 `list` / `timeline` 两个页签；列表页 `AccountListView.vue`（234 行）从上到下为：指标条 → 筛选工具条 → 客户表格 → 分页器；详情 `AccountDetail.vue`（390 行）为抽屉，含健康度与最近活动、360 聚合分区 |
| 关键字段 | 客户编码、客户名称、等级（`ACCOUNT_LEVELS`）、行业（`INDUSTRIES`）、规模、状态（`ACCOUNT_STATUSES`）、负责人、标签、最近活动时间；指标条展示"客户总数 / A 类 / 潜在客户 / 已流失 / 在谈管道金额" |
| 主操作 | 新建客户（`AccountFormDialog.vue`，185 行，需 `crm:account:write`）、编辑客户、查看 360、下钻商机/报价/合同、登记活动（`ACTIVITY_TYPES` 仅 `CALL/VISIT/EMAIL/MEETING/NOTE`） |
| 空态 | 列表无数据时展示空态占位（`StatusState.vue`）并提示调整筛选；未选客户时详情抽屉不打开，保持列表可见 |
| 错误态 | 列表加载失败展示错误态与"重试"；客户重名/必填缺失由表单校验前置于提交，后端冲突返回 `FL100409` 时以错误条展示 `message` |
| 数据来源 | `GET /api/crm/accounts`、`GET /api/crm/accounts/{id}/360`（聚合客户、联系人、活动 50 条、商机、最新版报价、合同、发票快照、销售订单，并给出 `stats`：商机数/进行中数/进行中金额/赢单金额/报价数/已批报价金额/合同数/已签合同金额） |

### 6.2 线索列表与商机看板（`lead`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `LeadModule.vue`（474 行）承载 `leads` / `board`；线索列表 `LeadListView.vue`（225 行）+ 详情 `LeadDetail.vue`（122 行）+ 表单 `LeadFormDialog.vue`（124 行）+ 转换 `LeadConvertDialog.vue`（86 行）；商机看板 `OpportunityBoard.vue`（156 行）为阶段列布局，详情 `OpportunityDetail.vue`（290 行） |
| 关键字段 | 线索：来源（`LEAD_SOURCES`）、状态（`LEAD_STATUSES`）、联系人、电话、意向产品、负责人。商机：阶段（`OPPORTUNITY_STAGES` + 概率）、金额、预计成交日期、赢/输原因（`WIN_REASONS`/`LOSS_REASONS`）、竞争对手与威胁等级（`COMPETITOR_THREATS`） |
| 主操作 | 线索新建/编辑/确认合格/置为无效/转客户；商机新建/编辑/阶段推进/赢单/输单。看板指标条展示"加权预测金额 / 在谈管道金额 / 已赢单金额 / 输单 / 30 天内预计成交" |
| 空态 | 线索池空态提示"调整来源与状态筛选"；看板某阶段无商机时该列保留列头并显示 0，保证阶段结构稳定 |
| 错误态 | 转客户在"状态非 `QUALIFIED`"或"缺少 `crm:lead:write`"时按钮禁用并给出原因；商机赢/输仅对进行中商机开放，且必须填写原因 |
| 口径提示 | 前端 `LEAD_STATUSES` 含 `CONTACTED`/`LOST`、`OPPORTUNITY_STAGES` 为 `QUALIFY`/`PROPOSAL`，与后端 `NEW/QUALIFIED/CONVERTED/INVALID`、`QUALIFICATION/SOLUTION/NEGOTIATION/WON/LOST` 不一致（⚠ G-09） |

### 6.3 报价与合同（`quote`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `QuoteModule.vue`（464 行）承载 `quotes` / `contracts`；报价列表 `QuoteListView.vue`（175 行）+ 详情 `QuoteDetail.vue`（221 行）+ 表单 `QuoteFormDialog.vue`（218 行）+ 转合同 `QuoteConvertDialog.vue`（74 行）；合同列表 `ContractListView.vue`（185 行）+ 详情 `ContractDetail.vue`（167 行） |
| 关键字段 | 报价：版本号、是否最新版、行项目（数量/单价/折扣率/税率）、含税总额、未税金额、税额、整体折扣、状态、审批人、审批意见。税率取值 `TAX_RATES = [0.13, 0.09, 0.06, 0.03]`；折扣率为小数口径（0.10 = 10%） |
| 主操作 | 报价新建、另存新版本、提交审批、审批通过、驳回、转销售合同；合同提交、签署、生效、完成、终止 |
| 空态 | 无报价时提示"创建首个报价"；版本列表右键/详情内可查看历史版本，非最新版所有写动作禁用 |
| 错误态 | 折扣率 > 0.10 且无 `crm:quote:approve` 时审批按钮不渲染；非最新版提交返回 `FL100409`（"仅最新版本可提交/审批"）；已批准报价重复审批返回 `FL100409`（避免重复发 `fl.crm.quote.approved.v1`） |
| 审批提示 | 折扣 ≤ 0.10 提交后自动通过，返回的 `approvalNote` 为"折扣未超 10%，系统自动审批"，详情页直接展示该文案，属于后端事实而非前端硬编码 |

### 6.4 订单与履约（`order`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `OrderModule.vue`（417 行）承载 `orders` / `fulfillment`；订单台账 `OrderListView.vue`（210 行）+ 详情 `OrderDetail.vue`（335 行）+ 新建 `OrderFormDialog.vue`（207 行）+ 来源转换 `OrderConvertDialog.vue`（155 行）；履约看板 `FulfillmentView.vue`（181 行）；子弹窗 `ShipmentDialog.vue`(81)、`ReturnDialog.vue`(79)、`PaymentDialog.vue`(95)、`InvoiceLinkDialog.vue`(94) |
| 关键字段 | 订单号、来源（`ORDER_SOURCES`：`MANUAL/QUOTE/CONTRACT`）、客户、金额、状态（`ORDER_STATUSES`）、回款状态（`ORDER_PAYMENT_STATUSES`）、开票状态、分配版本 `allocateRevision`、发货/退货次数统计 |
| 主操作 | 确认、分配（锁库）、发货、签收、退货、登记回款、关联发票、取消。详情页动作条按 `actions.confirm/allocate/ship/receive/return/payment/invoice` 逐个渲染，缺权限时整条动作区替换为文案"`原因`，仅可查看订单与履约记录" |
| 空态 | 未发货时"发货与签收"分区显示 0 条；无退货时"退货记录"显示空态；履约看板无在途单据时提示切换筛选 |
| 错误态 | 状态机非法迁移返回 `FL100409`；`inventorySync` 开启且 SCM 预留失败时返回 `FL110603` 并把订单回滚到 `CONFIRMED`（消息含"库存不足，已释放预留并回到已确认（FL110603）"）；`financeSync` 地址缺失返回 `FL100503` |
| 约束表达 | 回款/开票按钮在 `DRAFT`/`CANCELLED` 状态禁用；退货按钮仅在 `RECEIVED`/`CLOSED` 可用；回款累计不得超订单金额（前端在 `PaymentDialog` 输入上限提示，后端二次校验） |

### 6.5 会员与营销（`member`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `MemberModule.vue`（694 行，CRM 最大容器）承载 5 页签：会员档案（`MemberListView.vue` 188 + `MemberDetail.vue` 203 + `MemberFormDialog.vue` 121）、积分台账（`PointsLedgerView.vue` 161 + `PointsAdjustDialog.vue` 100）、优惠券（`CouponListView.vue` 182 + `CouponFormDialog.vue` 105）、营销活动（`CampaignListView.vue` 202 + `CampaignDetail.vue` 252 + `CampaignFormDialog.vue` 107）、客群分群（`SegmentListView.vue` 148 + `SegmentFormDialog.vue` 127） |
| 关键字段 | 会员：等级（`MEMBER_LEVELS` `BRONZE/SILVER/GOLD/PLATINUM`）、状态（`MEMBER_STATUSES`）、积分余额、手机号、注册渠道；积分：类型（`POINT_TYPES` `EARN/REDEEM/ADJUST/EXPIRE`）、变动值、余额快照、关联单据；券：类型（`COUPON_TYPES` `AMOUNT`/`DISCOUNT`）、面额/折扣、有效期、状态（`COUPON_STATUSES`）；活动：类型、渠道（`CAMPAIGN_CHANNELS`）、状态（`CAMPAIGN_STATUSES`）、成员状态（`CAMPAIGN_MEMBER_STATUSES`）、ROI 指标 |
| 主操作 | 会员新建/编辑/调级、积分调整、券创建与核销、活动创建/发布/加入成员/记录指标/查看 ROI、客群创建与启停 |
| 空态 | 积分台账无记录时展示"暂无积分变动"；活动详情无成员时提示先加入成员；ROI 无数据时展示 0 而非空白 |
| 错误态 | 券核销仅 `UNUSED` 可用，过期自动置 `EXPIRED` 并返回 `FL100409`；服务端券核销为独立接口 `POST /api/crm/coupons/{id}/redeem` |
| 未实现 | ⚠ 券不参与 POS 定价、不抵扣订单金额（G-02）；⚠ 会员等级不参与零售定价（G-01） |

### 6.6 售后服务与工单（`service`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `ServiceModule.vue`（494 行）承载 4 页签：服务工单（`ServiceRequestList.vue` 247 + `ServiceRequestDetail.vue` 286 + `ServiceRequestFormDialog.vue` 140 + `DispatchDialog.vue` 87 + `ResolveDialog.vue` 68 + `FollowUpDialog.vue` 74）、备件领用（`SparePartView.vue` 164 + `PartIssueDialog.vue` 89）、服务记录与回访（`ServiceRecordView.vue` 168）、服务合同与保养（`ServiceContractView.vue` 197）；`SlaCountdown.vue`(74) 为 SLA 倒计时组件 |
| 关键字段 | 工单状态（`SERVICE_REQUEST_STATUSES`）、优先级（`SERVICE_PRIORITIES`：P1 响应 30 分钟/解决 240 分钟，P2 120/480，P3 240/1440，P4 480/2880）、问题类型（`SERVICE_ISSUE_TYPES`）、来源（`SERVICE_SOURCES`）、SLA 状态（`SLA_STATUSES`）、处理方式（`SERVICE_RESOLUTION_TYPES`）、回访结果（`VISIT_RESULTS`） |
| 主操作 | 受理、派单（`crm:service:dispatch`）、开工、解决、回访、关闭（`crm:service:write`）、备件领用（实时扣减并拒绝超量）、保养计划执行 |
| 空态 | 工单列表空态提示"调整优先级或 SLA 筛选"；SLA 列在工单已解决时切换为"已达标/已超时"判定 |
| 错误态 | 无派单权限时派单按钮不渲染；备件超量领用后端拒绝；关闭后再操作返回 `FL100409` |
| SLA 呈现 | `frontend/apps/crm-app/src/sla.js` 按剩余比例推导三态（正常/即将超时/已超时），已响应不再标记响应超时，取消或暂停不计入升级；`sla.spec.js` 有 6 条断言 |

### 6.7 渠道与经销（`channel`）

| 维度 | 设计 |
| --- | --- |
| 布局分区 | `ChannelModule.vue`（405 行）承载 6 页签：经销商与准入（`DealerListView.vue` 205 + `DealerDetail.vue` 119 + `DealerFormDialog.vue` 127 + `DealerApproveDialog.vue` 80）、等级与政策（`PolicyView.vue` 96）、返利与结算（`RebateView.vue` 229）、渠道订单（`ChannelOrderView.vue` 170）、渠道库存（`ChannelInventoryView.vue` 190）、渠道门户（`ChannelPortalView.vue` 105） |
| 关键字段 | 经销商：等级（`DEALER_LEVELS`，含前端示例返利比例 0.09/0.07/0.05/0.03，仅展示用）、状态（`DEALER_STATUSES`）、准入阶段（`ADMISSION_STAGES`）；政策：等级价、生效区间；返利：依据（`REBATE_BASIS`）、规则状态、结算状态（`REBATE_STATUSES`）；渠道订单状态（`CHANNEL_ORDER_STATUSES`）；库存上报状态（`INVENTORY_REPORT_STATUSES`）；门户角色（`CHANNEL_PORTAL_ROLES`） |
| 主操作 | 经销商新建/编辑/准入审批（`crm:channel:write`）、政策查看、返利规则维护与结算确认（`crm:channel:settle`）、渠道订单确认、库存上报确认、门户数据查看 |
| 空态 | 返利无结算单时提示"本月暂无待结算"；渠道库存无上报时提示"等待渠道上报" |
| 错误态 | 准入审批与结算分离授权，渠道运营不可越权结算；`crm:channel:settle` 缺失时结算按钮不渲染并列出权限说明 |
| 口径提示 | 前端 `DEALER_LEVELS` 为 `STRATEGIC/GOLD/SILVER/BRONZE`、`REBATE_BASIS` 为 `SALES/PAYMENT/GROWTH`，后端为 `S/A/B/C`、`ORDER_AMOUNT/SALES_AMOUNT`（⚠ G-09） |

---

## 7. POS 收银台设计

收银工作台 `WorkstationView.vue` 是 POS 的主场景（910 行），交互流为：扫码录入 → 购物车 → 会员绑定 → 手工优惠 → 自动定价 → 挂单 → 离线开单 → 收款 → 小票。三栏布局（`.pos-workstation`）：

| 栏位 | 区块 | 关键控件与行为 |
| --- | --- | --- |
| 左栏 `.pos-scan-panel` | 扫码开单 | 收银台下拉（`aria-label="选择收银台"`，停用项标注"（停用）"）；扫码输入框（`#pos-scan-input`，`@keyup.enter="scan"`，占位"扫描条码或输入 SKU-1001 后回车"）；"加入购物车"按钮；错误行 `.pos-scan-error`；门店商品网格 `.pos-catalog-grid`（每卡显示名称、单位、品类·SKU、价格（空价显示"待定价"）、可用量；可用 0 时卡片 `disabled` 且 `.is-out`） |
| 中栏 `.pos-cart-panel` | 购物车 | 表头"商品/成交价/数量/优惠/小计"；成交价可直接改（`number`，`step=0.01`）；数量步进器 `−/＋` 与直接输入（超可用量时回写为可用量并 toast）；"优惠"列展示该行促销分摊（`-金额`），"小计"列展示行净额；行尾"移除"；"清空"按钮；命中活动胶囊 `.pos-promo-chips`；未命中提示"当前门店与商品组合未命中促销活动，可按需录入手工优惠。" |
| 右栏 `.pos-summary-panel` | 班次 + 结算 | 班次卡片（班次号、`StatusBadge` 当班中/未开班、收银员、备用金、现金销售、现金退款、开班时间、订单数）；开班/交班/门店日结按钮（按 `cashierActionStates` 显隐与禁用）；会员输入（姓名或手机号）；金额四行（商品金额、促销优惠、手工优惠输入、应收合计）；离线开单勾选区（`pos-offline-box`，勾选后展示 `clientOrderNo`）；"挂单待支付"与"收款 ¥X"按钮；支付方式提示；最近挂单提示条 |

### 7.1 收银台状态流转

```mermaid
stateDiagram-v2
    [*] --> 未选门店
    未选门店 --> 待开班: 顶部选择门店（写入 fl.pos.workspace）
    待开班 --> 当班中: 开班成功（门店 ACTIVE、收银台 ACTIVE、无 OPEN 班次）
    待开班 --> 待开班: 开班失败 409（已有当班班次/收银台停用）

    当班中 --> 空车: 无购物车行
    空车 --> 选品中: 扫码/点选商品（校验可用库存 > 0）
    选品中 --> 选品中: 改数量/改成交价/移除行
    选品中 --> 试算中: 购物车或会员变更（160ms 防抖）
    试算中 --> 已试算: pricing/calculate 成功（返回行净额与分摊）
    试算中 --> 试算失败: 促销接口错误（收款按钮禁用）
    试算失败 --> 试算中: 调整商品或会员后重试

    已试算 --> 待支付挂单: 挂单待支付（createOrder，无支付）
    已试算 --> 收银弹窗: 收款（validateBeforeCheckout 通过且无 pricing.error）
    收银弹窗 --> 已支付: checkout 成功（paid == total、流水唯一）
    收银弹窗 --> 待支付挂单: 订单已生成但收款失败（提示可在订单列表继续收款）
    收银弹窗 --> 收银弹窗: 400/409（金额不等、流水重复）

    已支付 --> 小票: ReceiptView 展示
    小票 --> 空车: 继续开单（清空购物车并重载商品库存）
    已支付 --> 部分退货: 退款（按行净额，末次结清取剩余）
    部分退货 --> 已全额退货: 累计退款 >= 已支付

    当班中 --> 已交班: 交班（实点现金，产出长短款）
    已交班 --> 日结完成: 门店日结（同门店同营业日唯一 409）

    note right of 选品中
        离线开单分支：勾选后自动生成
        OFF-<门店号>-<时间戳36进制>
        作为 clientOrderNo 随单提交
    end note
    note right of 已支付
        触发 fl.crm.pos.order.paid.v1
        同时扣减门店可用库存
    end note
```

### 7.2 收款前的五道前端校验

`validateBeforeCheckout()` 按固定顺序短路，命中即 toast 并终止，避免用户面对笼统报错：

| 顺序 | 校验 | 提示文案（代码原文） |
| --- | --- | --- |
| 1 | 购物车非空 | 请先扫码或从商品列表加购 |
| 2 | 存在可用收银台 | 当前门店没有可用收银台，请先在「门店与班次」新增收银台 |
| 3 | 已有当班班次 | 请先开班后再收款 |
| 4 | 所有行已录入成交价（`unitPrice > 0`） | 请为购物车商品录入成交价 |
| 5 | 无行超可用库存 | `{商品名} 超过可用库存，请调整数量` |

此外 `startCheckout()` 在打开收款弹窗之前额外拦截"促销试算失败"：`促销试算未通过：{error}，请调整后重试`。

### 7.3 收款与挂单的分支

- **在线收款**：先 `createOrder(body)` 生成订单，再 `checkout(order.id, payments)`。若订单已生成但收款失败，错误条显示"订单已生成但收款失败：{message}。可在「订单与退货」中继续收款。"并 toast "订单已挂起为待支付，可在订单列表继续收款"，同时重载商品库存——这一分支把失败态转化为可继续处理的挂单态，是收银台的关键容错设计。
- **离线收款**：`offline=true` 时一次性 `createOrder({ ...body, offline: true, clientOrderNo, payments })`，不调用 `checkout`；`clientOrderNo` 为空时即时生成。
- **挂单**：`holdOrder()` 只创建订单（不带 `payments`），toast "已挂单 `{orderNo}`，待支付 `{金额}`"，并把订单记录到 `holdResult` 以便提供"前往订单列表收款"入口。

### 7.4 小票与后续动作

收款成功后打开 `ReceiptView`（第 8.2 节），关闭时提供"查看订单"（跳转订单与退货页签）与"继续开单"（关闭并保持在工作台）两个出口，收银员无需返回导航即可连续作业。

---

## 8. POS 弹窗与子流程

所有弹窗基于 `ModalShell.vue`（40 行）：遮罩 `rgba(8, 18, 26, 0.42)` + `blur(1.5px)`，容器宽 `min(width, 96vw)`（默认 `560px`），`max-height: 92vh`，`role="dialog" aria-modal="true"`，右上"关闭"按钮 + Esc 关闭 + 点击遮罩空白关闭。

### 8.1 `CheckoutDialog`（146 行）— 聚合支付

| 项 | 内容 |
| --- | --- |
| 宽度/标题 | `680px`；标题"聚合支付"，副标题按模式切换："支付合计必须等于订单应收" / "离线补传 · clientOrderNo 幂等" |
| 字段 | 订单应收（只读大号金额）；快捷支付按钮组（现金/微信/支付宝/银行卡/储值卡/其他，点击即"整单单一方式"）；"＋ 组合支付"新增一行；每行 = 支付方式下拉 + 金额输入 + 渠道流水号（可选，占位"渠道流水号（可选）"）+ "补齐" + "删除"；汇总行"已录入 / 待分配" |
| 校验 | 行数 ≥ 1；每行 `method` 非空且 `amount > 0`；`|应收 − 已录入| < 0.011`；不满足时展示"支付合计需与应收一致，且每笔金额大于 0；重复渠道流水将被后端拒绝（409）。"并禁用"确认收款" |
| 交互辅助 | 切换快捷方式会重置为单笔整额；"补齐"按其他行合计回填差额（`Math.max(0, 应收 − 其他行合计)`）；单行时"删除"禁用 |
| 提交 | 仅提交 `method/amount/transactionNo`（`transactionNo` 空串转为 `undefined`，交由后端生成） |
| 错误态 | 后端 400（`paid != total`）或 409（流水重复 / 同请求内重复单号）以 `.pos-error` 展示 `message`；提交中按钮文案"收款中…" |
| 页脚提示 | 在线："支付成功即扣减预留库存并投递 `fl.crm.pos.order.paid.v1`"；离线："恢复网络后按 clientOrderNo 幂等补传，不重复扣库存" |

### 8.2 `ReceiptView`（106 行）— 小票结构

| 分区 | 内容 |
| --- | --- |
| 头部 | 订单号（等宽字体）、时间、销售渠道（`SALES_CHANNELS`：门店购/门店自提/全渠道）、"收银台已关联/未关联收银台"、状态徽标；离线单额外显示铜色徽标"离线补传" |
| 明细表 | 商品（名称 + SKU 副行）、数量、成交价、优惠（`promotionDiscountAmount + discountAmount` 合计，为 0 显示"—"）、净额 |
| 金额区 | 商品金额、促销优惠、手工优惠、应收合计（强调行）、已收、已退（有退款时出现） |
| 支付明细 | 逐笔展示方式、支付单号、渠道流水号、金额 |
| 优惠分摊 | 存在 `allocations` 时按行展示活动名与优惠金额胶囊 |
| 页脚 | "{N} 笔支付 · {M} 行商品 · 库存已扣减"；按钮"查看订单"（跳订单页签）与"继续开单" |

### 8.3 `RefundDialog`（142 行）— 按行退款

| 项 | 内容 |
| --- | --- |
| 宽度/标题 | `760px`；标题"退货冲正"，副标题 `订单号 · 已支付 ¥X · 已退 ¥Y`；顶部说明"退款金额按行净额（含促销分摊）计算，累计不超过已支付金额与可退数量；退款后恢复门店库存并冲减销量。" |
| 可退行 | 仅展示 `quantity − refundedQuantity > 0` 的行；列：商品、可退数量、行净额（`netAmount − refundedAmount`）、本次退货输入（`min=0 max=可退数量`）、退款金额 |
| 金额算法 | 本次退货数量等于可退数量时取"剩余净额"（末次结清取剩余，避免分摊尾差残留）；否则 `剩余净额 × 本次数量 / 可退数量`，保留两位 |
| 字段 | 退款单号（默认 `RF-<时间戳36进制>`，可改，幂等键）、退款合计（只读）、退货原因（必填，占位"如：尺码不合适 / 包装破损 / 顾客取消"） |
| 校验 | 原因非空；合计 > 0；每行 `0 ≤ 数量 ≤ 可退数量`；不满足时提示"请填写退货原因，并确保至少一行退货数量大于 0 且不超过可退数量。"并禁用"确认退货" |
| 提交 | `{ refundNo, reason, lines: [{ orderLineId, quantity }] }`，仅提交数量 > 0 的行 |
| 错误态 | 超可退数量/金额 → 400；库存 `sold >= qty` 不满足 → 409；同一 `refundNo` 重复提交 → 幂等返回原退款单 |

### 8.4 `OpenShiftDialog`（73 行）— 开班

| 项 | 内容 |
| --- | --- |
| 标题 | "开班"，副标题 `{门店} · 同一收银台仅允许一个当班班次` |
| 字段 | 收银台下拉（停用项标注"（停用）"并就地提示"该收银台已停用，开班将被拒绝。"）、备用金（默认 `500` 元）、收银员（占位"默认取当前登录用户"）、备注（占位"如：早班 / 交接说明"） |
| 校验 | 未选收银台时"确认开班"禁用；提交中显示"开班中…" |
| 错误态 | 门店非 `ACTIVE`、收银台非 `ACTIVE`、同收银台已有 `OPEN` 班次均返回 `FL100409`，以 `.pos-error` 展示 |
| 页脚提示 | "开班写入当前班次备用金，交班时用于计算应缴现金。" |

### 8.5 `CloseShiftDialog`（89 行）— 交班

| 项 | 内容 |
| --- | --- |
| 标题 | "交班"，副标题 `{班次号} · {收银台号} · {收银员}` |
| 事实区 | 六个 `pos-fact`：备用金、现金销售、现金退款、应缴现金（强调色）、班次订单、开班时间 |
| 字段 | 实点现金（默认取 `expectedCash`）、长短款（只读，`实点 − 应缴`，为 0 绿色、正数警示色、负数危险色）、备注（占位"长短款原因 / 交接说明"） |
| 校验 | 班次必须为 `OPEN`（由按钮显隐保证）；后端以条件 `UPDATE ... WHERE status='OPEN'` 防并发 |
| 页脚提示 | "应缴现金 = 备用金 + 现金销售 − 现金退款" |
| 成功反馈 | toast "交班完成，长短款 ¥X"（`differenceAmount` 原样展示，含负号） |

### 8.6 `DaycloseDialog`（63 行）— 日结

| 项 | 内容 |
| --- | --- |
| 标题 | "门店日结"，副标题 `{门店} · 同一营业日仅允许一次日结` |
| 字段 | 营业日（`type="date"`，默认今日）、现金实点（元）、备注 |
| 说明文案 | "日结汇总当日已支付订单、促销优惠、退款、现金与非现金收款，并与班次备用金合并计算长短款；重复日结返回 409。" |
| 错误态 | 同门店同营业日重复日结 → `FL100409`；成功后 toast "日结完成：{daycloseNo}，实收 ¥X，长短款 ¥Y" |
| 页脚提示 | "日结完成后可在班次与订单中追溯明细" |

---

## 9. 组件清单与规模表

### 9.1 通用组件

| 组件 | CRM 路径/行数 | POS 路径/行数 | 职责 |
| --- | --- | --- | --- |
| `AppHeader` | `frontend/apps/crm-app/src/components/AppHeader.vue` · 54 | `frontend/apps/pos/src/components/AppHeader.vue` · 85 | 品牌区、租户/用户信息、演示开关与视角下拉、POS 额外含门店选择 |
| `DrawerShell` | 40 | 40 | 右侧抽屉容器（详情页），Esc/遮罩关闭，`wide` 加宽 |
| `ModalShell` | — | 40 | 居中弹窗容器（POS 专用），`width` 可配 |
| `Pager` | 75 | 74 | 分页器，默认 10 条/页，可选 10/20/50 |
| `PermissionNote` | 22 | 22 | 权限说明条，列出缺失权限点与中文标签 |
| `StatusBadge` | 97 | 19 | 状态徽标，按字典 tone 着色；CRM 版支持更多 tone |
| `StatusState` | 32 | 25 | 加载/空/错误三态占位，错误态带"重试" |

### 9.2 POS 业务组件（24 个，含命名空间目录）

| 分组 | 组件（行数） |
| --- | --- |
| pos | `WorkstationView`(910)、`StoreShiftView`(405)、`PosOrderList`(347)、`PosOrderDetail`(174)、`CheckoutDialog`(146)、`RefundDialog`(142)、`ReceiptView`(106)、`CloseShiftDialog`(89)、`StoreFormDialog`(87)、`OpenShiftDialog`(73)、`RegisterFormDialog`(67)、`DaycloseDialog`(63)、`PosModule`(49) |
| promo | `PricingPreview`(300)、`PromotionList`(201)、`PromotionFormDialog`(189)、`PromoModule`(114) |
| omni | `OmniOrderList`(410)、`OmniAcceptDialog`(227)、`OmniSplitDialog`(223)、`OmniOrderDetail`(182)、`OmniModule`(86)、`ChannelFormDialog`(75)、`ChannelView`(54)、`ShipDialog`(54) |
| stock | `StockModule`(242)、`ReconCreateDialog`(188)、`ReconListView`(140)、`StockListView`(127)、`StockAdjustDialog`(107)、`ReconDetail`(88) |

### 9.3 CRM 业务组件（59 个）

| 分组 | 组件（行数） |
| --- | --- |
| account | `AccountDetail`(390)、`AccountModule`(308)、`AccountListView`(234)、`AccountFormDialog`(185)、`AccountTimelineView`(110) |
| lead | `LeadModule`(474)、`OpportunityDetail`(290)、`LeadListView`(225)、`OpportunityBoard`(156)、`LeadDetail`(122)、`LeadFormDialog`(124)、`OpportunityFormDialog`(107)、`LeadConvertDialog`(86) |
| quote | `QuoteModule`(464)、`QuoteDetail`(221)、`QuoteFormDialog`(218)、`ContractListView`(185)、`QuoteListView`(175)、`ContractDetail`(167)、`QuoteConvertDialog`(74) |
| order | `OrderModule`(417)、`OrderDetail`(335)、`OrderListView`(210)、`OrderFormDialog`(207)、`FulfillmentView`(181)、`OrderConvertDialog`(155)、`PaymentDialog`(95)、`InvoiceLinkDialog`(94)、`ShipmentDialog`(81)、`ReturnDialog`(79) |
| member | `MemberModule`(694)、`CampaignDetail`(252)、`MemberDetail`(203)、`CampaignListView`(202)、`MemberListView`(188)、`CouponListView`(182)、`PointsLedgerView`(161)、`SegmentListView`(148)、`SegmentFormDialog`(127)、`MemberFormDialog`(121)、`CampaignFormDialog`(107)、`CouponFormDialog`(105)、`PointsAdjustDialog`(100) |
| service | `ServiceModule`(494)、`ServiceRequestDetail`(286)、`ServiceRequestList`(247)、`ServiceContractView`(197)、`ServiceRecordView`(168)、`SparePartView`(164)、`ServiceRequestFormDialog`(140)、`PartIssueDialog`(89)、`DispatchDialog`(87)、`SlaCountdown`(74)、`FollowUpDialog`(74)、`ResolveDialog`(68) |
| channel | `ChannelModule`(405)、`RebateView`(229)、`DealerListView`(205)、`ChannelInventoryView`(190)、`ChannelOrderView`(170)、`DealerFormDialog`(127)、`DealerDetail`(119)、`ChannelPortalView`(105)、`PolicyView`(96)、`DealerApproveDialog`(80) |

---

## 10. 交互状态规范

两个应用共享同一套状态语义，由 `StatusState.vue` 与 toast 机制承载。规范如下（"实现位置"列即代码落点，评审时可直接对照）：

| 状态 | 触发 | 视觉 | 文案与行为 | 实现位置 |
| --- | --- | --- | --- | --- |
| 加载 | 请求进行中 | 15px 旋转指示器 + 标题 | "正在加载门店商品与库存…" / "正在加载 POS 订单…" / "正在加载订单详情…"；不阻塞其它区块 | `StatusState.vue`（`state="loading"`） |
| 空态 | 请求成功但无数据 | 图标"空" + 标题 + 说明 | 给出下一步指引，如"购物车为空 / 扫码或点击左侧商品加入购物车，促销与优惠分摊将自动试算。"；"没有符合条件的订单 / 调整关键词、门店范围或状态筛选后重试。" | `StatusState.vue`（`state="empty"`） |
| 错误 | 请求失败 | 图标"!" + 错误信息 + 重试按钮 | 展示后端 `message`；点"重试"重新拉取当前区块 | `StatusState.vue`（`state="error"` + `@retry`） |
| 无权限 | 权限集不含任何 `crm:` 权限 | 卡片式拒绝页 | 列出所需权限点 + "重新检查权限" | `App.vue` 的 `denied` 分支 |
| 权限部分收起 | 缺部分写权限 | 顶部说明条 + 按钮不渲染 | 列出 `code + 中文说明` 的标签组 | `PermissionNote.vue` |
| 令牌失效 | 鉴权错误回调 | 全屏卡片，导航收起 | "登录态已失效"，清理本地会话 | POS `App.vue` 的 `sessionExpired` |
| 业务冲突 | 后端 409 | 弹窗内 `.pos-error` 或 toast | 展示 `FL100409` 消息原文，如"该收银台已有当班班次" | 各对话框 `error` prop |
| 参数错误 | 后端 400 | 表单提示 / 错误条 | 如"支付合计必须等于订单应收" | `CheckoutDialog` |
| 幂等命中 | 重复提交同一幂等键（`clientOrderNo` / `refundNo` / 支付单号+金额+方式） | 无错误提示，直接进入成功态 | 返回原单，不重复扣库存、不重复写支付、不重复发事件；小票显示"离线补传"徽标（离线单） | 后端服务层；前端按正常成功流程渲染 |
| 离线标记 | 勾选"离线开单" | 铜色复选框 + 等宽 `clientOrderNo` + 说明段落 | 文案随勾选切换在线/离线说明 | `WorkstationView.vue` 的 `pos-offline-box` |
| 提交中 | 异步提交进行中 | 按钮禁用 + 文案变化 | "收款中…" / "退货中…" / "开班中…" / "交班中…" / "日结中…" / "挂单中…" / "试算中…" | 各组件 `submitting` / `loading` |
| 轻提示 | 操作结果 | 底部居中 toast，3800 ms 自动消失 | `role="status" aria-live="polite"`，读屏可播报 | `App.vue` 的 `showToast()` |

加载态的另一处细节：CRM 模块容器以 `:key="模块-refreshKey-mockEnabled"` 绑定，任何"刷新"或"切换数据模式"都会重建组件，因此不存在跨数据源的脏数据残留；POS 同样以 `:key="模块-refreshKey-mockEnabled"` 重建。

---

## 11. 视觉规范

视觉令牌全部由两个应用根节点的 CSS 变量承载，且都做前缀隔离（`.crm-app` / `.pos-app`），避免污染工作台宿主样式。本节仅登记代码中真实存在的值，未在代码中出现的"设计令牌"不做补写。

### 11.1 主题变量

| 语义 | CRM（`frontend/apps/crm-app/src/styles.css`） | POS（`frontend/apps/pos/src/styles.css`） | 用途 |
| --- | --- | --- | --- |
| 正文色 | `--crm-ink: #182029` | `--pos-ink: #111a22` | 主文本 |
| 深色底 | `--crm-deep: #0d1926` / `--crm-navy: #14293d` | `--pos-deep: #08121a` / `--pos-navy: #132f44` | 顶栏渐变、深色背景 |
| 品牌信号色 | `--crm-copper: #b9643c`、`--crm-copper-bright: #e29a63` | `--pos-amber: #c97827`、`--pos-amber-bright: #eda55f` | 强调、激活态、铜橙点缀 |
| 金 | `--crm-gold: #c9a15a` | `--pos-gold: #c9a15a` | 荣誉/等级类点缀 |
| 页面底色 | `--crm-paper: #f4f2ed` | `--pos-paper: #f1efe9` | 主区背景（含右上角径向渐变） |
| 卡片底色 | `--crm-card: #ffffff` | `--pos-card: #ffffff` | 卡片/弹窗 |
| 描边 | `--crm-line: #e2ddd2` / `--crm-line-soft: #efeae0` | `--pos-line: #e2ddd2` / `--pos-line-soft: #efeae0` | 分隔线与表单边框 |
| 次级文字 | `--crm-muted: #6f7a84` | `--pos-muted: #6d7883` | 说明、表头 |
| 语义色 | ok `#2c7a60`、warn `#a9671c`、danger `#b23f36`、info `#356b86` | ok `#23795b`、warn `#a8691b`、danger `#b03a30`、info `#2f6a86` | 状态徽标、金额正负 |
| 圆角 | `--crm-radius: 14px` | `--pos-radius: 13px` | 卡片基准圆角 |
| 阴影 | `0 1px 2px rgba(13,25,38,.04), 0 14px 34px rgba(13,25,38,.06)` | `0 1px 2px rgba(8,18,26,.04), 0 14px 34px rgba(8,18,26,.06)` | 卡片浮起 |

### 11.2 字号与密度（实测值）

| 元素 | CRM | POS |
| --- | --- | --- |
| 根字号 / 行高 | `13px` / `1.55` | `13px` / `1.55` |
| 字体族 | `"PingFang SC","Microsoft YaHei","Noto Sans SC",system-ui,-apple-system,sans-serif` | 同左 |
| 数字与编码 | `"JetBrains Mono","SFMono-Regular",Consolas,...` + `tabular-nums` | 同左 |
| 表头 | `10.5px` / `font-weight 600` / `letter-spacing .04em` / 背景 `#faf8f3` / 内边距 `10px 12px` | `10.5px` / `600` / `.04em` / `#faf8f3` / `9px 12px` |
| 表格正文 | `12.5px`，单元格 `11px 12px`，表最小宽 `760px` | `12.5px`，单元格 `10px 12px`，表最小宽 `640px`（订单表内联 `min-width: 1080px`） |
| 行悬停 | `rgba(185,100,60,.035)` 系 | `rgba(201,120,39,.035)` |
| 按钮 | 内边距 `8px 14px`，圆角 `9px`，`12.5px`；`small` 变体 `4px 9px`/`7px`/`11.5px` | 同左；`primary` 为 `linear-gradient(135deg,#1f4762,#11293c)`，`copper` 为铜橙渐变，`danger` 为描边+浅底 |
| 输入框 | 内边距 `8px 10px`，圆角 `8px`，`12.5px` | 同左；字段标签 `11px`、`letter-spacing .02em` |
| 侧栏导航项 | 内边距 `7px 10px`，圆角 `7px`，`12.5px` | 同左 |
| 弹窗 | `.crm-modal` 宽 `min(720px,94vw)`，圆角 `16px`，`max-height 92vh` | `.pos-modal` 宽 `min(width,96vw)`（默认 `560px`），圆角 `15px`，`max-height 92vh` |
| 抽屉 | 宽 `min(680px,96vw)`，`wide` 为 `min(820px,96vw)` | 同结构 |
| 遮罩 | `rgba(13,25,38,.42)` | `rgba(8,18,26,.42)` + `backdrop-filter: blur(1.5px)` |
| 加载指示器 | 旋转点/圈，`0.8s linear infinite` | `15px`、`2px` 环、`0.8s linear infinite` |
| 状态徽标 | `.crm-badge`，按 `tone` 着色（`ok/warn/danger/info/gray/copper`） | `.pos-badge`，同 tone 集合；`ok` 为 `rgba(35,121,91,.09)` 底 + `rgba(35,121,91,.24)` 描边 |
| 状态筛选页签 | — | `.pos-status-tab` 胶囊 `border-radius: 999px`、内边距 `5px 10px` |

> 说明：两份 `styles.css` 中没有独立的"设计令牌文件"或设计系统包，全部变量与规则内联在样式表中，因此跨应用复用仅靠命名约定与数值对齐，不依赖共享包。若后续要统一主题，需抽取令牌层——本轮不改代码，仅登记现状。

---

## 12. Mock 演示模式与开关

两个微应用都默认"无令牌即演示数据"，便于独立预览与售前演示；一旦嵌入工作台且携带真实令牌，自动切真实接口。

| 应用 | 存储键 | URL 参数 | 环境变量 | 默认逻辑 | 代码位置 |
| --- | --- | --- | --- | --- | --- |
| CRM | `fl.crm.mock`（值 `0`/`1`） | `?crmMock=1\|0`，兼容 `?mock=` | `VITE_CRM_MOCK`（`0/false` 关，`1/true` 开） | 未显式指定时 `return !hasToken`，即无登录态用演示数据 | `frontend/apps/crm-app/src/api.js` |
| POS | `fl.pos.mock` | `?posMock=1\|0`，兼容 `?mock=` | `VITE_POS_MOCK` | 未显式指定时 `return !hasToken` | `frontend/apps/pos/src/api.js` |
| POS 工作空间 | `fl.pos.workspace` | — | — | 保存 `{storeId, registerId}`，恢复门店与收银台选择 | `frontend/apps/pos/src/App.vue` |

优先级从高到低：环境变量 → URL 参数 → localStorage → 默认逻辑。这一顺序在 `api.js` 的 `isMockEnabled()` 中逐条短路实现，任一环节命中即返回，不再继续判断。

补充约定：

- **演示视角切换**：仅 mock 模式下 `AppHeader` 显示视角下拉（`:show-persona="mockEnabled && !denied"`），可用 `?persona=director|sales|salesops|viewer`（CRM）与 `?persona=manager|cashier|omniops|viewer`（POS）直接指定。真实模式下若登录态权限以 `crm:` 开头，视角下拉被锁定。
- **切换提示**：POS 切换 mock 时 toast "已切换到演示数据，可直接体验扫码开单与全渠道履约" / "已切换到真实接口 /api/crm/**，请确认网关与客户域零售服务已就绪"；切回真实接口会清空 `registerId`。
- **数据自洽性**：演示数据来自 `frontend/apps/crm-app/src/mock/`（`data.js`、`service.js`、`transport.js`、`commerce.js`）与 `frontend/apps/pos/src/mock/`（`data.js`、`service.js`）；CRM 演示字典与后端枚举存在 9 组差异（G-09），因此演示模式下的状态值不能直接用于真实接口联调。
- **宿主注入**：工作台通过 `VITE_CRM_APP_URL`（示例 `http://localhost:5183/crm-app.js`）加载微应用并传入 `token` / `apiBase` / `tenantId` / `tenantName` / `userName` / `permissions` / `roles` / `mock` 等 props，`mock` 显式为布尔时覆盖 URL 与存储判定。

---

## 13. 多端与可用性

| 主题 | 现状（代码事实） | 评价与约束 |
| --- | --- | --- |
| 键盘操作 | 扫码输入框回车提交（`@keyup.enter="scan"`）；订单列表关键词回车查询；自提核销码回车提交；弹窗与抽屉 Esc 关闭 | **没有全局快捷键**（无 F2/F4/F8 类收银热键），也未在扫码框设置 `autofocus`。收银员需先鼠标点击扫码框再扫码，多台设备轮换时体验偏弱，列入第 14 章易用性建议 |
| 扫码枪输入 | 扫码枪按键盘设备处理，输出"字符流 + 回车"即可被扫码框捕获 | 依赖扫码枪配置为回车后缀；未做前后缀过滤与输入节奏识别 |
| 触摸目标 | 商品卡片整卡可点（`.pos-product` 为 `button`）、数量步进器为独立按钮并带 `aria-label`（减少数量/增加数量）、弹窗按钮内边距 `8px 14px` | 未显式设置最小 44px 触摸高度，收银一体机触摸场景下建议实测 |
| 无障碍语义 | 弹窗 `role="dialog" aria-modal="true"`；toast `role="status" aria-live="polite"`；导航 `aria-label="零售 POS 导航"` / `"客户域微应用导航"`；关键输入带 `aria-label`（如"第 N 笔支付金额"、"选择收银台"） | 未做完整焦点陷阱（弹窗打开后 Tab 仍可移出），属已知缺陷 |
| 分辨率 | POS 表格设最小宽（订单表 `1080px`），外层 `.pos-table-wrap` 横向滚动；CRM 表格最小宽 `760px` | 1280×800 及以上可分栏展示；1024 宽下左中右三栏会压缩，建议 1366 起 |
| 断网/弱网 | 无本地队列（G-04）；离线开单靠 `offline=true` + `clientOrderNo` 人工重提 | 门店须保证网络；断网期间需纸质单事后补录 |
| 多端一致性 | POS 支持独立预览（`standalone.js`）与工作台嵌入（`micro.js`）；两者共用同一套组件与样式 | 独立预览默认演示数据，嵌入默认真实接口，演示与联调切换成本低 |
| 国际化 | 两个应用均为简体中文硬编码，无 i18n 框架 | 暂无多语言能力，交付范围以中文为主 |

---

## 14. 待整改项

| 序号 | 整改项 | 现状与影响 | 建议处置 | 关联 |
| --- | --- | --- | --- | --- |
| 1 | 前端字典与后端枚举 9 处口径差异 | CRM 演示模式下 `A/B/C/D`、`CONTACTED/LOST`、`QUALIFY/PROPOSAL`、`PENDING_APPROVAL/CONVERTED`、`PENDING_SIGN/ACTIVE/CLOSED`、`STRATEGIC/GOLD/SILVER/BRONZE`、`SALES/PAYMENT/GROWTH`、`P1~P4`、服务类型均与后端不同；切真实接口后状态徽标与筛选项会显示原值而非中文 | 前端对齐后端字面量，或补一层显示映射；整改前真实模式联调需以后端枚举为准 | ⚠ G-09 |
| 2 | 离线开单提示易被误解为"断网可用" | 界面已写明"恢复网络后按 clientOrderNo 补传"，但复选框标签"离线开单（clientOrderNo 幂等补传）"仍可能被一线理解为离线收银 | 保持文案，但在培训材料与售前口径中明确"无本地队列、需人工重提"；后续若要真离线需新增本地队列能力 | ⚠ G-04 |
| 3 | 挂单无独立入口 | 挂单后仅有一条"最近挂单"提示条，刷新或切换页签后需到"订单与退货"页签按待支付筛选找回 | 在收银台右栏增加"待支付订单（N）"常驻入口，或新增挂单池页签 | ⚠ G-06 |
| 4 | 无收银热键与扫码框自动聚焦 | 高峰期键盘效率受限；每次开单需先点扫码框 | 增加扫码框 `autofocus` 与提交后回焦；引入 F 系列热键（需产品定义键位映射） | 易用性建议（非缺陷） |
| 5 | 弹窗缺少焦点陷阱 | 打开弹窗后 Tab 仍可移动到遮罩后的页面元素，键盘用户可能误操作背景表单 | 在 `ModalShell` / `DrawerShell` 增加焦点循环与 `inert` 背景 | 易用性建议 |
| 6 | 库存与价格来源不统一 | 商品来自 `/api/scm/products`，失败回退库存 SKU；条码与称重商品无主数据支撑，价格为空时要求收银员手工录入 | 交付前与 SCM 确认商品接口返回 `unitPrice`；称重商品按整件 SKU 建档 | ⚠ G-05 |
| 7 | 券与会员价未接入收银台 | 会员输入框仅作为 `memberId` 入参与订单记录，不触发折扣；券只能在会员与营销页签核销 | 界面不得出现"会员自动折扣""券抵扣"类文案 | ⚠ G-01、G-02 |
| 8 | 行业矩阵文档口径过时 | `docs/industry-matrix/02-gap-module-catalog.md` 仍记载"POS 前端页签待交付、离线补单未实现" | 由产品规划师在下一轮矩阵基线修订；本轮交付文档以代码为准 | ⚠ G-10 |
| 9 | 全渠道无退货入口 | `frontend/apps/pos` 全渠道模块只提供接入、路由、拆单、发货、备货、自提核销，**没有退货页签与按钮**；门店侧退货只能走收银台"订单与退货"（POS 退款），线上单退货只能走 `frontend/apps/crm-app` 销售订单退货 | 全渠道订单详情页增加"退货"入口前，须先补齐后端接口；当前应在前端与培训中明确"线上退货不在 POS 办理" | ⚠ G-03 |
| 10 | 无组合促销与满赠配置界面 | 促销页签仅支持 `FULL_REDUCTION` / `PERCENT_DISCOUNT` / `THRESHOLD_DISCOUNT` 三类，规则维度为 SKU / 最小数量 / 最小金额；组合促销、满赠、限时特价无表单 | 复杂促销拆分为多条单规则；待类型扩展后再补界面 | ⚠ G-07 |
| 11 | 无电商平台对接界面 | 全渠道页签仅维护渠道主数据与订单，不含平台授权、拉单配置、商品映射等界面 | 渠道订单由外部系统调用 `POST /api/crm/omni/orders` 接入；对接工作由集成方承担 | ⚠ G-08 |

---

## 变更记录

| 版本 | 日期 | 修订人 | 修订说明 | 影响章节 |
| --- | --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 业务域产品经理 | 首版创建 | 全文 |
