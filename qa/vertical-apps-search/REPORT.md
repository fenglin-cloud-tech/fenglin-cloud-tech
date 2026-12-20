# 垂直应用与统一搜索 · 用户端真实浏览器测试报告

- 仓库：`fenglin-cloud-hub`（工作区 `/workspace/fenglin-cloud-tech-jugazhqo`），基线 `main` @ `82a0603`，**未 commit / 未 push**
- 分片：医疗 cln、教育 edu、物流 TMS（scm）、零售 POS（crm）、工作台全局搜索 / 待办 / 消息
- 环境：H2 本地联调，仅启动本片所需服务 —— gateway 8080、IAM 8081、tenant 8082、workbench 8086、cln 8104、edu 8105、scm 8094、crm 8095、search 8102；前端 Vite 5173（工作台）+ 5185/5188/5189/5190（cln/tms/edu/pos），全部真实接口
- 执行：Playwright 1.49 + 真实 Chrome（`/opt/google/chrome/chrome`），1440×900，headless 截图；登录态经 `sessionStorage.fl.workbench.session` 注入
- 清单：[CHECKLIST.md](file:///workspace/fenglin-cloud-tech-jugazhqo/qa/vertical-apps-search/CHECKLIST.md)（59 条）；截图：[screenshots](file:///workspace/fenglin-cloud-tech-jugazhqo/qa/vertical-apps-search/screenshots)（90 张）

## 一、结论摘要

| 域 | 计划 | 通过 | 失败/阻塞 | 通过率 |
| --- | --- | --- | --- | --- |
| 工作台 / 搜索 / 待办 / 消息 | 11 | 11 | 0 | 100% |
| 医疗 cln | 14 | 11 | 3 | 79% |
| 教育 edu | 13 | 10 | 3 | 77% |
| 物流 TMS（scm） | 10 | 4 | 6 | 40% |
| 零售 POS（crm） | 11 | 11 | 0 | 100% |
| **合计** | **59** | **47** | **12** | **80%** |

- 阻断级问题 4 个（D1 白屏、D8 号源生成、D14 挂号收费后无法签到、D18 教育主数据），其中 3 个已修复并复测。
- 本片共记录 22 条缺陷，修复 12 条（前端 7 / 后端 5），每条都带单测或浏览器复测证据。
- 未实现能力集中在 TMS 主数据、POS 商品源、cln 查询类接口、教育主数据与统一搜索索引，已列入待补齐清册。

## 二、逐条结果

### 2.1 工作台 / 统一搜索 / 待办 / 消息（11/11）

| 编号 | 结论 | 证据摘要 |
| --- | --- | --- |
| WB-01 | PASS | 租户「丰麟云创示范集团」、用户名可见；应用中心 48 张卡片；微应用免二次登录 |
| WB-02 | PASS | 空关键字不发起检索（请求数 0→0），无错误态 |
| WB-03 | PASS | 空态「没有匹配结果」+ 四层过滤说明 + 服务端耗时可见 |
| WB-04 | PASS | 排序切「最近更新」后 URL 带 `sort=UPDATED_DESC` |
| WB-05 | PASS | `page=1001` → HTTP 400 `FL150103`，页面不白屏；观察：分页未与 URL 同步（D20） |
| WB-06 | PASS | 清空筛选后 URL 移除 `types`，结果重置 |
| WB-07 | PASS | 2 字符后触发 `/api/search/suggest`，返回 `OK`（命中 0，见 D6） |
| WB-08 | PASS | 统计「共 3 / 待处理 2 / 未读 2」与列表 3 行一致 |
| WB-09 | PASS | 「已将 2 条待办标记为已读」，未读 2→0，刷新后保持 |
| WB-10 | PASS | 只看未读 / 分类切换 / 全部已读均生效，未读徽标同步 |
| WB-11 | PASS | 详情标题与列表一致，归档后按钮变「取消归档」 |

### 2.2 医疗 cln（11/14）

| 编号 | 结论 | 证据摘要 |
| --- | --- | --- |
| CLN-01 | PASS | 患者主索引装载正常，空态「没有匹配的患者」，刷新组织无异常 |
| CLN-02 | PASS | 建档成功，患者号 `P2026122100000x`，进入患者详情 |
| CLN-03 | PASS | 同手机号 + 同证件号重复建档，查重 `EXACT` |
| CLN-04 | PASS | 姓名清空后原生 required 阻断，未发出建档请求 |
| CLN-05 | PASS | 号源生成「张明 · 上午 · 8 个」并发布，看板出现记录 |
| CLN-06 | PASS | 线上渠道挂号生成 `REG…0005` 与收费单 `chg_…`，状态待支付 |
| CLN-07 | PASS | 签到 disabled，提示「仅已挂号状态可签到，当前为待支付」 |
| CLN-08 | PASS | 收费试算 + 收款后挂号回写 `PAID`，签到成功，排队号 `A009` |
| CLN-09 | PASS | 候诊看板叫号成功（`POST /queue-tickets/{id}/call` 200），当前叫号卡片接诊成功并进入就诊工作台 |
| CLN-10 | FAIL | 开医嘱弹窗可加载收费项目、可加入待提交医嘱，但「批量提交」后 `GET /api/cln/orders?visitId=` 仍为 0 条，页面提示与落库不一致（D22，待研发确认） |
| CLN-11 | PASS | 病历保存 DRAFT → 签名 SIGNED → 编辑只读，历史版本入口可见 |
| CLN-12 | FAIL | 收费单收款与退费提交成功，但真实模式无「退费记录」列表与审批入口（D10） |
| CLN-13 | FAIL | 医保预结算未返回基金/自付测算（结算需与就诊/收费单关联，D10） |
| CLN-14 | PASS | 检验与影像页 LIS/PACS 分区渲染，检索空态正常，无 500 |

### 2.3 教育 edu（10/13）

| 编号 | 结论 | 证据摘要 |
| --- | --- | --- |
| EDU-01 | PASS（修复后） | 收费项目字段对齐后可创建并发布招生计划 |
| EDU-02 | PASS | 报名创建成功，漏斗与列表同步 |
| EDU-03 | PASS | 发 offer → 确认，重复确认被幂等拦截 |
| EDU-04 | PASS | 报到注册生成学籍，花名册出现该生 |
| EDU-05 | PASS | 花名册按院系/年级/状态筛选生效，页码回 1，空态正确 |
| EDU-06 | FAIL | `GET /students/{id}/status-changes` 返回 PENDING 记录，但台账恒 0、无审批入口（D23 前端解析与字段名） |
| EDU-07 | FAIL | 学期注册状态取最新学期快照，可重复注册（D24） |
| EDU-08 | PASS | 课程新建成功，重复编码返回 400 被拦截 |
| EDU-09 | PASS | 班级创建与名单查看正常 |
| EDU-10 | PASS | 同教师同时段排课返回 409 冲突明细并阻断保存 |
| EDU-11 | PASS | 学期出账 6000，账单列表与金额汇总一致 |
| EDU-12 | PASS | 收费台部分收款 2000，应收余 4000 |
| EDU-13 | FAIL | 退费提交与超额拦截正常，审批返回 403 `FL240421 无收费/退费权限或越权访问`（D25 权限矩阵） |

### 2.4 物流 TMS（4/10）

| 编号 | 结论 | 证据摘要 |
| --- | --- | --- |
| TMS-01 | PASS | 订单筛选与状态计数一致，空态正常 |
| TMS-02 | BLOCKED | 接单网点/客户下拉 0 项（`/api/scm/tms/meta` 未实现），建单被拦（D3） |
| TMS-03 | BLOCKED | 调度池空、司机 0 人（`/api/scm/tms/drivers` 未实现），无法指派（D3） |
| TMS-04 | BLOCKED | 无派车单数据，出车/完成入口不可达（D3） |
| TMS-05 | PASS | 轨迹监控无数据时空态提示，不 500 |
| TMS-06 | BLOCKED | 围栏所属网点下拉 0 项，保存被拦（D3） |
| TMS-07 | BLOCKED | 告警 0 条，响应/关闭不可验证（D3） |
| TMS-08 | PASS | 温控曲线空态与阈值标识正确 |
| TMS-09 | BLOCKED | 运单下拉 0 条、运价规则 0 条，试算与计费确认不可达（D3） |
| TMS-10 | PASS | 对账单「抛账说明必填 → 已确认 → 重复确认入口消失」验证通过 |

### 2.5 零售 POS（10/11）

| 编号 | 结论 | 证据摘要 |
| --- | --- | --- |
| POS-01 | PASS | 门店/收银台切换后商品与库存刷新，无控制台异常 |
| POS-02 | PASS | 未开班收款被拦「请先开班后再收款」，订单请求 0 次 |
| POS-03 | PASS | SKU 加购、行小计=单价×数量、合计同步、清空可用 |
| POS-04 | PASS | 试算优惠 100 分摊合计 100，应收 2543 正确 |
| POS-05 | PASS（修复后） | 组合支付 20+10 ≠ 应收 45：提示「支付合计需与应收一致」，确认收款 disabled |
| POS-06 | PASS（修复后） | 现金 20 + 微信 25 收款成功，订单 `PAID`，两笔流水，小票金额一致 |
| POS-07 | PASS | 超额退货被拦，全额退货后 `REFUNDED`，退款不超原单 |
| POS-08 | PASS | 交班与日结：重复日结被拦截「该门店营业日已完成日结」 |
| POS-09 | PASS（修复后复测） | 新建满减活动 `POST /api/crm/promotions` 200（不再报「必须为 ISO-8601」），列表出现「UI复测满减6980」并提示「已保存为草稿」；发布 `200` 后状态生效 |
| POS-10 | PASS | 全渠道接单 → 拆单 → 发货状态流转与库存扣减一致 |
| POS-11 | PASS | 门店库存调整后可用量变化，渠道对账可确认 |

## 三、缺陷明细（22 条，12 条已修复复测）

| 编号 | 类型 | 等级 | 现象与根因 | 状态 |
| --- | --- | --- | --- | --- |
| D1 | 前端 | 阻断 | cln 全页白屏；`toMap(PERSONAS)` 按 value 建索引导致 `PERSONA_MAP.doctor` undefined | 已修复+复测 |
| D2 | 后端 | 中 | 未知 API 返回 500；未映射 `NoResourceFoundException` | 已修复+复测（7 服务 404） |
| D3 | 后端缺失 | 阻断 | TMS `meta/drivers/driver-shifts/carriers` 未实现，建单/派车/告警/计费不可达 | 待补齐 |
| D4 | 后端缺失 | 高 | `GET /api/scm/products` 未实现，收银台商品「待定价」 | 待补齐 |
| D5 | 测试/前端 | 中 | cln mock-flow「签到后队列出现候诊票」失败（基线同样失败） | 待定 |
| D6 | 功能缺口 | 高 | 统一搜索仅注册 47 个通用对象，垂直对象未入索引，搜索/联想 0 命中 | 待补齐 |
| D7 | 环境/产品缺口 | 中 | `iam_tenant_role_binding` 只有查询无写入，细粒度角色无法开通 | 待补齐 |
| D8 | 前端 | 阻断 | 号源弹窗院区/科室无可选项、未传 `doctorName` 导致 400、成功提示 `undefined` | 已修复+复测 |
| D9 | 前端 | 高 | 真实模式挂号记录/收费单列表被 `requireMock` 屏蔽（后端接口存在） | 已修复+复测 |
| D10 | 后端缺失 | 高 | 缺 `GET /api/cln/visits`、LIS/PACS 结果、退费单列表等查询接口 | 待补齐 |
| D11 | 后端 | 阻断 | 不带证件号建档 500（`Map.of` 传 null） | 已修复+单测 |
| D12 | 前端 | 高 | 医嘱列表请求 `/visits/{id}/orders` 路径错误 | 已修复+复测 |
| D13 | 前端 | 高 | 默认携带证件类型但证件号为空 → 400「证件类型与证件号必须同时提供」 | 已修复+复测 |
| D14 | 后端 | 阻断 | 线上挂号收费后未回写 `payment_status`，签到永久阻塞 | 已修复+单测+浏览器复测 |
| D15 | 前端 | 阻断 | 收银试算/下单/促销时间无时区 → 400「必须为 ISO-8601 时间」 | 已修复+复测 |
| D16 | 后端 | 高 | 组合支付两笔未填渠道流水时支付单号重复 → 409 | 已修复+单测+浏览器复测 |
| D17 | 前端 | 阻断 | 教育收费项目 `feeItemId` / `itemId` 不一致，计划与出账勾选失效 | 已修复+复测 |
| D18 | 后端缺失 | 阻断 | 无 `/api/edu/meta/options`，校区/院系/专业为空，冷库首条数据无法仅靠 UI 创建 | 待补齐 |
| D19 | 测试 | 低 | `web/pos` 3 条 mock 单测金额 228.2≠203.88（基线一致） | 待定 |
| D20 | 观察 | 低 | 工作台搜索分页未与 URL 同步 | 待产品确认 |
| D21 | 前端 | 高 | 叫号后「当前叫号」卡片无接诊入口，叫号→接诊断链 | 已修复+复测 |
| D22 | 待确认 | 高 | 医嘱「批量提交」后 `GET /api/cln/orders?visitId=` 仍 0 条，提示与落库不一致 | 待研发确认 |

补充（教育/零售）：
- D23 前端：`status-changes` 返回 `{items,total}`，`toList` 只认数组；`changeId`/`statusChangeId` 字段名不一致 → 异动台账恒 0。
- D24 前端/契约：学期注册状态取最新学期快照，与目标学期脱节，可重复注册。
- D25 权限：退费审批 403 `FL240421 无收费/退费权限或越权访问`。
- D26 前端：账单视图缺 `studentName`/`arrearsAmount`；出账批次号与文案不符；在线确认缺凭证提示；退款去向 `ORIGINAL` 不在后端枚举。
- D27 前端：POS 订单列表行内「退货」传入 `lines` 为空，退货对话框无明细，须从详情进入。

## 四、修复与复测记录

| 缺陷 | 改动文件 | 验证 |
| --- | --- | --- |
| D1 | `web/cln/src/constants.js`、`permissions.spec.js` | 浏览器 8 个页签正常；单测回归 |
| D2 | `platform/common/.../GlobalExceptionHandler.java`、新增 `GlobalExceptionHandlerTest` | 单测通过；gateway/cln/crm/scm/edu/workbench/search 未知路径均 404 `FL100404` |
| D8 | `web/cln/src/components/RegistrationView.vue`、`backend.js` | 号源生成/发布成功，提示文案正确 |
| D9 | `web/cln/src/api.js`、`RegistrationView.vue`、`ChargeView.vue`、`mock-flow.spec.js` | 挂号记录、收费单列表正常 |
| D11 | `domains/cln/.../PatientService.java`、`ClnPatientMergeTest` | 单测 5/5；无证件号建档成功 |
| D12 | `web/cln/src/api.js` | 医嘱列表按 `visitId` 查询 |
| D13 | `web/cln/src/backend.js` | 无证件号建档不再 400 |
| D14 | `domains/cln/.../ChargeService.java`、`ClnOutpatientFlowTest` | 新用例「APP 挂号→收费→签到」；浏览器签到成功 |
| D15 | `web/pos/src/api.js`（`toInstant`） | 试算 200；促销时间校验通过 |
| D16 | `domains/crm/.../CrmRetailPosSupport.java`、`CrmRetailPosService.java`、`CrmRetailPosPaymentTest` | 单测 4/4；浏览器组合支付收款成功、两笔流水独立 |
| D17 | `web/edu/src/backend.js` | 招生计划创建/发布通过 |
| D21 | `web/cln/src/components/VisitView.vue` | 叫号后当前叫号卡片出现「接诊」，接诊进入就诊工作台 |

单测：`platform/common` 通过；`domains/cln` `ClnPatientMergeTest` 5/5、`ClnOutpatientFlowTest` 2/2；`domains/crm` `CrmRetailPosPaymentTest` 4/4。前端 `web/cln` 46 通过 / 1 失败（既有 D5）、`web/pos` 68 通过 / 3 失败（既有 D19，基线一致）。

## 五、待补齐清册（契约 → 后端 → 前端）

1. **TMS 主数据**：`GET /api/scm/tms/meta`、`/tms/drivers`、`/tms/driver-shifts`、`/api/scm/carriers`。
2. **POS 商品源**：`GET /api/scm/products`（SKU/价格/库存）。
3. **cln 查询接口**：`GET /api/cln/visits`、`/api/cln/lis/results`、`/api/cln/pacs/reports`、`GET /api/fin/medical/refunds`。
4. **统一搜索垂直对象**：注册 `cln.patient/registration`、`edu.student/admission_plan`、`scm.tms_order`、`crm.pos_order` + 领域事件投递 + 结果卡片与深链。
5. **教育主数据**：`GET /api/edu/meta/options`（校区/院系/专业/学期/教师/教室）与收费项目管理入口。
6. **IAM 角色分配**：租户角色绑定写入接口 + 管理端页面；补退费审批权限点（D25）。
7. **工作台搜索深链**：`page/size` 与 URL 同步。

## 六、截图与产物

- 截图：`qa/vertical-apps-search/screenshots/`，`WB-01…11`、`CLN-01…14`、`EDU-01…13`、`TMS-01…10`、`POS-01…11`、`POSPAY-05B/06B`、`POS-09R`，失败另存 `-FAIL`，共 90 张
- 用例结果：`/tmp/pwtest/out-{wb,cln,tms,pos,pospay,edu01}.json`；教育域 [out-edu.json](file:///workspace/fenglin-cloud-tech-jugazhqo/qa/vertical-apps-search/out-edu.json)
- 缺陷记录：[notes-edu.md](file:///workspace/fenglin-cloud-tech-jugazhqo/qa/vertical-apps-search/notes-edu.md)、`/tmp/pwtest/notes-{tms,pos}.md`；工作底稿：[FINDINGS.md](file:///workspace/fenglin-cloud-tech-jugazhqo/qa/vertical-apps-search/FINDINGS.md)
- 环境：`.run/start-slice.sh`、`.run/restart-one.sh`、`.run/local-credentials.env`

## 七、未完成项与风险

1. CLN-10 医嘱落库异常（D22）需研发确认；CLN-12/13 受 D10 查询接口缺口阻塞。
2. 教育冷库场景依赖 D18 主数据接口，否则新环境首条数据无法仅靠 UI 建立。
3. TMS（D3）、POS 商品源（D4）未实现，相关链路仅验证空态与报错路径。
4. 统一搜索（D6）无垂直对象入库，跨应用聚合无法端到端验证。
5. 所有改动已提交到本地分支 `trae/agent-cc1337beea3c2c40`（未 push），代码补丁已导出，见第八节。

## 八、提交与补丁（供后续合并）

| 项目 | 内容 |
| --- | --- |
| 本地分支 | `trae/agent-cc1337beea3c2c40` |
| 代码提交 | `5b91207`（基线 `82a0603` 之上） |
| 代码文件数 | 19 个（18 个修改 + 1 个新增 `GlobalExceptionHandlerTest.java`） |
| 补丁文件 | `/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/vertical/patches/vertical-apps-search-code.patch` |
| 校验方式 | `git diff 82a0603 5b91207 -- <19 个文件>` 生成；在 `82a0603` 的临时 worktree 上 `git apply --check` 通过、`--stat` 显示 19 files changed, 235 insertions(+), 45 deletions(-)，补丁内不含 `qa/` 截图与报告产物 |
| 补丁 SHA256 | `93cfd6cc2c34d7c9991b73a173ac9e3ab7a01688ef93667424d4e3ab4b8efd6a`（601 行） |
| 未推送 | 是（无远端写入） |
