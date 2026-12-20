# 教育 edu 用户端真实浏览器测试记录（EDU-01 ~ EDU-13）

- 环境：工作台 http://localhost:5173 `/apps/edu`，真实接口（gateway 8080 / edu 8105），账号 platformadmin（316 项权限），headless Chrome 截图
- 脚本：`/tmp/pwtest/t-edu.js`；结果：`/tmp/pwtest/out-edu.json`；截图：`qa/vertical-apps-search/screenshots/EDU-*.png`
- 结论：**10 / 13 PASS**，FAIL：EDU-06、EDU-07、EDU-13

## 前置数据说明（重要）

edu 库为空且**无法纯 UI 自举**：工作台 `web/workbench/src/views/EduAppView.vue` 未向微应用注入 `campuses / departments / majors / terms` 等组织主数据，edu 真实模式也没有 `/api/edu/meta/**` 接口，前端 `meta.js#absorb()` 只能从已存在的业务记录（计划/报名/学籍/班级）反推下拉选项。
因此首条「招生计划」的新建弹窗中 **校区/院系/专业下拉为空**（首次执行已复现并截图 `EDU-01-masterdata-empty.png`，提交被前端必填拦截「请填写：campusId、departmentId、majorCode、majorName、feeStandardItemId」，且提示用的是字段名而非中文标签）。
为继续覆盖业务链路，脚本用**同一契约接口**补齐了最小前置数据（收费项目、1 条 FALL 批次计划、教学计划/教学班、1 条对照排课、必要时的账单），随后所有被测动作仍全部经 UI 完成。

## FAIL 明细

### EDU-06 学籍异动办理与审批 —— 前端缺陷（契约解析错误，功能不可用）
- 现象：页面「异动台账」恒为「0 条 / 该学生暂无异动记录」，没有「审批」「撤回」按钮，异动无法审批，学籍状态无法流转。
- 复现：学籍花名册已有在籍学生 → 异动办理 → 检索学号 → 发起异动（休学，生效日期默认 +7 天）→ 提交（toast「异动单 STC… 已提交，状态：待处理」，POST 200）→ 刷新页面，台账仍 0 条。
- 关键请求/响应：`GET /api/edu/students/{id}/status-changes` → 200，`{items:[{changeId, changeNo:"STC20261221000002", approvalStatus:"PENDING", effectiveDate:"2026-12-28"}], total:1}`
- 根因：`web/edu/src/backend.js` 的 `toList()` 只接受数组，后端该接口返回 `{items,total,page,size,pages}` 分页对象 → 列表恒空。次生问题：模板/提交使用 `change.statusChangeId`，后端返回 `changeId`，审批请求会打到 `/status-changes/undefined/approve`。
- 截图：`EDU-06-FAIL.png`

### EDU-07 学期注册批量注册 —— 前端缺陷（注册状态未按目标学期取值，重复注册不可拦）
- 现象：目标学期切到 2026-2027-2 后「可注册」仍等于全部在籍学生数；批量注册成功 2 人后，页面依旧「可注册 2、按钮可用」，可反复重复注册。
- 复现：学期注册 → 勾选「豁免欠费拦截」→ 目标学期选 2026-2027 第 2 学期 → 批量注册（成功 2 人）→ 再次查看，可注册仍 2、`批量注册（2）` 未禁用。
- 关键请求/响应：`GET /api/edu/students?size=…`（页面预览用）条目中 `registrationStatus` 取自**最新学期快照**（`edu_student_status`），不含目标学期维度；`GET /api/edu/students/{id}/status` 返回 `registrationStatus:"REGISTERED"`（学期 2026-2027-1）。后端 students list 亦无 `term` 参数。
- 结论：页面「可注册」判定与目标学期脱节（写入 2026-2027-2 快照，但预览仍读 2026-2027-1 快照），重复注册无任何提示/禁用。
- 截图：`EDU-07-FAIL.png`

### EDU-13 退费申请与审批 —— 权限配置缺陷（审批接口 403，退回登记不可达）
- 现象：退费单提交、超额试算拦截均正常；点击「审批 → 批准 → 提交审批」后弹窗报错且不关闭，无「确认退回」入口。
- 复现：收费台缴费 2000 后 → 退费与审批 → 发起退费 → 计算方式「人工核定」99999 → 试算被拦（409「退费金额不得超过可退金额」）→ 改为 500 → 试算 2000 基数/应退 500 → 提交退费单（待审批）→ 审批 → 提交审批。
- 关键请求/响应：`POST /api/fin/education/refunds/RFD20261221000002/approve` → 403 `{"code":"FL240421","message":"无收费/退费权限或越权访问"}`
- 结论：platformadmin（316 项权限，可做教务/收费）缺少退费审批权限点（或前端用错权限位），审批链路在本环境不可完成。
- 截图：`EDU-13-FAIL.png`

## 通过用例中顺带发现的缺陷（未导致该用例失败，但影响功能/文案）

1. **收费项目主键字段不一致（前端缺陷）**：`backend.js#toFeeItem` 未做键映射，FIN 返回 `feeItemId`，前端通用 `item.itemId`。表现为：招生计划「收费项目」下拉有选项但选中值为空、提交报「请填写：feeStandardItemId」（首次执行必现）。学期出账「勾选收费项目」同样取到 undefined → 提交的 `feeItemIds` 为 `null`；本脚本运行中 UI 出账一度「目标 1 人/成功 0 人/失败 1 人」。截图 `EDU-01-masterdata-empty.png`、`EDU-11.png`。
2. **账单视图字段缺失（契约缺陷）**：`TuitionService#billView` 无 `studentName`、`arrearsAmount`，而账单管理「学生」「欠费」列与收费台「待收/欠费」判定都用这两个字段 → 页面列恒空、待收账单筛选失效。见 `EDU-11.png`、`EDU-12.png`。
3. **在线确认录取必失败（前端缺陷）**：缴费确认弹窗默认提交 `{}`，后端强制「线下缴费人工确认必须提供 manualPaymentNo」（422 FL220601）；弹窗未提示必填、未禁用在线通道。勾选线下凭证后才可确认。见 `EDU-03.png`。
4. **学期出账批次号（前端缺陷）**：输入框标注「留空自动生成」，但后端 `batchNo` 必填，留空提交直接 400。见 `EDU-11.png`。
5. **退款去向枚举不一致（前端缺陷）**：退费弹窗「原路退回」值为 `ORIGINAL`，后端 `PAYMENT_CHANNELS` 只接受 CASH/POS/BANK_TRANSFER/AGGREGATE/BATCH_DEDUCT/OTHER，默认选项提交必被拒。
6. **教师/教学班无法经 UI 建立（主数据缺失 + 后端强校验）**：`POST /api/edu/academic/classes` 对 TEACHING 班强制 `teacherId`（且需已审批 `teachingPlanId`），而教师下拉只能从既有排课反推 → 空环境下教学班/排课无法自举（本脚本用契约接口补教学计划+教学班+对照排课，再用 UI 验证冲突拦截）。
7. **课程库/班级页依赖记录反推院系**：`CoursesView` 只 absorb 课程记录，空库时「开课院系」下拉为空，课程无法经 UI 新建（EDU-08 的“新建”实际由契约接口补齐，重复编码拦截经 UI 与接口双重验证通过）。

## 缺陷分类统计

| 分类 | 条数 | 说明 |
| --- | --- | --- |
| 前端缺陷 | 6 | EDU-06（toList 契约）、EDU-07（注册状态不按学期）、在线确认无提示、出账批次号文案、退款去向 ORIGINAL、收费项目 itemId 字段、账单展示字段缺失（含跨页主数据缺失） |
| 后端缺陷 | 0 | 冲突检测、名额、幂等等接口行为均符合预期 |
| 功能未实现 / 契约缺失 | 2 | 缺 `/api/edu/meta/**` 主数据接口 + 工作台未透传组织主数据（阻塞首条数据自举）；students list 无 term 维度注册状态契约 |
| 权限配置缺陷 | 1 | EDU-13 退费审批 403 FL240421 |

## 各用例一句话结论

- EDU-01 PASS（UI 新建并发布春季计划；空库首建被主数据缺失阻塞，见上）
- EDU-02 PASS（代录报名→审核通过，报名总数 0→1）
- EDU-03 PASS（批量录取 1 人→已发放→线下凭证确认已接受；重复确认按钮隐藏、接口幂等 acceptedCount 不增；在线确认 422）
- EDU-04 PASS（报到生成学号 2026CS0100000001，花名册可见；重复报到幂等，学籍数仍 1）
- EDU-05 PASS（校区选项 1、在籍命中 1、退学空态文案正确、重置恢复）
- EDU-06 FAIL（异动台账恒空 → 无法审批）
- EDU-07 FAIL（跨学期注册判定失效、重复注册不拦）
- EDU-08 PASS（课程存在、重复编码 400「课程编码已存在：CS101」）
- EDU-09 PASS（班级创建、名单 0→1 人）
- EDU-10 PASS（冲突预检返回明细，提交 409「排课冲突，已拒绝写入」，排课数不变）
- EDU-11 PASS（UI 出账成功 1 人、账单应收 6000，与收费项目一致）
- EDU-12 PASS（收费台部分收款 2000 → PARTIALLY_PAID、应收余额 4000）
- EDU-13 FAIL（退费审批 403，退回登记不可达）
