# P47 缺口补齐复测报告（真实浏览器）

- 复测对象：`fenglin-cloud-hub` main 基线 `e67e72a` + 补丁 `0001-gap-close` / `0002-retest-gap-close`
- 复测时间：2026-12-21（Asia/Shanghai）
- 复测方式：真实 Chrome（`/opt/google/chrome/chrome`）+ Playwright（`playwright-core`，headful，`timezoneId=Asia/Shanghai`），所有被测页面 URL 均带 `mock=0`，未使用接口 mock，未用 curl 代替点击
- 结论：**可合入**（第五轮 0004 复测，物流全链路通过，详见第 12 章；第 11 章的不可合入结论已被 0004 修复）。A/C/D 与 3 条回归通过；B 已打通（派车 ASSIGNED、SCM 运单 `SHP-202612-0003`、时间本地 08:00）

---

## 1. 环境与补丁

| 项 | 实际值 |
| --- | --- |
| 仓库 HEAD | `e67e72a192d28269c07fe979cdd9837115392680`（`e67e72a feat(qa): 三条链路浏览器测试修复与缺口补齐`） |
| 补丁 0001 | `git apply -p1 --exclude=P47-GAP-CLOSE-REPORT.md` 成功，47 个文件全部落地 |
| 补丁 0002 | 同上顺序应用成功，除 `P47-GAP-CLOSE-REPORT.md` 外全部落地（该文件不在仓库，按要求跳过） |
| 应用后工作区 | 57 个文件变更 + 17 个新增文件，`git status` 共 62 条（含本地软链，见下）；未 commit、未 push |
| JDK | Temurin 21.0.13.1+2（`/home/trae/tools/jdk-21.0.13.1+2`） |
| Maven | 3.9.9，离线仓库 `~/.m2/repository` |
| 后端构建 | `mvn -o -B -q -DskipTests package` → 退出码 0（12 个平台 jar + 16 个域 jar） |
| 前端构建 | `npm ci` 成功（237 包）+ `npm run build` 退出码 0（19 个应用产物，含 cln/edu/tms/pos） |
| 服务启动 | `FL_KMS_KEY_FILE="" FL_HCM_PORT=18087 FL_FIN_PORT=18088 setsid bash scripts/start-local.sh --no-build --keep-alive`；全部服务健康检查通过 |
| 端口占用 | 8087/8088 被 `browser-ctrl` 占用（已知），HCM/FIN 按指定改到 18087/18088 |
| 微应用静态服务 | `scripts/serve-spa.mjs` 的 `MICRO_APPS` 补丁后已含 cln/edu/tms/pos；其路径解析为 `web/<app>-app/dist`，本地补软链 `web/cln-app→cln`、`web/edu-app→edu`、`web/tms-app→tms`、`web/pos-app→pos` 后 `/micro/cln/cln-app.js`、`/micro/edu/edu-app.js` 均 200 |
| 前端入口 | 工作台 `http://localhost:5173`、管理端 `http://localhost:5174` |
| 账号 | 本地一次性口令来自 `.run/local-credentials.env`（不落报告） |

### 1.1 租户套件与角色准备（均通过管理端 UI 操作）

- 管理端 `platformadmin` 登录 → 租户套件管理 → 选择 `tnt_demo` → 依次「安装套件」：`healthcare`、`education`、`logistics`，三个实例最终均为 `INSTALLED`（截图 `prep-suite-installs.png`）。
- 租户成员与角色（`tnt_demo`）：
  - `zhangsan`：`EMPLOYEE`、`TMS_DISPATCHER`、`CLN_REGISTRATION_CLERK`、`EDU_ADMISSION_OFFICER`、`FINANCE_MANAGER`（R1 令牌失效时追加 `EDU_TEACHER` 触发令牌版本自增）
  - `zhengshuang`：`EMPLOYEE`、`EDU_TEACHER`（D 项“无院区声明角色”）
- 截图：`prep-tenant-members.png`

> 说明：租户侧 `FINANCE_MANAGER` 在 IAM 中并未被授予 `fin:education:*`（仅 `PLATFORM_ADMIN` 拥有），因此 A 项收费项目以管理端 `platformadmin`（`tnt_demo` 成员、全院区、含 `fin:education:write`）执行，属真实管理端账号，不是 mock。

---

## 2. 复测结果总览

| 编号 | 项目 | 结果 | 关键证据 |
| --- | --- | --- | --- |
| A | 教育：收费项目生效日期默认今日并保存；新建招生计划；列表「有效期」有值 | **通过** | 默认 `2026-12-21`；`FEE-QA-625037` 创建成功；有效期 `2026-12-21 → —`；计划 `PLN2026SPRING000001` |
| B | 物流：`/api/scm/tms/meta` 客户 3 条；派车员页面建单→提交→确认→派车 | **失败（阻断）** | 客户 3 条通过；页面建单被 400 `FL` 时间格式校验拦截，无运单号/调度单号 |
| C | 挂号：号源弹窗院区/科室中文下拉；挂号记录首行中文患者 + 内科/医生，无 D001、无空「/」 | **通过** | 下拉含中文院区科室；记录首行 `复测患者周 \| 内科 / 王明` |
| D | 教育：无院区声明角色显示“未分配院区，请联系管理员”，不白屏不报错 | **通过** | 提示完整展示，页面正常渲染 8 个页签 |
| R1 | 令牌失效跳登录且无残留按钮 | **通过** | 跳转 `/login?redirect=/workbench?mock=0`，会话清空，仅 1 个「登录」按钮 |
| R2 | 统一搜索管理员命中患者 | **通过（附条件）** | `platformadmin` 命中 2 条（含患者）；`tenantadmin` 命中 0 条（无 `cln:*` 权限，属权限过滤） |
| R3 | POS 退货成功 | **通过（附条件）** | 订单详情内退货成功：状态“已退款”、已退 ¥1,199.00、退货单 `RF-MXWHXDPA`；列表行「退货」按钮为缺陷路径（见 DEF-02） |

---

## 3. A 教育：收费项目与招生计划

### 步骤

1. `platformadmin` 登录工作台，选择 `tnt_demo`，进入 `/apps/edu?mock=0&tab=finance&rv=fee-items`。
2. 点「新建收费项目」，读取「生效日期」默认值，填写编码/名称后「保存」。
3. 读取列表新增行的「有效期」列。
4. 进入 `/apps/edu?mock=0&tab=admission&rv=plans`，点「新建计划」，选择批次 `SPRING`、填写报名起止，保存。

### 预期

- 生效日期默认今日（2026-12-21），保存成功；
- 列表「有效期」列有值；
- 招生计划创建成功。

### 实际

| 检查点 | 实际 |
| --- | --- |
| 生效日期默认值 | `2026-12-21` |
| 保存提示 | `收费项目 FEE-QA-625037 已创建` |
| 列表行 | `FEE-QA-625037 / 复测学费-2026秋 / 学费 / 高职 全部专业 / 6,000.00 / 财政票据 / 按学期比例 / 2026-12-21 → — / 启用` |
| 表头 | `项目编码、收费项目、费用类型、适用范围、标准金额、票据、退费规则、有效期、状态、操作` |
| 招生计划 | `招生计划 PLN2026SPRING000001 已创建（草稿）`，列表新增该计划（大数据技术 · 浦东校区 · 60 人） |
| 页面异常 | 无 |

证据：`screenshots/A-edu-fee-items-list-before.png`、`A-edu-fee-item-dialog.png`、`A-edu-fee-item-saved.png`、`A-edu-plan-dialog.png`、`A-edu-plan-created.png`

> 首轮执行时同编码/同学期重复提交被后端 `FL240121 收费项目已存在` 拒绝，属正常唯一性校验；改用唯一编码后通过。

---

## 4. B 物流：TMS 客户主数据与页面派车闭环

### 步骤

1. 管理端账号在 `/apps/tms?mock=0&tab=dispatch&sub=fleet` 完成「车辆建档」「新建班次」。
2. 浏览器内以当前登录态请求 `/api/scm/tms/meta`，核对客户条数。
3. `zhangsan`（`TMS_DISPATCHER`）进入 `/apps/tms?mock=0&tab=order&sub=orders`，点「新建运输订单」，选择客户「华东制造集团」、上海→苏州、填写发收货与货物明细，点「创建草稿订单」。
4. 期望随后「提交」→「确认并建计划」→「确认订单并建运单」→ 调度池「生成派车单」→「指派车辆」→「确认指派」，取得运单号与调度单号。

### 预期

- meta 客户 3 条且为中文名；
- 页面可完成建单→提交→确认→派车，并拿到运单号、调度单号。

### 实际

**通过部分**

- `GET /api/scm/tms/meta` 200：`sites 2 / customers 3 / drivers 3 / carriers 3 / lanes 3`（车辆 1 台为本轮新建）。
- 客户 3 条：`丰麟回归客户`、`华东制造集团`、`星河零售连锁`；建单弹窗「客户」下拉同样为这 3 个中文名。
- 车辆建档成功：`车辆 沪A·QA9497 已建档`。

**阻断部分**

| 操作 | 实际结果 |
| --- | --- |
| 新建司机班次（车辆与班次页） | 失败提示：`班次开始时间 必须为 ISO-8601 UTC 时间：2026-12-21T08:00:00` |
| 新建运输订单（派车员页面） | 失败提示：`最早提货时间 必须为 ISO-8601 UTC 时间：2026-12-22T09:00:00`，订单未创建，无运单号 |
| 后续 提交/确认/派车 | 无订单可操作，未执行；调度单号未取得 |

证据：`screenshots/B-tms-fleet-before.png`、`B-tms-vehicle-created.png`、`B-tms-shift-created.png`、`B-tms-orders-before.png`、`B-tms-order-dialog.png`、`B-tms-order-draft.png`

### 根因（已定位到源码）

- 前端把 `datetime-local` 的本地时间直接拼秒后提交：
  - `web/tms/src/components/OrderModule.vue:464` `requiredPickupAt: \`${createForm.requiredPickupAt}:00\``
  - 同类问题见班次 `startAt/endAt`
- 后端要求 ISO-8601 UTC（必须带 `Z`/偏移）：
  - `domains/scm/src/main/java/com/fenglin/cloud/scm/ScmTmsSupport.java:207-216`，`Instant.parse(value)` 失败即返回 `必须为 ISO-8601 UTC 时间`
- 该缺陷在基线 `e67e72a` 即存在（两个文件均只在该基线提交中引入/修改），补丁 0001/0002 未触及；但直接导致本轮 B 的验收路径不可完成。

**结论：B 不通过（P0 阻断）。**

---

## 5. C 挂号：中文院区/科室下拉与记录展示

### 步骤

1. `platformadmin` 进入 `/apps/cln?mock=0&tab=registration` →「批量生成号源」。
2. 读取「院区」「科室」下拉选项；选择徐汇院区 → 内科，填写医生，生成并「发布」。
3. `zhangsan`（`CLN_REGISTRATION_CLERK`）在「患者主索引」新建实名患者（合法身份证号、手机号、隐私授权）。
4. 进入「号源与挂号」→「挂号台」，检索患者、选内科号源、「确认挂号」。
5. 切到「挂号记录」，读取首行。

### 预期

- 号源弹窗院区/科室为中文下拉；
- 挂号成功；
- 记录首行形如「患者中文名 | 内科 / 医生名」，无 D001、无空「/」。

### 实际

| 检查点 | 实际 |
| --- | --- |
| 院区下拉 | `请选择院区`、`丰麟示范医院·徐汇院区`、`丰麟示范医院·总院` |
| 科室下拉（徐汇院区） | `请选择科室`、`信息科`、`内科`、`外科` |
| 号源生成 | `号源已生成：王明 2026-12-21 AM`；卡片：`内科 · 丰麟示范医院·徐汇院区 · 上午 · 08:00–12:00` |
| 号源发布 | `号源已发布：王明 2026-12-21 AM` |
| 挂号结果 | `挂号成功：REG20261221000001，排队号 A001`，凭条含“科室 / 医生 内科 / 王明”“收费单 chg_2fe83724eb5b405e” |
| 记录首行 | `REG20261221000001`、`复测患者周`、`内科 / 王明`、`A001`、`¥15.00`、`已挂号`、`已支付` |
| D001 / 空「/」 | 未出现；科室与医生均为中文名 |

证据：`screenshots/C-cln-slot-board-before.png`、`C-cln-slot-dialog.png`、`C-cln-slot-created.png`、`C-cln-slot-published.png`、`C-cln-patient-form.png`、`C-cln-patient-created.png`、`C-cln-registration-desk.png`、`C-cln-registration-success.png`、`C-cln-registration-records.png`

补充观察（不判失败）：
- 医生字典来自既有号源（`ClnOrgService` 从 `cln_schedule_slot` 聚合），空库时「医生」下拉为空，需手填医生标识与姓名；本轮手填 `DOC-QA-001 / 王明` 后正常。
- 无证件号的患者挂号被后端拒绝：`患者未实名或缺少监护人授权`；补录合法身份证号后通过（实名校验符合预期，但建档表单未提前提示，仅作可用性记录）。

---

## 6. D 院区提示

### 步骤

`zhengshuang`（仅 `EMPLOYEE` + `EDU_TEACHER`，无 `X-FL-Campus/Campuses` 声明）登录 `tnt_demo`，进入 `/apps/edu?mock=0&tab=academic&rv=courses`。

### 预期

显示“未分配院区，请联系管理员”，页面不白屏、不抛错。

### 实际

- 提示原文：`未分配院区，请联系管理员。 当前账号的院区数据范围为空，校区下拉因此没有可选项，学籍/班级/招生计划等表单 无法选择校区；请管理员在角色数据范围中分配院区后重新进入。`
- 页面正常渲染：侧栏页签 `学籍花名册、异动办理、学籍统计、课程库、教学计划、班级与名单、排课与课表、考试安排`，课程库主体可见。
- 页面级 JS 异常：无（`pageerror` 为空；无 4xx/5xx 资源请求）。
- 顶部仍显示“真实接口”，证明未落入 mock。

证据：`screenshots/D-edu-no-campus.png`

---

## 7. 回归抽查

### R1 令牌失效跳登录且无残留按钮 — 通过

1. `zhangsan` 登录并进入 `/workbench?mock=0`（失效前可见按钮 2 个）。
2. 管理端 `platformadmin` → 租户成员 → `zhangsan` 追加 `EDU_TEACHER` 并保存（IAM 令牌版本自增）。
3. 工作台页面刷新（触发带旧令牌的请求）。

实际：
- 跳转 `http://localhost:5173/login?redirect=/workbench?mock=0`；
- `sessionStorage['fl.workbench.session']` 为 `null`；
- 可见按钮仅 1 个：`["登录"]`；工作台导航（统一待办/应用中心）不再渲染。

证据：`screenshots/R1-workbench-before-invalidation.png`、`R1-role-change-in-admin.png`、`R1-token-expired-redirect.png`

### R2 统一搜索管理员命中患者 — 通过（附权限条件）

- `platformadmin`：工作台全局搜索「复测患者周」→ `/workbench/search?q=复测患者周`，页面显示 `“复测患者周” 共命中 2 条，结果已按租户、单元、数据范围与权限码四层过滤`，命中行含 `复测患者周 · 2026-12-21 · dep_internal`。
- 对照：`tenantadmin` 同一关键词命中 0 条；其登录态权限中无任何 `cln:*`（IAM 未把医疗套件权限并入 `TENANT_ADMIN`），属权限过滤而非索引缺失（联想接口对两者均能召回该患者）。

证据：`screenshots/R2-search-patient.png`

### R3 POS 退货成功 — 通过（附路径条件）

- `tenantadmin` 进入 `/apps/pos?mock=0&tab=cashier&sub=orders`，打开 `POS-2026-0001`（已支付 ¥1,199.00）详情，点「退货冲正」，填写原因「复测退货-包装破损」，提交。
- 结果：订单状态变 `已退款`；已收/已退 `¥1,199.00 / ¥1,199.00`；支付单 `PAY-2026-0001` 状态 `已退款`；退货记录 `RF-MXWHXDPA · 租户管理员 · 复测退货-包装破损`。
- 缺陷路径（DEF-02）：列表行内「退货」按钮直接打开退货弹窗时无商品行、退款合计 ¥0.00、确认按钮禁用，无法提交；改走「详情 → 退货冲正」后成功。该问题首轮已复现并记录弹窗文本，因订单随即被全额退款、截图被成功态覆盖，未保留缺陷态图片。

证据：`screenshots/R3-pos-orders-before.png`、`R3-pos-order-detail.png`、`R3-pos-refund-dialog.png`、`R3-pos-refund-success.png`

---

## 8. 缺陷清单与分类

| 编号 | 级别 | 分类 | 描述 | 影响 | 证据 |
| --- | --- | --- | --- | --- | --- |
| DEF-01 | **P0 阻断** | 功能缺陷（前后端契约） | TMS 前端把 `datetime-local` 本地时间（如 `2026-12-22T09:00:00`）直接提交，后端 `Instant.parse` 要求 ISO-8601 UTC，建单/建班次全部 400 | 页面无法建单→确认→派车，B 验收项不可完成，无运单号/调度单号 | `B-tms-order-draft.png`、`B-tms-shift-created.png`；源码 `OrderModule.vue:464`、`ScmTmsSupport.java:207-216` |
| DEF-02 | P2 | 交互缺陷 | POS 订单列表行「退货」按钮把列表摘要订单直接传给退货弹窗（`PosOrderList.vue` 行内 `openRefund(order)`），摘要无 `lines`，`RefundDialog.vue` 商品行为空、退款合计 ¥0.00、确认按钮禁用；经「详情 → 退货冲正」正常 | 列表快捷退货不可用，用户需多点一步；不阻断退款能力 | 首轮 R3 实测弹窗文本：仅表头、无商品行、`退款合计 ¥0.00`、提示“请填写退货原因，并确保至少一行退货数量大于 0…”；该次截图随后被详情路径成功截图覆盖，订单已全额退款后不可复现 |
| DEF-03 | P2 | 数据范围/权限缺口 | 租户侧 `FINANCE_MANAGER` 在 IAM 无 `fin:education:*`，`TENANT_ADMIN` 无 `cln:*`；教育与医疗页面必须由平台管理员操作或另行授予 | 租户管理员在自己租户内看不到教育收费/挂号数据，统一搜索对患者 0 命中 | 本轮角色准备与 R2 对照结果 |
| DEF-04 | P3 | 可用性 | 患者建档表单未提示“必须实名（证件号）”，挂号时才报 `患者未实名或缺少监护人授权` | 建档返工 | `C-cln-patient-form.png` |

> DEF-01 为基线 `e67e72a` 既有缺陷，非 0001/0002 引入；但它是本轮 4 个修复项之一（B）的验收路径，必须闭环后才可判定合入。

---

## 9. 结论

**不可合入。**

- A、C、D 三个修复项与 3 条回归抽查均通过，补丁在这些方向上有效，且未观察到新增回归。
- B 项只完成了“客户主数据 3 条”的一半；页面建单在真实浏览器中被时间格式校验 400 拦截，无法取得运单号与调度单号，属于交付级阻断（DEF-01）。
- 建议：修复 TMS 时间序列化（前端 `new Date(local).toISOString()` 或后端兼容本地时间），并回归「班次创建 → 建单 → 提交 → 确认 → 派车」；同时处理 DEF-02，评估 DEF-03 的租户角色权限基线。
- 本轮未做任何 commit / push。

---

## 10. 截图索引

| 场景 | 文件 |
| --- | --- |
| 准备：套件安装 | `screenshots/prep-suite-installs.png` |
| 准备：租户成员角色 | `screenshots/prep-tenant-members.png` |
| A 教育 | `A-edu-fee-items-list-before.png`、`A-edu-fee-item-dialog.png`、`A-edu-fee-item-saved.png`、`A-edu-plan-dialog.png`、`A-edu-plan-created.png` |
| B 物流 | `B-tms-fleet-before.png`、`B-tms-vehicle-created.png`、`B-tms-shift-created.png`、`B-tms-orders-before.png`、`B-tms-order-dialog.png`、`B-tms-order-draft.png` |
| C 挂号 | `C-cln-slot-board-before.png`、`C-cln-slot-dialog.png`、`C-cln-slot-created.png`、`C-cln-slot-published.png`、`C-cln-patient-form.png`、`C-cln-patient-created.png`、`C-cln-registration-desk.png`、`C-cln-registration-success.png`、`C-cln-registration-records.png` |
| D 院区提示 | `D-edu-no-campus.png` |
| R1 令牌失效 | `R1-workbench-before-invalidation.png`、`R1-role-change-in-admin.png`、`R1-token-expired-redirect.png` |
| R2 统一搜索 | `R2-search-patient.png` |
| R3 POS 退货 | `R3-pos-orders-before.png`、`R3-pos-order-detail.png`、`R3-pos-refund-dialog.png`、`R3-pos-refund-success.png` |

所有截图均为真实 Chrome 页面整页截图，未裁剪拼接。

### 第四轮（0003）追加截图

| 场景 | 文件 |
| --- | --- |
| 车辆/班次创建 | `R4-tms-vehicle-shift-ok.png` |
| 建单（页面默认时间） | `R4-tms-order-dialog-defaults.png`、`R4-tms-order-created.png`、`R4-tms-order-submitted.png` |
| 确认与计划 | `R4-tms-order-confirmed.png`、`R4-tms-order-detail-after-confirm.png` |
| 调度池/派车单 | `R4-tms-dispatch-pool.png`、`R4-tms-dispatch-dialog.png`、`R4-tms-dispatch-created.png` |
| 指派失败（准驾车型） | `R4-tms-assign-filled.png`、`R4-tms-dispatched.png` |
| POS 列表直接退货 | `R5-pos-orders.png`、`R5-pos-refund-dialog.png`、`R5-pos-refund-success.png` |
| 权限 | `R6-cln-tenantadmin-patient-list.png`、`R6-edu-finance-readonly.png` |

---

## 11. 第四轮复测（补丁 0003-retest2-gap-close）

### 11.1 准备

| 项 | 实际 |
| --- | --- |
| 基线 | 本轮沙箱重建后工作区 HEAD 为 `f30a970`（内容等价于 `e67e72a` + 0001/0002，93 个文件），0003 在其上应用 |
| 补丁 | 在 0001、0002 之后顺序应用 `0003-retest2-gap-close.patch`，除 `P47-GAP-CLOSE-REPORT.md` 外全部落地；改动集中在 `ScmTmsSupport`/TMS、POS、CLN 前端与 IAM 迁移 `V134__tenant_admin_vertical_permissions.sql` |
| 重建 | `mvn -o -B -q -DskipTests package`（全量，含 scm/cln/iam）；`npm run build`（含 tms/pos/cln 工作区），均退出码 0 |
| 重启 | 新实例全量重启（H2 为内存库，重启后数据回到种子态）：重新在管理端给 `tnt_demo` 安装 healthcare/education/logistics 三套件，并给 `zhangsan` 授予 `TMS_DISPATCHER` |
| 账号 | `platformadmin`（管理端）、`tenantadmin`（TENANT_ADMIN）、`caiwuzhuguan`（FINANCE_MANAGER）、`zhangsan`（派车员） |
| 服务 | 8080 网关、8081 IAM、8094 SCM、8104 CLN 及 5173/5174 前端全部健康；页面均带 `mock=0`，顶部显示“真实接口” |

### 11.2 结果总览

| 编号 | 项目 | 结果 |
| --- | --- | --- |
| 1 | 物流：页面默认时间建单 → 提交 → 确认 → 派车，拿到运单号与调度单号；班次创建可用 | **部分通过 / 派车阻断** |
| 2 | POS：列表直接「退货」，弹窗有订单号/金额/可退商品并可完成退款 | **通过** |
| 3 | 权限：TENANT_ADMIN 打开医疗患者列表；FINANCE_MANAGER 读教育收费、写 403 | **通过** |

### 11.3 第 1 项：物流全链路

| 步骤 | 实际 | 判定 |
| --- | --- | --- |
| 新建司机班次 | `司机班次已创建`（`toUtcIso` 修复生效，不再报 ISO-8601 错误） | 通过 |
| 新建运输订单（提货/送达保留页面默认 `2026-12-21T08:00` / `T16:00`，仅补城市） | `订单 TMS20261221000001 已创建为草稿` | 通过 |
| 提交 | `订单 TMS20261221000001 已提交，等待确认` | 通过 |
| 确认并建计划 | `订单已确认，已关联 SCM-04 运输计划与运单`，计划号 `TP-202612-0003` | 通过 |
| 生成派车单 | `派车单 DSP20261221000001 已生成，请完成车辆与司机指派`（调度单号已取得） | 通过 |
| 指派车辆/司机（车辆 `沪A·R33372`、司机 `张建国 · A2`、班次 `00:00-10:00`，必要时勾选“越权放行”） | 失败：`司机准驾车型未登记，不能派车`（409 `FL...`），指派弹窗停留不关闭 | **失败** |
| 运单号 | 订单详情 `shipmentNo` 仍为 `null`，页面“SCM 运单”列为 `—`，“同步运单”按钮禁用 | 未取得 |
| 调度单号 | `DSP20261221000001` | 已取得 |

补充观察（不改变判定）：
- 订单详情把页面默认 `08:00/16:00` 显示为 `00:00/08:00`，是前端按 UTC 展示、提交按本地转 UTC 造成的显示偏差（DEF-07，P3）。
- 网点主数据不返回城市：`ScmMasterDataService` 构造 `TmsSite(..., null, address)`，页面默认地址没有城市，不手工填写城市会报 `提货地址 无法解析坐标，请在地图选点后提交`（DEF-06，P2；本轮已手填“上海/苏州”绕开）。
- 根因（DEF-05，P0）：`scm_tms_driver_shift.driver_license_type` 只能由建班次请求写入，而页面「新建司机班次」表单没有准驾车型/资格字段（`DispatchModule.vue` 班次弹窗仅 8 个字段），后端也不从 `scm_tms_driver` 回填；`ScmTmsDispatchService.assign` 无条件执行 `assertQualified`，`driverLicenseType` 为空即 409。结果是**任何页面新建的班次都无法完成派车**，运单号也无法生成。

证据：`screenshots/R4-tms-vehicle-shift-ok.png`、`R4-tms-order-dialog-defaults.png`、`R4-tms-order-created.png`、`R4-tms-order-submitted.png`、`R4-tms-order-confirmed.png`、`R4-tms-dispatch-pool.png`、`R4-tms-dispatch-dialog.png`、`R4-tms-dispatch-created.png`、`R4-tms-assign-filled.png`、`R4-tms-dispatched.png`、`R4-tms-order-detail-after-confirm.png`

### 11.4 第 2 项：POS 列表直接退货

- 订单列表行 `POS-2026-0001`（已支付 ¥1,199.00）直接点「退货」。
- 弹窗内容：`退货冲正`、`POS-2026-0001 · 已支付 ¥1,199.00 · 已退 ¥0.00`、商品行 `丰麟智能咖啡机 Pro / SKU-RETAIL-001 / ¥1,299.00 / 可退 1 / 行净额 ¥1,199.00 / 本次退货 ¥1,199.00 / 退款金额 ¥1,199.00`，`退款合计 ¥1,199.00`，确认按钮可点击。
- 填写原因“复测退款-包装破损”后提交成功：订单状态 `已退款`、已退 ¥1,199.00、支付单 `PAY-2026-0001` 已退款、退款单 `RF-MXWJ67HU`。
- 空弹窗缺陷（上一轮 DEF-02）已修复。

证据：`screenshots/R5-pos-orders.png`、`R5-pos-refund-dialog.png`、`R5-pos-refund-success.png`

### 11.5 第 3 项：权限

**TENANT_ADMIN（`tenantadmin`）访问医疗患者列表**

- `GET /api/cln/patients?page=1&size=10` → 200；`POST /api/cln/patients` → 200；`GET /api/cln/org/options` → 200，全程无 403。
- 页面「患者主索引」正常渲染（院区 2 · 科室 4 · 权限 240 项），新建建档成功：`建档成功：P20261221000001 权限验证患者`，列表出现 `P20261221000001 / 权限验证患者 / 男 · 35 岁 / 110***********6616 / 城镇职工医保 / 正常`。

**FINANCE_MANAGER（`caiwuzhuguan`）教育收费**

- 读：页面「收费项目」列表正常加载，显示 `FEE-QA-R4 复测学费-权限验证`；`GET /api/fin/education/fee-items` → 200。
- 写：页面不渲染「新建收费项目」按钮（count=0）；浏览器会话内 `POST /api/fin/education/fee-items` → **403** `FL100403 无权限访问该资源：fin:education:write`。

证据：`screenshots/R6-cln-tenantadmin-patient-list.png`、`R6-edu-finance-readonly.png`

### 11.6 新增缺陷

| 编号 | 级别 | 分类 | 描述 | 影响 |
| --- | --- | --- | --- | --- |
| DEF-05 | **P0 阻断** | 功能/数据契约 | 页面新建司机班次不写准驾车型（表单无字段、后端不回填司机主数据），派车时 `assertQualified` 必报 `司机准驾车型未登记，不能派车`（即使勾选越权放行也一样） | 页面无法完成派车，SCM 运单号不生成，第 1 项验收不成立 |
| DEF-06 | P2 | 主数据/交互 | TMS meta 网点 `city` 固定为 null，订单默认地址缺城市，直接提交报 `无法解析坐标` | 用户必须手填城市才能建单 |
| DEF-07 | P3 | 展示一致性 | 订单详情按 UTC 显示时间，页面默认按本地填写（默认 08:00 显示为 00:00） | 时间易误读 |

### 11.7 结论

**不可合入。**

- 第 2、3 项全部通过，DEF-02（POS 空退货弹窗）、时间格式 400、TENANT_ADMIN 403 均已闭环。
- 第 1 项在“派车”一步被 DEF-05 阻断：调度单号 `DSP20261221000001` 已生成，但派车失败、SCM 运单号未生成（`shipmentNo=null`），未满足“拿到运单号与调度单号”的验收条件。
- 建议修复：班次表单补充准驾车型/资格有效期（或在建班次时由 `scm_tms_driver` 回填），并回归“建班次 → 建单 → 提交 → 确认 → 派车 → 运单号回写”；顺手处理 DEF-06/07。
- 本轮未 commit、未 push。

---

## 12. 第五轮复测（补丁 0004-retest3-gap-close）

### 12.1 环境与操作

| 项 | 实际 |
| --- | --- |
| 基线 | 工作区 HEAD `f30a970`（等于 `e67e72a` + 0001/0002），其上已应用 0003；本轮顺序应用 `0004-retest3-gap-close.patch`，除 `P47-GAP-CLOSE-REPORT.md` 外全部落地（13 个文件） |
| 后端重建 | `mvn -o -B -q -DskipTests -pl domains/scm clean package`（首次增量 `package` 产物主类错误，clean 后产物为 `com.fenglin.cloud.scm.ScmApplication`，属构建缓存问题，非产品缺陷） |
| 前端重建 | `npm run build -w @fl/tms-app` 成功（632.19 kB） |
| 重启 | 全栈干净重启（8080/8081/8082/8090/8094/8104 + 5173/5174），H2 内存库回到种子态；重新安装 healthcare/education/logistics 三套件并给 `zhangsan` 授予 `TMS_DISPATCHER` |
| 账号 | `zhangsan`（派车员）、`platformadmin`（车辆/班次建档） |
| 方式 | 真实 Chrome（Playwright 驱动）+ `mock=0`，全程点击页面，无 mock、无 curl 代替 |

### 12.2 逐步结果

| 步骤 | 预期 | 实际 | 判定 |
| --- | --- | --- | --- |
| 打开发运单 | 网点、客户下拉有值 | 客户 3 条（丰麟回归客户/华东制造集团/星河零售连锁）；网点 2 条（上海中心仓/苏州工厂仓） | 通过 |
| 建单（仅用页面默认） | 提货/送达默认时间可用，地址城市已带出 | 默认提货 `2026-12-21T08:00`、送达 `T16:00`；提货 `上海·上海市青浦区物流大道 88 号`、送达 `苏州·苏州市工业园区制造路 9 号`（城市不再为空） | 通过 |
| 创建草稿 | 生成订单号 | `订单 TMS20261221000001 已创建为草稿`，详情时间显示 `08:00 / 16:00`（本地时间，非 00:00） | 通过 |
| 提交 | 状态进入待确认 | `已提交，等待确认` | 通过 |
| 确认并建计划 | 生成运输计划/运单 | `订单已确认，已关联 SCM-04 运输计划与运单`；计划 `TP-202612-0003` | 通过 |
| 新建司机班次 | 准驾车型自动带出 A2 | 司机下拉显示 `张建国 · 准驾 A2`；表单「准驾车型」自动填 `A2`、「驾驶证/资格有效期」`2029-12-31`；保存成功 | 通过 |
| 生成派车单 | 生成调度单号 | `派车单 DSP20261221000001 已生成`；窗口 `2026-12-21 08:00 → 18:00`，里程 `84.78 km`（网点坐标生效） | 通过 |
| 指派车辆与司机 | 状态 ASSIGNED，回写运单 | 选择 `沪A·R58646`、`drv_demo_001`、班次 `08:00` 后指派成功；详情状态 `已派车`，SCM 运单列 `SHP-202612-0003` | 通过 |
| 订单侧核对 | 显示 SCM 运单号、时间本地 08:00 | 列表 `SHP-202612-0003 / TP-202612-0003 / 已派车`，`提货 2026-12-21 08:00`；详情 `SCM 运单 SHP-202612-0003`、`要求提货 08:00`、`送达 16:00` | 通过 |
| 接口核对 | status=ASSIGNED、shipmentNo 有值 | `dispatch.status=ASSIGNED`、`windowStart=2026-12-21T00:00:00Z`（=本地 08:00）；`order.status=DISPATCHED`、`shipmentNo=SHP-202612-0003` | 通过 |

截图：`R7-tms-order-dialog-defaults.png`、`R7-tms-order-created.png`、`R7-tms-order-confirmed.png`、`R7-tms-shift-license-auto.png`、`R7-tms-shift-created.png`、`R7-tms-dispatch-dialog.png`、`R7-tms-assign-filled.png`、`R7-tms-assigned.png`、`R7-tms-dispatch-list-assigned.png`、`R7-tms-order-list-dispatched.png`、`R7-tms-order-detail-after.png`

### 12.3 遗留缺陷（非阻断）

| 编号 | 级别 | 描述 | 证据 |
| --- | --- | --- | --- |
| DEF-08 | P2 | 派车员 `TMS_DISPATCHER` 无 `scm:tms:shift:write`：页面「+ 新建班次」可点、保存必 403「无权限访问该资源：scm:tms:shift:write」，班次只能由管理员建 | 本轮首次尝试日志与 `R7-tms-shift-license-auto.png` 之后的 403 |
| DEF-09 | P3 | 指派弹窗「司机班次」下拉标签仍按 UTC 显示 `00:00-10:00`，与列表已按本地显示的 `08:00-18:00` 不一致 | `R7-tms-assign-filled.png` |
| DEF-10 | P2 | 派车成功后派车单详情「回写」列仍显示 `待同步`，订单详情「车辆 / 司机」显示 `待派车`（运单号与状态本身正确） | `R7-tms-assigned.png`、`R7-tms-order-detail-after.png` |

已闭环：DEF-05（准驾车型）、DEF-06（网点城市/坐标）、DEF-07（时间本地化）、上一轮 B 项的时间格式 400。

### 12.4 结论

**可合入。**

- 本轮验收的物流全链路全部走通：默认时间建单 → 提交 → 确认（计划 `TP-202612-0003`）→ 班次准驾车型自动带出 `A2` → 指派成功，派车单 `DSP20261221000001` 状态 `ASSIGNED`，页面与接口均显示 SCM 运单号 `SHP-202612-0003`，详情时间按本地显示 `08:00/16:00`。
- DEF-08/09/10 为体验与权限口径问题，不影响本轮验收路径与数据正确性，建议下一迭代处理；其中 DEF-08 会让“派车员自建班次”在页面上不可完成（需管理员代建）。
- 本轮未 commit、未 push，未改动产品代码（仅应用补丁与生成本报告/截图）。
