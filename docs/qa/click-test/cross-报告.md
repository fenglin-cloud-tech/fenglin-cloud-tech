# 跨端联动链路点击测试报告（用户端 5173 ↔ 管理端 5174）

- 被测版本：`fenglin-cloud-tech` main `82a0603`（工作区在其之上有修复改动，未提交、未 push）
- 执行时间：2026-12-20
- 环境：真实后端 14 个服务（网关 8080/8090 + 平台/业务域）全部 `actuator/health=UP`；真实前端 dist（工作台 5173、管理端 5174、微应用 5175–5187）
- 浏览器：本机 Chrome（CDP 127.0.0.1:9222），全部操作经真实页面点击；接口数据仅用页面内 `fetch`（同一登录态）做一致性核对，未用 curl 代替页面操作
- 账号：`platformadmin`、`tenantadmin`、`zhangsan`、`hradmin`、`caiwu`、`caiwuzhuguan`
- 清单：[cross-清单.md](file:///workspace/fenglin-cloud-tech-41zrtc2d/docs/qa/click-test/cross-%E6%B8%85%E5%8D%95.md)
- 截图目录：[screenshots](file:///workspace/fenglin-cloud-tech-41zrtc2d/docs/qa/click-test/screenshots)（110 张）

## 1. 统计

| 指标 | 数值 |
| --- | --- |
| 用例总数 | 50 |
| 通过（含修复/补齐后复测通过） | 47 |
| 其中：缺陷修复后通过 | 10 |
| 其中：功能补齐后通过 | 5 |
| 部分通过（含遗留缺口） | 1（X-F3） |
| 阻塞（环境能力） | 1（X-D2） |
| 后端未启动 | 1（X-F4） |
| 前端缺陷 | 10 |
| 后端缺陷 | 3 |
| 已补齐缺口 | 5 |
| 遗留后端缺口 | 3 |
| 外部依赖（明确标注） | 1 |

分模块：

| 模块 | 用例 | 通过 | 备注 |
| --- | --- | --- | --- |
| A 开通与入口 | 9 | 9 | A5/A6 修复后通过 |
| B 订阅席位套餐 | 8 | 8 | B1/B3 修复后通过 |
| C 卸载与入口消失 | 6 | 6 | C3/C5 修复、C6 补齐后通过 |
| D 角色与权限 | 5 | 4 | D2 阻塞，D3 补齐后通过 |
| E 审批流转 | 6 | 6 | E2 权限点补齐后通过 |
| F 组织主数据 | 4 | 2 | F3 回退路径通过（数据缺口），F4 服务未启动 |
| G 深链与死链 | 7 | 7 | G1/G2 修复、G4 补齐后通过 |
| H 两端一致性 | 5 | 5 | — |

## 2. 逐项结果

### A. 管理端开通租户 + 安装套件 → 用户端入口出现

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-A1 | 通过 | `A1-admin-dashboard.png` |
| X-A2 | 通过 | `A2-suite-catalog.png`，10 个行业套件含单元/角色/KPI 模板 |
| X-A3 | 通过 | `A3-provision-step1/2/4.png`，必选 24 单元不可取消 |
| X-A4 | 通过 | `R1-provision-units/confirm/result.png`，6 步全部“已完成”，最终 SUCCEEDED |
| X-A5 | **修复后通过** | 缺陷 FE-01；`A5-retest-activation-card.png`、`A5-activate-success.png`，激活链接 `http://localhost:5173/activate?token=…` 可打开并设置口令成功 |
| X-A6 | **修复后通过** | 缺陷 BE-01；`A6-tenant-select-name.png` 租户卡显示“QA跨端验证科技有限公司 / tnt_qa-cross-01”，工作台页头同中文名 |
| X-A7 | 通过 | `A7-app-center-new-tenant.png`：24 单元 → 28 入口，未安装单元隐藏 |
| X-A8 | 通过 | `A7-workbench-new-tenant.png`：专业服务行业套件、24 单元、3 个 KPI |
| X-A9 | 通过 | 管理端安装详情 units=24 / appIds=28 与用户端一致（见 H-2） |

### B. 订阅、席位与套餐变更 → 用户端权益同步

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-B1 | **修复后通过** | 缺陷 FE-02；`B1-billing-subscriptions-fixed.png`：套餐/版本/状态/席位/账期完整 |
| X-B2 | 通过 | `B2-seat-300.png`、`B2-seat-updated.png`，席位 200→260/300 提交成功 |
| X-B3 | **修复后通过** | 缺陷 BE-02；补齐 `FL_BILLING_EVENT_SUBSCRIBERS` 后席位/套餐/状态同步，`B3-user-billing-sync.png` |
| X-B4 | 通过 | `B4-upgraded.png` 套餐升 ULTIMATE 成功 |
| X-B5 | 通过 | `B5-user-plan-ultimate.png` 用户端套餐名称与入口同步 |
| X-B6 | 通过 | `B6-suspended.png`、`B6-user-suspended-home/billing.png` 暂停后用户端提示订阅异常、写操作受限 |
| X-B7 | 通过 | `B7-resumed-user.png` 恢复 ACTIVE |
| X-B8 | 通过 | `B8-seat-limit-error.png` 席位超限返回 FL120601 并给出文案 |

### C. 停用/卸载套件 → 用户端入口消失

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-C1 | 通过 | `C1-uninstall-confirm.png` 未勾选不可提交 |
| X-C2 | 通过 | `C2-uninstalled.png` 状态 UNINSTALLED |
| X-C3 | **修复后通过** | 缺陷 FE-03；`C3-app-center-uninstalled-fixed.png`：0 入口、隐藏 15 个并提示 |
| X-C4 | 通过 | `C4-home-after-uninstall.png` 行业区消失 |
| X-C5 | **修复后通过** | 缺陷 FE-04；`C5-deeplink-blocked-fixed.png` 深链被拦截回应用中心 |
| X-C6 | **补齐后通过** | 缺口 GAP-01 重新安装入口；`C6-reinstall-modal.png`、`C6-app-center-restored.png` 恢复 24 单元/26 入口 |

### D. 角色与权限变更 → 用户端按钮/页面可见性

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-D1 | 通过 | `D1-employee-tenant-select.png`、`D1-employee-home.png`，`/api/auth/me` 返回 roles/permissions 并持久化 |
| X-D2 | 阻塞 | 环境无 SYSTEM_ADMIN 种子账号（`platformadmin` 仅 PLATFORM_ADMIN，缺 `admin.user.write`），三员控制台入口不可达；记为**环境能力不足/后端缺口**，未强行改代码 |
| X-D3 | **补齐后通过** | 缺口 GAP-02；`D3-tenant-members-list.png`：管理端「租户成员与角色」列出 8 名成员及角色，可授权/回收 |
| X-D4 | **修复后通过** | 缺陷 FE-06；`D4-employee-billing-blocked.png`：员工不显示“订阅与用量”，直达 `/workbench/billing` 被路由拦截回工作台 |
| X-D5 | **修复后通过** | 缺陷 FE-07 + GAP-02；同一账号 EMPLOYEE→FINANCE_MANAGER：`D5-before-todo-detail.png`（无审批按钮+提示）→`D5-after-todo-detail.png`（通过/驳回出现）、`D5-before-expense.png`（提交报销可见）→`D5-after-expense.png`（提交按钮消失）、`D5-old-token-invalid.png`（旧令牌失效） |

### E. 跨角色审批流转

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-E1 | 通过 | `E1-expense-filled.png`、`E1-expense-submitted.png`：单号 EXP202612203331、886.50、审批中 |
| X-E2 | **补齐权限点后通过** | 缺口 GAP-04；`E2-todo-detail.png` 审批人待办出现（¥886.50、申请人张三、审批人租户管理员） |
| X-E3 | 通过 | `E3-todo-approved.png`；回写见 `E4-expense-writeback.png`（EXP202612203331 已通过） |
| X-E4 | 通过 | `E4-reject-reason.png`、`E4-todo-rejected.png`、`E4-expense-writeback.png`（EXP202612010001 已驳回） |
| X-E5 | 通过 | `E5-messages.png`：审批提醒含“已通过/已驳回 + 意见”，未读数变化 |
| X-E6 | 通过 | 待处理 2→1，工作台待办徽标同步 |

### F. 组织与主数据变更两端一致

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-F1 | 通过（含遗留缺口） | `F1-dept-filled.png`、`F1-dept-created.png`：质量保障部保存成功，部门数 4→5，树中出现该部门。**遗留缺口 GAP-L1**：`CreateDepartmentRequest` 无 `plannedCount/leader/location` 字段，弹窗里的核定编制/负责人/地点未落库 |
| X-F2 | **修复后通过** | 缺陷 BE-03；`F2-employee-org-consistency.png`（修复前员工端 0 部门）→ `F2-employee-org-after-fix.png`（员工端显示 集团总部/研发中心 祖先链，在职 4、编制 8），与 HR 端一致。**遗留缺口 GAP-L2**：员工通讯录数据范围仅本人，列表为空，范围策略待产品定义 |
| X-F3 | 部分通过 | 审批人取组织上级：直属上级“李雷”存在于 HCM，但无 IAM 账号 → 按设计回退“租户管理员”，待办归属正确。**数据缺口 GAP-L3**（上级未绑定平台账号） |
| X-F4 | 后端未启动 | `scm`/`crm` 服务未在本环境启动，供应商/客户主数据两端核对无法执行；未伪造结论 |

### G. 深链直达、返回、条件跳转与死链

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-G1 | **修复后通过** | 缺陷 FE-08；`G1-deeplink-login.png`（`/login?redirect=/workbench/apps`）、`G1-deeplink-return.png`（登录+选租户后回到 `/workbench/apps`） |
| X-G2 | **修复后通过** | 缺陷 FE-09；`G2-no-tenant-deeplink.png`（跳租户选择）→ `G2-tenant-chosen-target.png`（选租户后直达 `/apps/hcm?tab=attendance`） |
| X-G3 | 通过 | `G3-hcm-attendance.png`、`G3-fin-ap.png`：tab 深链装载对应模块；财务页对无 `fin:read` 的账号给出无权限提示 |
| X-G4 | **补齐后通过** | 缺口 GAP-05；`G4-unknown-app.png`、`G4-unknown-workbench.png` 均渲染 404 页并提供返回入口 |
| X-G5 | 通过 | `G5-back-workbench.png` 微应用“返回工作台”正确且登录态保持 |
| X-G6 | 通过 | `G6-uninstalled-deeplink.png`：`/apps/mom`（MOM 单元未安装）被拦截并提示 |
| X-G7 | 通过 | `G7-admin-deeplink.png`（`/tenant-suites?tenant=tnt_demo` 选中 tnt_demo）、`G7-admin-billing-deeplink.png` |

### H. 两端数据一致性

| ID | 结果 | 证据与说明 |
| --- | --- | --- |
| X-H1 | 通过 | 管理端租户/订阅：`tnt_demo` PRO / 5000 席位 / ACTIVE；用户端 entitlements：PRO / 5000 / ACTIVE；`H-billing-demo.png`、`H-user-consistency.png` |
| X-H2 | 通过 | 管理端安装实例 `professional-services` INSTALLED、units 24；用户端 entitlements version=1、units 24（同一集合） |
| X-H3 | 通过 | 订阅状态 ACTIVE 与用户端 subscriptionStatus ACTIVE 一致；`tnt_qa-cross-01` 为 PRO/300/TRIAL 两端一致 |
| X-H4 | 通过 | 登录返回 permissions 与页面可操作项一致（D5 前后对比：`workbench:todo:approve` 决定审批按钮、`expense.report.submit` 决定提交按钮、`billing:read` 决定订阅入口） |
| X-H5 | 通过 | 应用中心页面“已订阅 30 / 隐藏 17”，接口返回 subscribed=46：46−17=29，另有 1 个前端接管提升入口（固定资产）→ 30，差异可完全解释；`H-apps-consistency.png` |

## 3. 缺陷与修复

### 3.1 前端缺陷（10）

| ID | 用例 | 根因 | 修改文件 | 复测 |
| --- | --- | --- | --- | --- |
| FE-01 | X-A5 | 开通结果页无管理员激活链接与 `/activate` 路由，`/activate` 深链空白；后端状态 SUCCEEDED 与页面判断 ACTIVE 不一致 | `web/admin/src/views/SuiteProvisioningView.vue`；新增 `web/workbench/src/views/ActivateView.vue`、`web/workbench/src/router.js`、`api.js` | `A5-retest-activation-card.png`、`A5-activate-success.png` |
| FE-02 | X-B1 | 订阅页读 `planDetail.versions`，接口返回单版本 `version` → 渲染异常空白 | `web/admin/src/views/BillingSubscriptionsView.vue`、`BillingPlansView.vue` | `B1-billing-subscriptions-fixed.png` |
| FE-03 | X-C3 | 卸载后 units 为空数组仍按原清单渲染；空数组与“快照不可用”未区分 | `web/workbench/src/suite/derive.js`、`views/AppCenterView.vue` | `C3-app-center-uninstalled-fixed.png` |
| FE-04 | X-C5 | 深链未受权益约束，可装载已卸载单元的可操作页面 | `web/workbench/src/router.js`、`suite/derive.js` | `C5-deeplink-blocked-fixed.png` |
| FE-05 | X-C6 | 租户套件页只有升级/卸载，无重装入口 | `web/admin/src/views/TenantSuitesView.vue` | `C6-reinstall-modal.png` |
| FE-06 | X-D4 | 侧边导航与工作台快捷入口未按 `billing:read` 过滤，员工可点进订阅页后接口 403 | `web/workbench/src/components/AppShell.vue`、`views/WorkbenchView.vue`、`router.js` | `D4-employee-billing-blocked.png` |
| FE-07 | X-D5 | 待办抽屉“通过/驳回”无权限也渲染，点击才 403 | `web/workbench/src/components/TodoDrawer.vue` | `D5-before-todo-detail.png` / `D5-after-todo-detail.png` |
| FE-08 | X-G1 | 未登录深链跳登录时丢失目标地址，登录后一律进工作台 | `web/workbench/src/router.js`、`views/LoginView.vue` | `G1-deeplink-return.png` |
| FE-09 | X-G2 | 已登录未选租户时跳租户页，选租户后丢失目标（带 tab 深链尤其明显） | `web/workbench/src/router.js`、`views/TenantSelectView.vue` | `G2-tenant-chosen-target.png` |
| FE-10 | X-C4/C5 复核 | 应用中心“隐藏 N 个”未区分“全部卸载”与“部分隐藏”，文案误导 | `web/workbench/src/views/AppCenterView.vue` | `C3-app-center-uninstalled-fixed.png` |

### 3.2 后端缺陷（3）

| ID | 用例 | 根因 | 修改文件 | 测试 | 复测 |
| --- | --- | --- | --- | --- | --- |
| BE-01 | X-A6 | 开通链路只把 `tenantId/tenantCode` 传给 IAM，`tenant_membership.tenant_name` 回落为租户编码，导致登录/切租户显示 `tnt_qa-cross-01` | `platform/tenant/.../TenantProvisioningService.java`、`TenantAdminAccountClient.java`、`HttpTenantAdminAccountClient.java`、`TenantAdminAccountService.java`；`platform/iam/.../IamAccountDtos.java`、`IamAccountService.java`；测试桩 `TenantAdminAccountTest`、`P6ProvisioningSmokeTest`、`TenantProvisioningTest` | `mvn -B -pl platform/iam,platform/tenant -o test` → IAM 57 / tenant 33 全绿 | `A6-tenant-select-name.png`：显示“QA跨端验证科技有限公司” |
| BE-02 | X-B3 | 计费服务事件出口未配置订阅方，订阅/席位/套餐变更事件落库但未投递租户中台，用户端权益永不刷新 | `platform/billing/src/main/resources/application.yml`（`subscribers: ${FL_BILLING_EVENT_SUBSCRIBERS:}`）、`scripts/start-local.sh`（启动时导出/清理）、`.env.example` | 重启 billing 后 `FL_BILLING_EVENT_SUBSCRIBERS=http://localhost:8082/internal/events`，席位/套餐变更落 `tenant_entitlement` 新版本 | `B3-user-billing-sync.png`、`B5-user-plan-ultimate.png` |
| BE-03 | X-F2 | HCM 数据范围解析：员工（SELF）`canAccessDepartment` 恒 false，组织树接口返回 0 个部门，员工端组织架构空白 | `domains/hcm/.../HcmScope.java`（SELF 放行本人部门祖先链）、`HcmScopeResolver.java`（传入本人部门 path） | `mvn -B -pl domains/hcm package` → 73 tests 全绿 | `F2-employee-org-after-fix.png`：员工端 2 个部门、在职 4/编制 8 |

服务重启与健康检查：`iam 8081`、`tenant 8082`、`billing 8100`、`workbench 8086`、`hcm 8187` 重启后 `GET /actuator/health` 全部 `{"status":"UP"}`；工作台/管理端重新 `npm run build`。

### 3.3 已补齐缺口（5）

| ID | 范围 | 补齐内容（契约 → 后端 → 前端 → 测试 → 复测） | 证据 |
| --- | --- | --- | --- |
| GAP-01 | 重装套件 | 复用既有 `POST /api/admin/tenants/{tenantId}/suite-installations`；新增重装确认弹窗与提示 | `C6-reinstall-modal.png` |
| GAP-02 | 租户成员与角色 | 新增 `GET/POST /api/admin/console/tenants/{tenantId}/members[/{userId}/roles]`（权限点 `admin.tenant.read/write`，拒绝平台角色与 `admin.*` 权限，角色变更自增 `token_version` 使旧令牌失效），新增管理端页面/路由/导航 `TenantMembersView.vue` `/tenants/members` | `D3-tenant-members-list.png`、`D5-role-*.png` |
| GAP-03 | 已有租户安装套件 | 租户套件页新增“安装套件”弹窗，调用既有安装接口写权益快照；tnt_demo 安装 professional-services 后 units=24、版本 1 | `E0-install-dialog.png`、`E0-install-result.png` |
| GAP-04 | 审批人权限点契约 | 迁移 `V128__approval_permissions.sql` 给 `FINANCE_MANAGER`/`HR_MANAGER` 补 `workbench:todo:approve`（原先审批角色只有 `workbench:read`，看到待办却无法处理） | `E2-todo-detail.png`、`E3-todo-approved.png` |
| GAP-05 | 死链兜底 | 新增 `NotFoundView.vue` + `/:pathMatch(.*)*` 路由，提供返回工作台/应用中心入口 | `G4-unknown-app.png`、`G4-unknown-workbench.png` |

补齐部分的模块测试：

```
mvn -B -q -pl platform/iam -o -Dtest=TenantMemberAdminControllerTest test
→ Tests run: 6, Failures: 0, Errors: 0
mvn -B -pl platform/iam,platform/tenant -o test
→ IAM 57 / tenant 33，BUILD SUCCESS
```

### 3.4 遗留后端缺口（未强行改代码，需产品/契约确认）

| ID | 说明 |
| --- | --- |
| GAP-L1 | `CreateDepartmentRequest` 无 `plannedCount/leader/location` 字段，HCM 小程序提交的核定编制/负责人/地点被后端丢弃（`hcm_headcount` 以岗位为粒度，部门级编制缺契约） |
| GAP-L2 | 员工通讯录数据范围仅本人（`HcmScope.canView` SELF），列表为空；是否需要“同部门可见”属数据范围策略，需产品定义后补契约 |
| GAP-L3 | 组织审批链依赖直属上级具备 IAM 账号；演示数据中“李雷”无平台账号，审批人按设计回退租户管理员。属数据/主数据绑定缺口 |

### 3.5 外部依赖 / 后端未启动

| 项 | 标注 |
| --- | --- |
| 供应链（scm）、客户（crm）域服务 | **后端未启动**：X-F4 未执行，未用 mock 结果替代 |
| 审批结果邮件/短信等外部通道 | **外部依赖**：当前仅站内消息中心，真实外发需配置连接器适配器，未声明为已完成 |

## 4. 交付物

- 报告（本文件）：[cross-报告.md](file:///workspace/fenglin-cloud-tech-41zrtc2d/docs/qa/click-test/cross-%E6%8A%A5%E5%91%8A.md)
- 清单：[cross-清单.md](file:///workspace/fenglin-cloud-tech-41zrtc2d/docs/qa/click-test/cross-%E6%B8%85%E5%8D%95.md)
- 截图：`docs/qa/click-test/screenshots/`（110 张）
- 补丁（未提交、未 push）：
  - 前端缺陷修复：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/cross/patches/frontend-fixes.patch`
  - 前端缺口补齐：`.../click-test/cross/patches/frontend-gaps.patch`
  - 后端缺陷修复：`.../click-test/cross/backend-fixes/backend-fixes.patch`
  - 缺口补齐（IAM 契约/迁移/测试）：`.../click-test/cross/implemented-gaps/implemented-gaps.patch`

## 5. 结论

- 跨端主链路（开通→安装→入口→权益→卸载→拦截→重装）在真实前后端、真实浏览器点击下全部打通，管理端配置与用户端展示、接口数据三方一致。
- 角色与权限链路在本轮补齐「租户成员与角色」控制台后具备可操作验收路径；权限变更对用户端菜单/按钮可见性、旧令牌失效均已复测通过。
- 审批链路（提交→待办→通过/驳回→回写→消息→统计）完整闭环，回写同时更新费用单据状态与消息中心。
- 遗留项集中在组织主数据契约（部门编制字段、通讯录数据范围）、三员控制台种子账号以及未启动的供应链/客户域服务，已在报告中逐条标注为「后端缺口 / 后端未启动 / 外部依赖」，未伪报完成。
