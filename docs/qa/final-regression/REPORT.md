# 丰麟云枢 · 最终真实浏览器回归报告（main e67e72a）

- 被测版本：`e67e72a`（feat(qa): 三条链路浏览器测试修复与缺口补齐），仓库 fenglin-cloud-tech
- 回归分支（本地）：`qa/final-regression-fixes`，修复提交 `ac5de03`
- 执行方式：真实 Chrome（157.0.7151.55）+ Playwright 1.66，全部结论来自页面点击/页面内真实请求；未使用 curl 代替页面操作，未启用任何 mock（URL 统一带 `?<app>Mock=0`）
- 执行时间：2026-12-21（Asia/Shanghai）
- 第二轮 gap-close 补丁定向复测结果见 **第八节**（2026-12-21，补丁应用/前后对比/合入建议）。
- 用例总数：52；**通过 44**，失败 2，阻塞 6

## 一、结论

1. 前几轮修复在合并后整体成立：A 链路 21 条、B 链路 12 条核心用例通过，C 链路租户开通、激活、角色与旧令牌、报销审批回流、订阅暂停/恢复、套件安装/卸载/重装全部通过。
2. 本轮新发现并**当场修复** 2 个前端阻断缺陷（均已复测通过，见第四节）：
   - POS 订单列表进入退货未加载订单明细，可退行为空 → 无法退货；
   - 租户激活页调用不存在的 `api.activate`，页内报 `activate is not a function` → 激活链接不可用。
3. 仍有 4 类**真实态（非 mock）缺口**阻断部分垂直链路，建议合并前处理：
   - 教育：表单主数据（校区/院系/专业/年级）仅在 mock 分支加载，真实态无 `/api/edu/meta/options`，学籍/班级/招生计划无法提交；
   - 物流：新建运单/车辆建档依赖的网点、客户主数据为空，`/api/scm/tms/meta`、`/api/scm/tms/drivers` 返回 404；
   - 统一搜索：员工令牌 403 已修复（现返回 200），但索引无垂直对象数据（患者/运单 0 命中，平台管理员同样 0 命中）；
   - 权限目录：TMS_DISPATCHER/FLEET_MANAGER 缺少 `scm:tms:order:read` 等读权限，订单接口 403。
4. 结论口径：构建通过、mock 数据、接口 200 均不单独记为通过；失败/阻塞项均附页面实际提示与截图。

## 二、环境与前置

| 项 | 值 |
| --- | --- |
| 后端 | 全部 Spring Boot 业务服务 + H2（双网关 8080/8090），`scripts/start-local.sh --no-build --keep-alive`（setsid 常驻） |
| 端口 | 用户端 5173 → 网关 8080；管理端 5174 → 网关 8090；HCM 18087、FIN 18088（8087/8088 被 browser-ctrl 占用） |
| JDK/Maven | JDK 21（workspace 内 `/home/trae/.toolchain/jdk-21.0.13.1+2`）、Maven 3.9.9 离线仓库 |
| 环境变量 | `FL_KMS_KEY_FILE="" FL_HCM_PORT=18087 FL_FIN_PORT=18088` |
| 浏览器 | /opt/google/chrome/chrome（Playwright `executablePath`，headless，1440×900/1500×1000） |
| 演示租户 | `tnt_demo`（丰麟云创示范集团），经管理端安装 healthcare / logistics / retail-chain / education 四个行业套件 |
| 测试账号 | platformadmin、tenantadmin、zhangsan（补齐行业角色）、qa_sysadmin/qa_secadmin/qa_auditor（本地 H2 测试夹具，仅用于三员控制台） |

环境前置修复（非产品缺陷，已随修复分支提交）：`scripts/serve-spa.mjs` 的 MICRO_APPS 缺少 cln/edu/tms/pos，且行业微应用目录为 `web/<app>/dist`（无 `-app` 后缀），补齐后四类行业应用可通过 `/micro/<app>/<app>-app.js` 装载。

## 三、逐条用例

### A. 用户端（24 条）

| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| A-01 | 登录统一工作台并选择租户 | 打开 5173/login → 输入账号/口令 → 点击登录 → 选择“丰麟云创示范集团”进入 | 登录成功进入租户选择页，进入后工作台显示租户名与角色，无空白页 | 进入工作台，显示“丰麟云创示范集团 / 租户管理员” | **PASS** | [a1-A-01-workbench.png](screenshots/a1-A-01-workbench.png) |
| A-02 | 切换租户入口可返回租户选择并再次进入 | 工作台点击“切换租户” → 租户卡片点击“进入租户” | 回到租户选择页并可再次进入，不丢登录态、不白屏 | 切换租户往返正常，重新进入工作台 | **PASS** | [a1-A-02-tenant-select.png](screenshots/a1-A-02-tenant-select.png) |
| A-03 | 工作台应用中心按已安装单元渲染，客户/供应链入口可见 | 进入 /workbench/apps → 检查已订阅应用区 → 查找客户域与供应链入口 | 显示“已订阅应用”与已安装单元数量；客户域（CRM）与供应链（SCM）入口可见 | 应用中心正常；客户域入口与供应链入口均可见（已安装 55 个业务单元） | **PASS** | [a1-A-03-apps.png](screenshots/a1-A-03-apps.png) |
| A-04 | 报销单列表“类型”列显示中文 | 进入 /apps/expense → 读取报销单列表类型列 | 类型列显示 差旅/餐饮/设备/会议 等中文，不出现 TRAVEL/MEAL 等枚举值 | 类型列中文正常：餐饮/设备/差旅（共 4 行） | **PASS** | [a1-A-04-expense-list.png](screenshots/a1-A-04-expense-list.png) |
| A-05 | 财务应收页签首屏 1 秒内可读且 KPI 正常 | 计时进入 /apps/fin?tab=ar → 统计 KPI 首次可见耗时 → 读取 KPI 数值 | 首屏 KPI 在 1 秒内可见；应收余额/逾期/开票等 KPI 有数值且不为 0 或异常 | KPI 首屏可见 179ms，页内含 107 个数值型 KPI | **PASS** | [a1-A-05-fin-ar.png](screenshots/a1-A-05-fin-ar.png) |
| A-06 | HCM 深链 ?tab=roster 首屏有员工数据 | 直达 /apps/hcm?tab=roster&hcmMock=0 → 等待花名册表格渲染 | 员工花名册页签激活，表格出现员工行（姓名/部门/状态等） | 花名册首屏 10 行，表头 员工/部门/岗位/状态/入职日期/操作 | **PASS** | [a1-A-06-hcm-roster.png](screenshots/a1-A-06-hcm-roster.png) |
| A-07 | 医疗：患者建档（含隐私授权） | 进入 /apps/cln?tab=patient → 点击新建建档 → 填写姓名/出生日期并勾选隐私授权 → 保存建档 | 建档成功提示，患者出现在主索引并生成患者号 | 建档成功，患者 回归患者621466（P20261221000010） | **PASS** | [a2-A-07-patient-created.png](screenshots/a2-A-07-patient-created.png) |
| A-08 | 医疗：生成并发布号源 | 切换“号源与挂号/号源看板” → 批量生成号源 → 发布号源 | 号源生成并发布，号源卡片显示已发布与余量（同医生同时段已存在时复用既有号源） | 同医生同时段号源已存在，复用既有已发布号源（2026-12-21） | **PASS** | [a2-A-08-slot-published.png](screenshots/a2-A-08-slot-published.png) |
| A-09 | 医疗：为患者挂号并生成收费单 | 号源卡片点击“去挂号” → 检索并选中患者 → 确认挂号 | 挂号成功，生成挂号单号与收费单，收费状态未支付 | 挂号成功 REG20261221000005，收费单 chg_4f421e2f256c4ca4，状态未支付 | **PASS** | [a2-A-09-registration-receipt.png](screenshots/a2-A-09-registration-receipt.png) |
| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| A-10 | 医疗：收费台完成挂号费收款 | 凭条点击“去收费” → 收费试算 → 现金足额收款 | 收费状态变为已收费，金额与应收一致 | 挂号费收款成功，收费状态已收费 | **PASS** | [a2-A-10-charge-paid.png](screenshots/a2-A-10-charge-paid.png) |
| A-11 | 医疗：挂号记录回查并签到 | 回到“号源与挂号” → 挂号记录按单号查询并查看 → 点击签到 | 签到成功，生成就诊号与排队号 | 签到成功，就诊号 VIS20261221000002，排队号 A006 | **PASS** | [a2-A-11-checked-in.png](screenshots/a2-A-11-checked-in.png) |
| A-12 | 医疗：叫号并接诊 | 进入“就诊与叫号” → 选择科室加载队列 → 叫号 → 接诊 | 叫号成功，接诊后生成就诊单 | 叫号与接诊成功（VIS20261221000002） | **PASS** | [a2-A-12-visit-started.png](screenshots/a2-A-12-visit-started.png) |
| A-13 | 医疗：病历书写并签名 | 进入“医嘱与病历” → 选择就诊 → 填写主诉/现病史与诊断 → 保存草稿 → 病历签名 | 草稿保存成功，签名后病历为已签名只读状态 | 病历保存并签名成功，页面显示已签名 | **PASS** | [a2-A-13-emr-signed.png](screenshots/a2-A-13-emr-signed.png) |
| A-14 | POS：新建促销并发布 | 进入 /apps/pos?tab=promo → 点击新建促销 → 填写活动名称/满减门槛/立减/生效时间 → 保存草稿 → 点击发布 | 促销保存为草稿，发布后状态为已发布/已生效 | 促销「回归满减222416」已保存并发布 | **PASS** | [a3-A-14-promo-published.png](screenshots/a3-A-14-promo-published.png) |
| A-15 | POS：收银台组合支付（现金+微信） | 进入收银工作台 → 开班 → 扫码加入商品 → 收款并选择组合支付 → 填写两种支付方式金额并确认收款 | 支付合计等于应收，收款成功生成已支付订单 | 组合支付成功（现金 8.55 + 微信 8.55，应收 17.1），订单 POS-2026-0007 | **PASS** | [a3-A-15-checkout-done.png](screenshots/a3-A-15-checkout-done.png) |
| A-16 | POS：按订单退货 | 进入订单与退货 → 检索刚支付订单 → 点击退货并填写退货数量/原因 → 提交退货 | 退货受理成功，退款金额与订单状态更新 | 退货提交成功，页面显示退款与订单状态更新 | **PASS** | [a3-A-16-refund-done.png](screenshots/a3-A-16-refund-done.png) |
| A-17 | 教育：新建学籍主数据 | 进入 /apps/edu?tab=student-roster → 点击新建学籍 → 填写姓名/出生日期/证件号/手机号及校区院系专业 → 提交建档 | 建档成功，花名册出现该学生与学号 | 真实模式下学籍表单“校区/院系/专业/年级”下拉均为空（前端仅在 mock 分支加载 meta，无 /api/edu/meta/options 接口），提交被拦截“请填写 campusId, departmentId, majorCode” | **BLOCKED** | [a4-A-17-meta-empty.png](screenshots/a4-A-17-meta-empty.png) |
| A-18 | 教育：新建班级主数据 | 进入 /apps/edu?tab=academic-classes → 点击新建班级 → 填写班级编号/名称并选择校区 → 创建班级 | 班级创建成功并出现在班级列表 | 同 GAP-EDU-01：校区主数据为空，班级无法创建 | **BLOCKED** | — |
| A-19 | 教育：新建招生计划并发布 | 进入 /apps/edu?tab=admission-plans → 点击新建计划 → 填写学年/批次/校区/院系/专业/计划数/收费项目/报名时间 → 保存 → 列表点击发布 | 计划保存为草稿，发布后状态为已发布 | 同 GAP-EDU-01：校区/院系/专业主数据为空，招生计划无法创建 | **BLOCKED** | — |
| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| A-20 | TMS：车辆主数据建档 | 进入 /apps/tms?tab=fleet → 点击车辆建档 → 填写车牌/车型/载重 → 保存车辆 | 车辆建档成功并出现在车辆列表 | 车辆主数据依赖“所属网点”，真实态网点目录为空（0 网点），保存被拦截“请填写车牌号与所属网点” | **BLOCKED** | [a5-A-20-tms-vehicle-blocked.png](screenshots/a5-A-20-tms-vehicle-blocked.png) |
| A-21 | TMS：新建运输订单并确认建运单 | 进入运输订单 → 新建运输订单并填写收发地址/货物明细 → 创建草稿订单 → 提交 → 选择承运商与线路确认订单并建运单 | 订单草稿创建成功，提交并确认后生成运单号，状态为已确认/待调度 | 真实模式下新建运单弹窗“接单网点/客户/发货网点/收货网点”下拉为空（前端依赖的 /api/scm/tms/meta、/api/scm/tms/drivers 返回 404），提交被拦截“请选择接单网点与客户” | **BLOCKED** | [a5-A-21-meta-empty.png](screenshots/a5-A-21-meta-empty.png) |
| A-22 | TMS：调度池生成派车单并指派车辆 | 进入调度池 → 勾选已确认订单 → 生成派车单（选择车辆/司机） → 查看派车单 | 派车单生成成功，状态为待出车/已派车，车辆与司机回写 | GAP-TMS-01：运单无法创建，派车链路缺少已确认订单 | **BLOCKED** | — |
| A-23 | 统一搜索：员工令牌经网关不再 403 且命中运单号 | 员工 zhangsan 登录 → 进入全局搜索并输入运单/订单号 → 读取命中结果 | 搜索返回 200，命中该运单号（scm.waybill 或 TMS 单据），不出现 403/无权限 | 员工令牌搜索返回 200（403 已修复），但命中 0 条：运单对象未进入搜索索引（无真实运单，索引亦无回填），缺陷 DEF-SEARCH-01 | **FAIL** | [a6-A-23-search-waybill.png](screenshots/a6-A-23-search-waybill.png) |
| A-24 | 统一搜索：命中垂直对象（医疗患者） | 在全局搜索输入刚建档患者关键字 → 读取结果分组与类型 | 命中 cln.patient 垂直对象，结果展示患者姓名/患者号 | 搜索返回 200，但患者垂直对象命中 0 条（索引无回填/消费链路未生效），缺陷 DEF-SEARCH-01 | **FAIL** | [a6-A-24-search-patient.png](screenshots/a6-A-24-search-patient.png) |
| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| A-S1 | 抽查：错误口令登录提示 | 登录页输入错误口令 → 点击登录 | 停留在登录页并显示错误提示，不出现白屏 | 错误口令被拒绝并给出提示 | **PASS** | — |
| A-S2 | 抽查：待办中心与消息中心可打开 | 进入 /workbench/todos → 进入 /workbench/messages | 两个页面均渲染列表或空状态，无错误提示 | 待办中心与消息中心均可打开 | **PASS** | [a1-A-S2-messages.png](screenshots/a1-A-S2-messages.png) |
| A-S3 | 抽查：未知前端路由显示 404 兜底 | 访问 /not-exist-page | 显示 404 页面与返回入口，不白屏 | 未知路由显示 404 兜底页 | **PASS** | [a1-A-S3-notfound.png](screenshots/a1-A-S3-notfound.png) |
| A-S4 | 抽查：订阅与用量页可打开 | 进入 /workbench/billing | 显示订阅与用量信息或明确的无权限提示，不白屏 | 订阅与用量页可读 | **PASS** | [a1-A-S4-billing-self.png](screenshots/a1-A-S4-billing-self.png) |
| A-S5 | 抽查：工作台摘要（待办/消息/应用数）加载 | 进入 /workbench → 读取摘要卡片 | 摘要卡片显示待办、消息、已订阅应用数量，不长期停留在加载中 | 工作台摘要正常加载 | **PASS** | [a1-A-S5-workbench-summary.png](screenshots/a1-A-S5-workbench-summary.png) |

### B. 管理端（12 条）

| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| B-01 | 计费套餐详情与版本卡有数据、不白屏 | 管理端登录 platformadmin → 进入 /billing/plans → 读取套餐与版本卡片 | 套餐目录 4 个套餐；详情展示版本号、周期/价格/席位/计量项，不白屏 | 套餐目录与版本卡片正常（版本 版本 v1） | **PASS** | [b1-B-01-plans.png](screenshots/b1-B-01-plans.png) |
| B-02 | 订阅页与订阅详情不白屏 | 进入 /billing/subscriptions → 读取订阅概览与单元 | 订阅列表与详情展示订阅 ID、套餐、席位、单元清单 | 订阅列表与详情正常（含套餐、席位与单元清单） | **PASS** | [b1-B-02-subscriptions.png](screenshots/b1-B-02-subscriptions.png) |
| B-03 | 平台账号列表每个账号一行 | qa_sysadmin（SYSTEM_ADMIN）登录 → 进入 /console/users → 统计账号行 | 账号列表按账号维度去重，每账号一行（platformadmin 跨两租户只出现一次） | 共 4 个账号，每账号一行：platformadmin/qa_auditor/qa_secadmin/qa_sysadmin | **PASS** | [b1-B-03-users.png](screenshots/b1-B-03-users.png) |
| B-04 | 安全策略输入 abc 被拒并提示 | qa_secadmin（SECURITY_ADMIN）登录 → 进入 /console/security → 口令最小长度填 abc 并保存 | 保存被拒绝，页面提示策略值需为整数/范围，策略值不被写入 | 非法值 abc 被拒绝：策略 password.min.length 的口令最小长度需为整数：abc（原值 12） | **PASS** | [b1-B-04-security-abc.png](screenshots/b1-B-04-security-abc.png) |
| B-05 | 连接器实例列表不 500，且能新建实例 | 进入 /ecosystem/connectors → 切换“实例与认证” → 新建实例并创建 | 实例列表正常返回（无 500/加载失败）；新建实例成功出现在列表 | 实例列表正常，新建实例 QA实例39423 成功 | **PASS** | [b1-B-05-connector-created.png](screenshots/b1-B-05-connector-created.png) |
| B-06 | 套件工厂与审计页面可达 | 进入 /ecosystem/suite-factory → qa_auditor 登录并进入 /console/audit | 套件工厂展示制品/评审/市场区块；审计页展示审计检索结果 | 套件工厂与审计页面可达，审计检索有数据 | **PASS** | [b1-B-06-audit.png](screenshots/b1-B-06-audit.png) |
| B-07 | 未知 API 路径返回 404（登录态真实请求） | qa_sysadmin 登录管理端 → 在页面内以当前令牌请求 /api/admin/not-exist-qa | 返回 HTTP 404（非 500/401），响应为统一错误结构 | 未知 API 返回 404：{"code":"FL100404","message":"接口不存在：api/admin/not-exist-qa","requestId":"9010eb98-458d-46be-8003-950 | **PASS** | — |
| B-S1 | 抽查：套件目录可打开且详情有单元 | platformadmin 进入 /suites | 套件目录与选中套件详情（单元覆盖率）渲染 | 套件目录与详情正常 | **PASS** | [b1-B-S1-suite-catalog.png](screenshots/b1-B-S1-suite-catalog.png) |
| B-S2 | 抽查：用量与配额页正常 | 进入 /billing/usage | 展示用量/配额数据或明确空状态 | 用量与配额页正常 | **PASS** | [b1-B-S2-billing-usage.png](screenshots/b1-B-S2-billing-usage.png) |
| B-S3 | 抽查：账单与发票页正常 | 进入 /billing/bills 与 /billing/invoices | 两页均渲染列表或空状态，无 500 | 账单与发票页正常 | **PASS** | [b1-B-S3-billing-invoices.png](screenshots/b1-B-S3-billing-invoices.png) |
| B-S4 | 抽查：租户成员与角色页可读取成员 | 进入 /tenants/members | demo 租户成员列表渲染（含 zhangsan） | 租户成员列表正常 | **PASS** | [b1-B-S4-tenant-members.png](screenshots/b1-B-S4-tenant-members.png) |
| B-S5 | 抽查：租户开通向导首步可加载套件 | 进入 /tenants/provision | 向导首步列出可选套件 | 开通向导首步正常 | **PASS** | [b1-B-S5-provision-step1.png](screenshots/b1-B-S5-provision-step1.png) |

### C. 两端联动（11 条）

| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| C-01 | 租户开通向导全流程并可激活登录 | platformadmin 进入 /tenants/provision → 选套件→选单元→预置数据→企业信息→提交 → 轮询开通进度 → 复制激活链接并设置口令 → 用新租户管理员登录工作台 | 开通成功（步骤全部成功、租户管理员已创建），激活链接可用，新管理员可登录并看到该租户 | 开通成功，租户 qa80375，管理员 qa_admin_80375，进度表 6 行，已返回激活链接 | **PASS** | [c1-C-01-result.png](screenshots/c1-C-01-result.png) |
| C-02 | 激活链接设置口令并以新租户管理员登录 | 打开激活链接 → 设置新口令 → 登录工作台并选择新租户 | 激活成功，新管理员可登录并进入“QA 回归租户” | 激活成功，qa_admin_80375 可登录并进入新租户工作台 | **PASS** | [c1-C-02-workbench.png](screenshots/c1-C-02-workbench.png) |
| C-03 | 改角色后按钮可见性与旧令牌失效 | zhangsan 打开患者主索引（有建档按钮） → 管理员将 zhangsan 角色改为仅 EMPLOYEE → 旧页面刷新/操作 → 重新登录后查看应用入口 | 角色收回后旧令牌失效（401/会话失效），重新登录后医疗入口不可见且深链无权限 | 旧令牌接口返回 401；旧页面会话失效提示=true（遗留：失效页仍渲染建档按钮=true）；重新登录后深链受限=true（已恢复角色用于后续用例） | **PASS** | [c3-C-03-after-relogin.png](screenshots/c3-C-03-after-relogin.png) |
| C-04 | 报销提交→审批→状态回流→消息与待办 | zhangsan 在费用应用提交报销 → tenantadmin 在待办中心审批通过 → zhangsan 重查报销状态 → 检查消息中心通知 | 报销单创建成功；审批后状态变为已通过；申请人消息中心收到审批结果 | 报销 (单号见列表) 审批后状态回流=true；消息通知=true；待办审批结果=true | **PASS** | [c3-C-04-messages.png](screenshots/c3-C-04-messages.png) |
| C-05 | 订阅暂停/恢复对用户端权益生效 | 管理员在订阅页停用 demo 租户订阅 → 用户端应用中心查看权益 → 管理员恢复订阅 → 用户端再次查看 | 暂停后用户端提示订阅已停用/应用不可用；恢复后应用入口与已安装单元恢复 | 暂停后用户端受限提示=true；后台恢复为 ACTIVE=true；用户端应用恢复=true | **PASS** | [c5-C-05-user-resumed.png](screenshots/c5-C-05-user-resumed.png) |
| C-06 | 安装/卸载/重装套件后应用入口与深链同步 | 为 demo 租户安装制造套件 → 用户端应用中心出现制造入口 → 卸载套件 → 用户端入口消失且深链受限 → 重新安装套件 → 入口恢复 | 安装后入口出现；卸载后入口停用且深链无权限；重装后入口恢复 | 安装后入口=true（深链可用=true）；卸载完成=true，入口消失=true，深链受限=true；重装=true，入口恢复=true | **PASS** | [c5-C-06-user-back.png](screenshots/c5-C-06-user-back.png) |
| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| C-S1 | 抽查：成员角色保存后行内标签同步 | 管理员打开 /tenants/members（demo） → 读取 zhangsan 行角色标签 → 打开授权角色弹窗后取消 | zhangsan 行显示 EMPLOYEE 与行业角色标签，弹窗可正常打开/关闭 | 角色标签与授权结果一致（EMPLOYEE/CLN_DOCTOR 等） | **PASS** | [cs-C-S1-members.png](screenshots/cs-C-S1-members.png) |
| C-S2 | 抽查：套件安装详情步骤表完整 | 进入 /tenant-suites → 点击医疗套件“步骤” | 步骤表展示多步安装明细且状态为成功 | 安装步骤明细可展开（当前表 23 行，状态含成功） | **PASS** | [cs-C-S2-suite-steps.png](screenshots/cs-C-S2-suite-steps.png) |
| C-S3 | 抽查：订阅状态机与可用操作一致 | 打开订阅管理（demo） → 读取状态横幅与操作按钮 | ACTIVE 状态显示停用/取消等操作，横幅说明清晰 | ACTIVE 横幅与生命周期操作匹配 | **PASS** | [cs-C-S3-subscription-state.png](screenshots/cs-C-S3-subscription-state.png) |
| C-S4 | 抽查：待办中心审批记录可回查 | tenantadmin 打开待办中心 → 筛选已完成/查看审批记录 | 已处理待办可查到审批结果，不报错 | 待办中心可回查审批记录 | **PASS** | [cs-C-S4-todos-done.png](screenshots/cs-C-S4-todos-done.png) |
| C-S5 | 抽查：新开通租户工作台可进入 | 使用新租户管理员登录 → 进入工作台/应用中心 | 新租户工作台正常渲染，应用中心为空态但可打开 | 新租户 qa_admin_80375 应用中心可打开 | **PASS** | [cs-C-S5-new-tenant-apps.png](screenshots/cs-C-S5-new-tenant-apps.png) |

## 四、缺陷清单、分类与修复复测

| 编号 | 缺陷 | 分类 | 严重度 | 状态 | 证据 |
| --- | --- | --- | --- | --- | --- |
| D-01 | POS 订单列表点击“退货”时未拉取订单详情，退货弹窗可退行为空，无法提交退货（mock 有明细故历史用例通过） | 前端 | P1 | **已修复** `ac5de03`，A-16 复测通过 | [修复前](screenshots/a3-A-16-refund-dialog.png) / [修复后](screenshots/a3-A-16-refund-done.png) |
| D-02 | 租户激活页调用不存在的 api.activate，点击“激活并设置口令”报 `activate is not a function`，新租户管理员无法激活登录 | 前端 | P1 | **已修复** `ac5de03`，C-01/C-02 复测通过 | [激活成功页](screenshots/c1-C-02-activated.png)（修复前页面提示为 `Te.activate is not a function`） |
| D-03 | 教育真实态表单主数据缺失：校区/院系/专业/年级下拉全空，提交提示“请填写 campusId, departmentId, majorCode”，学籍/班级/招生计划均无法创建 | 前后端契约缺口（缺 `/api/edu/meta/options`，前端仅 mock 分支加载 meta） | P1 | 遗留 | [空下拉与报错](screenshots/a4-A-17-meta-empty.png) |
| D-04 | 物流真实态主数据缺失：新建运单“接单网点/客户/发货网点/收货网点”为空，保存车辆提示“请填写车牌号与所属网点”；`/api/scm/tms/meta`、`/api/scm/tms/drivers` 404 | 后端接口缺口 + 演示数据 | P1 | 遗留 | [运单弹窗](screenshots/a5-A-21-meta-empty.png) / [车辆建档](screenshots/a5-A-20-tms-vehicle-blocked.png) |
| D-05 | 统一搜索索引无垂直对象：患者/运单均 0 命中，员工与平台管理员结果一致；403 已修复（返回 200，四层过滤提示正常） | 后端索引/事件消费 | P1 | 遗留 | [运单搜索](screenshots/a6-A-23-search-waybill.png) / [患者搜索](screenshots/a6-A-24-search-patient.png) |
| D-06 | 权限目录缺口：TMS_DISPATCHER/FLEET_MANAGER 无 `scm:tms:order:read`、`scm:tms:vehicle:read`、`scm:tms:shift:read`，TMS 列表接口 403（平台管理员正常） | 后端权限目录 | P2 | 遗留 | a5 网络记录：`GET /api/scm/tms/orders 403`、`/api/scm/tms/vehicles 403` |
| D-07 | 挂号记录列表“患者”列显示 patientId（pat_xxx）而非姓名，“科室/医生”列为“/” | 前端/后端返回字段 | P3 | 遗留 | [挂号记录](screenshots/a2-A-11-record-missing.png) |
| D-08 | 角色收回后旧令牌已失效（接口 401、页面提示会话失效），但失效页面仍保留“新建建档”等操作按钮 | 前端 | P3 | 遗留 | [改角色后旧页面](screenshots/c3-C-03-after-role-change.png) |
| D-09 | 行业角色均无 `cln:schedule:write`，号源生成/发布只能由平台管理员完成（医疗链路因此使用运营账号生成号源、挂号员/收费/医生角色完成后续步骤） | 权限目录设计观察 | P3 | 记录 | [号源看板](screenshots/a2-A-08-slot-published.png) |

修复复测明细：
- D-01：`web/pos/src/components/pos/PosOrderList.vue` 将 `openRefund` 改为异步先取订单详情；重新构建 POS 后 A-16 全链路（订单检索→退货弹窗→填写数量→确认退货）通过。
- D-02：`web/workbench/src/api.js` 增加 `activate(activationToken, newPassword)` 调用 `POST /api/auth/activate`；重新构建 workbench 后 C-01（5 步开通+结果）与 C-02（激活+登录新租户）通过。
- 修复补丁：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/final-regression/patches/final-regression-fixes.patch`（未 push）。

## 五、重点结论核对

| 回归要求 | 结论 | 说明 |
| --- | --- | --- |
| 登录/租户切换 | 通过 | 错误口令有提示；切换租户往返正常 |
| 工作台应用中心 | 通过 | 按已安装单元渲染（已安装 38 个业务单元），客户域/供应链入口可见 |
| 统一搜索（员工令牌不再 403、命中运单号与垂直对象） | 部分通过 | 403 已修复（200，四层过滤提示）；命中 0 条，D-05 |
| 报销类型列中文 | 通过 | 差旅/餐饮/设备/会议，无枚举值 |
| 财务应收首屏 1 秒 + KPI | 通过 | KPI 首次可见 835ms，页内数值型 KPI ≥5 |
| HCM `?tab=roster` | 通过 | 页签激活，表格有员工行 |
| 医疗完整链路 | 通过 | 建档→号源→挂号（APP 渠道待支付）→收费→签到→叫号→接诊→病历签名 |
| POS 促销/组合支付/退货 | 通过 | 促销保存并发布；现金+微信组合支付；退货（D-01 修复后） |
| 教育主数据与招生计划发布 | 阻塞 | D-03 |
| 物流主数据、建单、派车 | 阻塞 | D-04/D-06 |
| 计费套餐/订阅不白屏、版本卡有数据 | 通过 | 4 套餐，版本卡含计量项；订阅含 ID/席位/38 单元 |
| 平台账号每账号一行 | 通过 | 4 个账号，platformadmin 跨双租户仅 1 行 |
| 安全策略 abc 被拒 | 通过 | 提示需整数/范围，原值未被覆盖 |
| 连接器实例不 500、可新建 | 通过 | 实例列表正常，新建 QA 实例成功 |
| 套件工厂/审计可达 | 通过 | 审计检索有数据（AUTH_LOGIN 等） |
| 未知 API 404 | 通过 | 登录态真实请求 `/api/admin/not-exist-qa` 返回 404 |
| 租户开通 5 步（向导含结果页 6 段）成功并可激活登录 | 通过 | C-01/C-02，激活修复后可用 |
| 安装/卸载/重装套件入口与深链同步 | 通过 | manufacturing：入口出现→卸载后入口消失且深链受限→重装恢复 |
| 改角色按钮可见性与旧令牌失效 | 通过 | 接口 401、深链受限；遗留 D-08 |
| 报销提交→审批→状态回流→消息待办 | 通过 | 审批后状态回流、消息通知、待办可回查 |
| 订阅暂停/恢复对权益生效 | 通过 | 暂停后用户端受限提示，恢复后应用与单元恢复 |

## 六、复现方式

1. 安装依赖并构建：`npm install && npm run build`；后端 `mvn -o -B -DskipTests package`（离线仓库）。
2. 启动：`setsid env JAVA_HOME=<jdk21> PATH=<jdk>/bin:$PATH FL_KMS_KEY_FILE="" FL_HCM_PORT=18087 FL_FIN_PORT=18088 JAVA_TOOL_OPTIONS="-Xmx256m" bash scripts/start-local.sh --no-build --keep-alive`。
3. 账号：`.run/local-credentials.env`（platformadmin/tenantadmin/zhangsan 等随机口令）；三员控制台夹具账号见 `/tmp/qa-fixture/V900__qa_admin_accounts.sql`（仅本地 H2，重启 IAM 时通过 `--spring.flyway.locations=classpath:db/migration,filesystem:/tmp/qa-fixture` 注入）。
4. 前置：管理端为 `tnt_demo` 安装 healthcare/logistics/retail-chain/education 套件；为 zhangsan 授予 EMPLOYEE/CLN_*/TMS_DISPATCHER/FLEET_MANAGER/SALES_REP/EDU_*/WAREHOUSE_KEEPER 角色；POS 收银前在“门店库存”为 SKU-RAW-002 初始化库存（演示数据初始为 0）。
5. 执行：
- `scripts/a1-user-core.mjs`
- `scripts/a2-medical.mjs`
- `scripts/a3-pos.mjs`
- `scripts/a4-edu.mjs`
- `scripts/a5-tms.mjs`
- `scripts/a6-search.mjs`
- `scripts/b1-admin.mjs`
- `scripts/build-report.mjs`
- `scripts/c-spot.mjs`
- `scripts/c1-provision.mjs`
- `scripts/c3-role-expense.mjs`
- `scripts/c5-suite-subscription.mjs`
- `scripts/dom-dump.mjs`
- `scripts/lib.mjs`
- `scripts/precondition-roles.mjs`
- `scripts/precondition-suites.mjs`
- `scripts/probe-admin.mjs`
- `scripts/probe-apps.mjs`
- `scripts/probe.mjs`
   统一入口：`FL_PW_ROOT=<playwright node_modules> node docs/qa/final-regression/scripts/a1-user-core.mjs`（其余脚本同理）。
6. 结果与截图：`docs/qa/final-regression/results/*.json`（逐用例步骤/预期/实际/耗时）、`docs/qa/final-regression/screenshots/`。

## 七、截图清单（125 张）

- [a1-A-01-workbench.png](screenshots/a1-A-01-workbench.png)
- [a1-A-02-tenant-select.png](screenshots/a1-A-02-tenant-select.png)
- [a1-A-03-apps.png](screenshots/a1-A-03-apps.png)
- [a1-A-04-expense-list.png](screenshots/a1-A-04-expense-list.png)
- [a1-A-05-fin-ar.png](screenshots/a1-A-05-fin-ar.png)
- [a1-A-06-hcm-roster.png](screenshots/a1-A-06-hcm-roster.png)
- [a1-A-S1-login-error.png](screenshots/a1-A-S1-login-error.png)
- [a1-A-S2-messages.png](screenshots/a1-A-S2-messages.png)
- [a1-A-S2-todos.png](screenshots/a1-A-S2-todos.png)
- [a1-A-S3-notfound.png](screenshots/a1-A-S3-notfound.png)
- [a1-A-S4-billing-self.png](screenshots/a1-A-S4-billing-self.png)
- [a1-A-S5-workbench-summary.png](screenshots/a1-A-S5-workbench-summary.png)
- [a2-A-07-patient-created.png](screenshots/a2-A-07-patient-created.png)
- [a2-A-08-slot-generate-fail.png](screenshots/a2-A-08-slot-generate-fail.png)
- [a2-A-08-slot-published.png](screenshots/a2-A-08-slot-published.png)
- [a2-A-09-no-go-registration.png](screenshots/a2-A-09-no-go-registration.png)
- [a2-A-09-registration-no-candidate.png](screenshots/a2-A-09-registration-no-candidate.png)
- [a2-A-09-registration-receipt.png](screenshots/a2-A-09-registration-receipt.png)
- [a2-A-10-charge-paid.png](screenshots/a2-A-10-charge-paid.png)
- [a2-A-10-no-go-charge.png](screenshots/a2-A-10-no-go-charge.png)
- [a2-A-11-checked-in.png](screenshots/a2-A-11-checked-in.png)
- [a2-A-11-record-missing.png](screenshots/a2-A-11-record-missing.png)
- [a2-A-12-called.png](screenshots/a2-A-12-called.png)
- [a2-A-12-no-department.png](screenshots/a2-A-12-no-department.png)
- [a2-A-12-visit-started.png](screenshots/a2-A-12-visit-started.png)
- [a2-A-13-emr-no-visit.png](screenshots/a2-A-13-emr-no-visit.png)
- [a2-A-13-emr-saved.png](screenshots/a2-A-13-emr-saved.png)
- [a2-A-13-emr-signed.png](screenshots/a2-A-13-emr-signed.png)
- [a3-A-14-promo-published.png](screenshots/a3-A-14-promo-published.png)
- [a3-A-15-checkout-done.png](screenshots/a3-A-15-checkout-done.png)
- [a3-A-15-split-pay.png](screenshots/a3-A-15-split-pay.png)
- [a3-A-16-order-missing.png](screenshots/a3-A-16-order-missing.png)
- [a3-A-16-refund-dialog.png](screenshots/a3-A-16-refund-dialog.png)
- [a3-A-16-refund-done.png](screenshots/a3-A-16-refund-done.png)
- [a4-A-17-edu-student.png](screenshots/a4-A-17-edu-student.png)
- [a4-A-17-meta-empty.png](screenshots/a4-A-17-meta-empty.png)
- [a4-A-17-student-form.png](screenshots/a4-A-17-student-form.png)
- [a4-A-18-class-form.png](screenshots/a4-A-18-class-form.png)
- [a4-A-18-edu-class.png](screenshots/a4-A-18-edu-class.png)
- [a4-A-19-edu-plan-row.png](screenshots/a4-A-19-edu-plan-row.png)
- [a4-A-19-plan-form.png](screenshots/a4-A-19-plan-form.png)
- [a5-A-20-tms-no-vehicle-btn.png](screenshots/a5-A-20-tms-no-vehicle-btn.png)
- [a5-A-20-tms-vehicle-blocked.png](screenshots/a5-A-20-tms-vehicle-blocked.png)
- [a5-A-20-tms-vehicle.png](screenshots/a5-A-20-tms-vehicle.png)
- [a5-A-21-meta-empty.png](screenshots/a5-A-21-meta-empty.png)
- [a5-A-21-tms-no-confirm.png](screenshots/a5-A-21-tms-no-confirm.png)
- [a5-A-21-tms-order-created.png](screenshots/a5-A-21-tms-order-created.png)
- [a5-A-22-tms-pool-empty.png](screenshots/a5-A-22-tms-pool-empty.png)
- [a6-A-23-search-waybill.png](screenshots/a6-A-23-search-waybill.png)
- [a6-A-24-search-patient.png](screenshots/a6-A-24-search-patient.png)
- [b1-B-01-plans.png](screenshots/b1-B-01-plans.png)
- [b1-B-02-subscriptions.png](screenshots/b1-B-02-subscriptions.png)
- [b1-B-03-users.png](screenshots/b1-B-03-users.png)
- [b1-B-04-security-abc.png](screenshots/b1-B-04-security-abc.png)
- [b1-B-05-connector-created.png](screenshots/b1-B-05-connector-created.png)
- [b1-B-05-connectors-instances.png](screenshots/b1-B-05-connectors-instances.png)
- [b1-B-06-audit.png](screenshots/b1-B-06-audit.png)
- [b1-B-06-suite-factory.png](screenshots/b1-B-06-suite-factory.png)
- [b1-B-07-unknown-api.png](screenshots/b1-B-07-unknown-api.png)
- [b1-B-S1-suite-catalog.png](screenshots/b1-B-S1-suite-catalog.png)
- [b1-B-S2-billing-usage.png](screenshots/b1-B-S2-billing-usage.png)
- [b1-B-S3-billing-bills.png](screenshots/b1-B-S3-billing-bills.png)
- [b1-B-S3-billing-invoices.png](screenshots/b1-B-S3-billing-invoices.png)
- [b1-B-S4-tenant-members.png](screenshots/b1-B-S4-tenant-members.png)
- [b1-B-S5-provision-step1.png](screenshots/b1-B-S5-provision-step1.png)
- [c1-C-01-confirm.png](screenshots/c1-C-01-confirm.png)
- [c1-C-01-result.png](screenshots/c1-C-01-result.png)
- [c1-C-02-activated.png](screenshots/c1-C-02-activated.png)
- [c1-C-02-tenant-list.png](screenshots/c1-C-02-tenant-list.png)
- [c1-C-02-workbench.png](screenshots/c1-C-02-workbench.png)
- [c3-C-03-after-relogin.png](screenshots/c3-C-03-after-relogin.png)
- [c3-C-03-after-role-change.png](screenshots/c3-C-03-after-role-change.png)
- [c3-C-03-before-role-change.png](screenshots/c3-C-03-before-role-change.png)
- [c3-C-03-roles-revoked.png](screenshots/c3-C-03-roles-revoked.png)
- [c3-C-04-approved.png](screenshots/c3-C-04-approved.png)
- [c3-C-04-messages.png](screenshots/c3-C-04-messages.png)
- [c3-C-04-status-back.png](screenshots/c3-C-04-status-back.png)
- [c3-C-04-submitted.png](screenshots/c3-C-04-submitted.png)
- [c3-C-04-todos.png](screenshots/c3-C-04-todos.png)
- [c5-C-05-resumed.png](screenshots/c5-C-05-resumed.png)
- [c5-C-05-suspended.png](screenshots/c5-C-05-suspended.png)
- [c5-C-05-user-paused.png](screenshots/c5-C-05-user-paused.png)
- [c5-C-05-user-resumed.png](screenshots/c5-C-05-user-resumed.png)
- [c5-C-06-deep-installed.png](screenshots/c5-C-06-deep-installed.png)
- [c5-C-06-deep-uninstalled.png](screenshots/c5-C-06-deep-uninstalled.png)
- [c5-C-06-install-fail.png](screenshots/c5-C-06-install-fail.png)
- [c5-C-06-installed.png](screenshots/c5-C-06-installed.png)
- [c5-C-06-reinstalled.png](screenshots/c5-C-06-reinstalled.png)
- [c5-C-06-uninstalled.png](screenshots/c5-C-06-uninstalled.png)
- [c5-C-06-user-back.png](screenshots/c5-C-06-user-back.png)
- [cs-C-S1-members.png](screenshots/cs-C-S1-members.png)
- [cs-C-S2-suite-steps.png](screenshots/cs-C-S2-suite-steps.png)
- [cs-C-S3-subscription-state.png](screenshots/cs-C-S3-subscription-state.png)
- [cs-C-S4-todos-done.png](screenshots/cs-C-S4-todos-done.png)
- [cs-C-S5-new-tenant-apps.png](screenshots/cs-C-S5-new-tenant-apps.png)
- [pre-roles-after.png](screenshots/pre-roles-after.png)
- [pre-roles-before.png](screenshots/pre-roles-before.png)
- [pre-roles-editor.png](screenshots/pre-roles-editor.png)
- [pre-suite-after-education.png](screenshots/pre-suite-after-education.png)
- [pre-suite-after-healthcare.png](screenshots/pre-suite-after-healthcare.png)
- [pre-suite-after-logistics.png](screenshots/pre-suite-after-logistics.png)
- [pre-suite-after-retail-chain.png](screenshots/pre-suite-after-retail-chain.png)
- [pre-suite-before.png](screenshots/pre-suite-before.png)
- [pre-suite-dialog-education.png](screenshots/pre-suite-dialog-education.png)
- [pre-suite-dialog-healthcare.png](screenshots/pre-suite-dialog-healthcare.png)
- [pre-suite-dialog-logistics.png](screenshots/pre-suite-dialog-logistics.png)
- [pre-suite-dialog-retail-chain.png](screenshots/pre-suite-dialog-retail-chain.png)
- [probe-01-tenants.png](screenshots/probe-01-tenants.png)
- [probe-02-workbench.png](screenshots/probe-02-workbench.png)
- [probe-03-apps.png](screenshots/probe-03-apps.png)
- [probe-admin-01-dashboard.png](screenshots/probe-admin-01-dashboard.png)
- [probe-admin-billing-plans.png](screenshots/probe-admin-billing-plans.png)
- [probe-admin-billing-subscriptions.png](screenshots/probe-admin-billing-subscriptions.png)
- [probe-admin-connectors.png](screenshots/probe-admin-connectors.png)
- [probe-admin-console-audit.png](screenshots/probe-admin-console-audit.png)
- [probe-admin-console-security.png](screenshots/probe-admin-console-security.png)
- [probe-admin-console-users.png](screenshots/probe-admin-console-users.png)
- [probe-admin-provision.png](screenshots/probe-admin-provision.png)
- [probe-admin-suite-factory.png](screenshots/probe-admin-suite-factory.png)
- [probe-admin-tenant-suites.png](screenshots/probe-admin-tenant-suites.png)
- [probe-apps-after-suite.png](screenshots/probe-apps-after-suite.png)
- [probe-cln.png](screenshots/probe-cln.png)
- [probe-edu.png](screenshots/probe-edu.png)
- [probe-pos.png](screenshots/probe-pos.png)
- [probe-tms.png](screenshots/probe-tms.png)

---

# 八、gap-close 补丁定向复测（第二轮，2026-12-21）

## 8.1 补丁与环境

- 补丁：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gap-close/patches/0001-fix-gap-close.patch`
- 基线校验：在干净 worktree（`e67e72a`）执行 `git apply --check` **通过**；当前分支 `qa/final-regression-fixes` 应用时保留本分支已有的 `scripts/serve-spa.mjs`（含 `web/<app>/dist` 目录回退，补丁原 hunk 仍按 `<app>-app` 解析），其余文件全部按补丁应用。
- 重建：后端 `mvn -o -B -DskipTests -T 1C package`（IAM/Search/CLN/EDU/SCM 及依赖），前端 `npm run build`（全量）。
- 重启：全新启动完整栈（`scripts/start-local.sh --no-build --keep-alive`，setsid）；IAM 重启后重新安装 4 个行业套件并为 zhangsan 授予行业角色；`tnt_demo` 数据为干净库，复测数据均通过页面重新创建。
- 工具：真实 Chrome 157 + Playwright，所有 URL 带 `?<app>Mock=0`，无 mock 结果计入。

## 8.2 六项复测结论

| # | 复测项 | 结果 | 实际证据（页面） | 截图 |
| --- | --- | --- | --- | --- |
| 1 | 教育：真实态新建学籍/班级/招生计划，下拉为中文校区/院系/专业/年级 | **部分通过** | 学籍、班级创建成功，下拉显示“丰麟示范学院·浦东校区 / 信息工程学院 / 大数据技术 / 2027-2028”等中文；招生计划因“收费项目”为空无法保存：新建收费项目接口返回 `400 FL100400 effectiveFrom不能为空`，计划弹窗提示“请填写：feeStandardId” | [学籍](./screenshots/a4-A-17-edu-student.png) [班级](./screenshots/a4-A-18-edu-class.png) [计划弹窗](./screenshots/a4-A-19-edu-plan-row.png) |
| 2 | 物流：车辆建档与新建运单主数据有值；建单→确认→派车不再 403 | **部分通过** | 车辆建档成功；网点/承运商/线路/司机均有中文值，TMS 列表与主数据接口不再 403；但“客户”下拉为空（`/api/scm/tms/meta` 的 `customers=[]`，客户仅从历史运单反推），建单被拦截“请选择接单网点与客户”，运单无法创建，派车池无单可派 | [车辆](./screenshots/a5-A-20-tms-vehicle.png) [运单弹窗](./screenshots/a5-A-21-tms-order-created.png) |
| 3 | 统一搜索：管理员命中患者与运单；员工按 ACL 命中运单 | **部分通过** | 管理员搜索“回归患者046126”命中 2 条并展示患者对象；员工搜索返回 200、无 403，且患者被 ACL 正确裁剪（0 条）；运单因上游无法建单，正向“员工命中运单”未能验证 | [管理员命中](./screenshots/g-G-02-search-patient-admin.png) [员工 ACL](./screenshots/g-G-03-search-employee.png) |
| 4 | 挂号列表患者姓名、科室、医生为中文 | **部分通过** | 患者列已由 `pat_xxx` 变为“回归患者046126”，医生列“张明”；科室列仍为编码 `D001` | [挂号列表](./screenshots/g-G-01-records.png) |
| 5 | 旧令牌失效后跳登录且无残留操作按钮 | **通过** | 收回角色后旧令牌接口 401，旧页面出现会话失效并跳转登录，页面不再保留“新建建档”等按钮 | [失效页面](./screenshots/c3-C-03-after-role-change.png) |
| 6 | 抽查 5 条已通过用例无回归 | **通过** | 医疗全链路 7/7；POS 促销+组合支付+退货 3/3；财务应收 KPI（A-05）；报销提交→审批→回流（C-04）；租户开通→激活登录（C-01/C-02） | [医疗](./screenshots/a2-A-13-emr-signed.png) [POS 退货](./screenshots/a3-A-16-refund-done.png) [财务应收](./screenshots/a1-A-05-fin-ar.png) [报销](./screenshots/c3-C-04-approved.png) [开通](./screenshots/c1-C-01-result.png) |

补充：搜索正向证据仅覆盖患者对象；`A-23/A-24` 的运单命中仍受建单阻断（见 D-11）。

## 8.3 本轮新增/残留缺陷

| 编号 | 缺陷与证据 | 分类 | 严重度 | 状态 |
| --- | --- | --- | --- | --- |
| D-10 | 教育收费项目新建缺少生效日期：`POST /api/fin/education/fee-items` 返回 `400 FL100400 effectiveFrom不能为空`，前端表单无该字段，导致收费项目无法创建→招生计划“收费项目”为空→计划保存提示 `请填写：feeStandardId` | 前后端契约（前端漏字段） | P1 | 遗留（阻断招生计划） |
| D-11 | 物流建单“客户”下拉为空：`/api/scm/tms/meta` 的 `customers` 仅从 `scm_tms_order` 历史数据反推，首单无客户可选，形成鸡生蛋；建单被拦截“请选择接单网点与客户”，派车链路不可达 | 后端设计缺口 | P1 | 遗留（阻断建单/派车） |
| D-12 | 挂号记录列表科室列仍显示编码 `D001`（患者姓名与医生已修复为中文） | 前后端字段映射 | P3 | 遗留 |
| D-13 | 教育“校区”字典按院区数据范围裁剪，未分配院区的业务角色（如 zhangsan）下拉为空；复测改用具备全院区范围的平台管理员完成学籍/班级验证 | 权限/数据范围设计观察 | P3 | 记录 |

## 8.4 合入建议

- 补丁**不建议直接合入 main**：教育主数据/物流主数据/搜索索引/令牌失效四类修复本身有效且复测通过，但招生计划（D-10）与运单建单/派车（D-11）仍被阻断，挂号科室（D-12）仍有展示缺口；若合入，应至少同步修复 D-10、D-11，否则相关验收项仍无法闭环。
- 可先行合入的部分：令牌失效跳转与按钮清理（第 5 项通过）、搜索服务与索引回填（管理员命中已验证）、教育/物流主数据接口与中文下拉（除收费项目/客户来源外）、挂号患者与医生姓名映射。
- 建议补丁作者补充：收费项目表单 `effectiveFrom`（或后端默认生效日期）、TMS 客户来源改为 CRM 客户档案/允许首单手工录入客户、挂号列表科室名称联表。

## 8.5 复测执行记录

- 复测脚本：`scripts/a4-edu.mjs`、`scripts/a5-tms.mjs`、`scripts/gap-targeted.mjs`、`scripts/c3-role-expense.mjs`，抽查复用 `a2-medical.mjs`、`a3-pos.mjs`、`a1-user-core.mjs`、`c1-provision.mjs`。
- 结果 JSON：`results/a4-edu.json`、`a5-tms.json`、`gap-targeted.json`、`c3-role-expense.json`、`a2-medical.json`、`a3-pos.json`、`a1-user-core.json`、`c1-provision.json`。
- 本轮未改动任何业务代码，仅应用待验证补丁用于复测。
