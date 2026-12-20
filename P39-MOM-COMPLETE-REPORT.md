# P2 批次一制造闭环合并报告（P39）

## 1. 合并结论

| 项 | 内容 |
| --- | --- |
| 基线 | `9a99c8e`（`mom-plan-complete`，P36 工艺与 BOM / 生产计划与排程） |
| 后端分支 | `mom2-backend` = `d075ce5`（车间执行 / 质量管理 / 设备与 TPM 后端） |
| 前端分支 | `mom2-frontend` = `5a03dc5`（三单元页签与适配层） |
| 工作分支 | `mom-complete` → `p2-batch1-manufacturing` |
| 合并方式 | `git merge --no-ff` 依次合入后端、前端，**无文本冲突**（两侧文件集不相交：后端仅 `domains/mom`、`platform/iam`、`ecosystem/contracts`、`scripts`、`docs`；前端仅 `web/`），合并结果经 `git diff` 校验为两侧并集 |
| 契约修正 | 前端适配层路径/字段/枚举与 `mom.yaml` 分叉，按「后端契约优先、视图模型不变」最小修正（见第 3 节），未改任何业务逻辑 |
| 分支与标签 | `p2-batch1-manufacturing`（提交后打同名 tag），未 push |

## 2. 冲突与合并处理

1. 两次合并均为 **clean merge**，无 `<<<<<<<` 冲突标记，无需人工取舍业务逻辑。
2. 合并后仍存在 **语义级契约不一致**：前端 `web/mom-app` 的车间执行 / 质量 / 设备适配层按占位路径（如 `/api/mom/execution/dispatches`、`/api/mom/quality/ncrs/*/eightd`）与自定义字段实现，真实后端已发布 34 个 `/api/mom/**` 路径与 49 个 schema。若仅做文本合并，三单元在真实模式下全量 404。
3. 处理原则：以 `ecosystem/contracts/openapi/mom.yaml` 为唯一事实来源，重写 `api.js` 三单元的 real 分支路径与请求体、`backend.js` 响应适配字段，**保留 mock 传输层与视图模型**，因此 35 个前端单测无需改写即通过。

## 3. 契约修正清单（最小修正）

| 能力 | 原前端 | 真实契约 | 修正要点 |
| --- | --- | --- | --- |
| 派工 | `/execution/dispatches`、`/{id}/dispatch` | `GET/POST /dispatches` | 无「待派工」单据：由 `RELEASED/IN_PROGRESS` 工单的已发布工艺工序推导虚拟待派工行（`id=orderId:operationSeq`），派工时按工序工作中心解析首个工位、按班组名匹配 `teamId`，`remark` 记班次 |
| 报工 | `/execution/reports`、`workHours` | `POST /production-reports`、`laborMinutes` | 界面小时 ×60 → 分钟；`defectReason` 透传 |
| 条码 | `/execution/barcodes` | `/barcodes` | 契约无 keyword/status 参数，客户端过滤；`ACTIVE/VOID ↔ CREATED/HOLD` |
| 在制 | `/execution/wip` | `/wip` | 契约按「工单+工序」汇总无工序名，按 `工序 N` 展示；`WIP/COMPLETED ↔ IN_PROGRESS/DONE` |
| 安灯 | `/execution/andons`、`/ack` | `/andon-calls`、`/respond`、`/resolve` | `HIGH/MEDIUM/LOW ↔ L1/L2/L3`、`ACK/CLOSED ↔ RESPONDED/RESOLVED`、`callNo` |
| 看板 | `/execution/dashboard` | 同路径 | 契约按工单汇总，视图工作中心表改按工单行展示 |
| 检验 | `/quality/inspections`、`/{id}/judge` | `/inspections` | `inspectionType` 中文标签 ↔ `IQC/IPQC/OQC`；判定取 `result`；judge 改为按原单要素新建已完成单 |
| 抽样 | `/quality/sampling-plans` | `/sampling-plans` | `lotSizeMin/Max`、`acceptQty/rejectQty`、`planNo` |
| NCR/8D | `/quality/ncrs`、`/{id}/eightd` | `/ncrs`、`/8d-reports` | 8D 独立接口按 `ncrId` 关联，`d1~d8_content` 映射为步骤；D8 提交即关闭 |
| 追溯 | `/quality/trace`、`/trace/batches` | `/traceability` | 事件流扁平行聚合为批次 + 工序/物料/检验；批次清单由事件 `batchNo` 去重 |
| SPC | `/quality/spc`、`/spc/{key}` | `/spc/samples` | 子组样本按 `itemName` 聚合控制图，`null` 规格限避免 0 值污染 |
| 设备台账 | `/equipment/assets` | `/equipment` | `equipmentNo→code`、`equipmentType→category`、`commissionedDate→commissionedAt` |
| 点检保养 | `/equipment/maintenance`、`/{id}/execute` | `/equipment-check-plans`、`/equipment-check-tasks/{id}/execute` | 取计划 PENDING 任务执行，无任务先生成；`items` 分号串 → 检查项数组 |
| 维修 | `/equipment/repairs`、`/{id}/close` | `/maintenance-orders`、`/start`、`/complete` | 完工前自动开工；`priority ↔ level`、`faultDesc/remark` |
| 备件 | `/equipment/spares`、`/spare-issues` | `/spare-part-issues` | 备件主数据在 SCM，制造域只读领用记录 |
| 停机 | `/equipment/downtime` | `/equipment-downtimes` | `UNPLANNED/PLANNED/SETUP/IDLE` ↔ 视图原因；按 `reasonCode` 细分展示 |
| OEE | `/equipment/oee` | `/equipment/oee?equipmentId=` | 逐台查询 7 天窗口后聚合，`ratio()` 归一百分比 |
| 时间 | ISO 字符串直接截断 | UTC → 本地 | 适配层统一 `localMoment()`；停机登记按本地时间提交，避免 ±8 小时错位 |
| 权限 | 动作统一挂 `*:write` | `execution:report`、`quality:inspect`、`equipment:maintain` | 新增 3 个权限常量，动作闸门改为「专用权限或写权限」同时放行，后端最终判定 |
| 停机入口 | 视图只读 | 契约有 `POST /equipment-downtimes` | `OeeView` 新增「登记停机」弹窗（设备/原因/时长/说明），落库后刷新 OEE |

## 4. 测试与联调结果

| 项 | 结果 |
| --- | --- |
| `mvn -B test` | **450 通过 / 0 失败**（`fl-biz-mom` 30 个，13 个测试类） |
| `npm install` | 成功（workspaces 依赖就绪） |
| `npm run build` | 成功：`workbench` 196 KB、`mom-app` 788 KB（gzip 177 KB） |
| `npm test -w @fl/workbench` | **42 通过** |
| `npm test -w @fl/mom-app` | **35 通过** |
| `scripts/smoke-test.py`（H2） | **354 项断言通过 / 0 失败** |
| `scripts/smoke-test.py`（postgres profile） | **354 项断言通过 / 0 失败** |
| 端口覆盖 | 本机 8087/8088 被预览代理占用，使用 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` |
| 本地库重建 | 新迁移 `V4/V5` 早于已应用的 `V100`，旧库启动报 Flyway 乱序；重建 16 个 `fl_*` 库后 `V1~V5`、`V100/V101` 全部成功（21 张新表 + RLS） |
| 冒烟脚本修正 | `subscribedAppCount`/`subscribedCount`/`items` 仍断言 35/2/37，新增 3 个制造应用后应 38/2/40，已修正 |

## 5. 真实浏览器制造闭环（Chrome + CDP，postgres profile）

- 计划链：新建并确认 `MPS-2026-0004`（FG-CTRL-CAB 10 台）→ 执行 MRP（毛/净需求 + 计划订单）→ APS 重新排程 `APS-2026-0003`（3 工作中心 5 任务）→ 下达 `WO-2026-0002`。
- 执行链：派工 `WO-2026-0002/10` → `mom_dispatch` `DSP-2026-0004`（`DISPATCHED`，王海，`wst_demo_cut_01`）→ 报工 96/4、8 小时 → `RPT-2026-0003`（480 分钟），派工单 `COMPLETED`；另报工 `WO-2026-0001/20` 18/2、3.5 小时 → `RPT-2026-0004`（210 分钟，`DIMENSION`）。
- 质量链：发起 `NCR-2026-0003`（4 件，批次 `FG-CTRL-CAB-B20261218`）→ 推进 8D 并落库 `8D-2026-0003`（D1 内容写入，D8 后 `CLOSED`）→ 批次追溯显示 `PRODUCE/INSPECT` 事件与关联检验 `QC-2026-0002 FAIL` → SPC `柜体尺寸` X̄-R 图（3 子组、1 越限点）。
- 设备链：执行点检 `CK-2026-0001` → `CT-2026-0001 DONE/OK`（到期 12-25）→ 执行保养 `MT-2026-0001` → `CT-2026-0003 DONE/OK`（到期 2027-01-24）→ 登记停机 45 分钟（EQ-CUT-01）与 20 分钟（EQ-QC-01）→ OEE：停机 285 分钟、可用率 97.2%、性能率 32.7%、质量率 30.0%、综合 **27.0%**。
- 全部请求走 `/api/mom/**`（工作台 5173 → 网关 8080 → `fl-biz-mom` 8098），页面右上角显示「真实接口」；`fl_mom` 落库逐项核对通过。

## 6. 已知缺口

见 README 第 14.6 节（10 条）：虚拟待派工与工位自动匹配、8D 阶段不可增量更新、检验单无待判定态、计划订单转工单无前端入口、设备关键度/MTBF 无契约字段、备件主数据在 SCM、安灯无工单/设备关联、条码/在制/看板只读、停机原因无字典、冒烟脚本需干净库。

## 7. 交付物

| 类型 | 路径 |
| --- | --- |
| 代码分支 | `p2-batch1-manufacturing`（= `mom-complete` HEAD，未 push） |
| 标签 | `p2-batch1-manufacturing` |
| bundle | `/trae/shared/agv2_6eba78b2a733e643e501f7f33732cc228b3de7e1/p39-mom-complete/fenglin-cloud-hub-p39-mom-complete.bundle` |
| patch（基于 `9a99c8e`） | `/trae/shared/agv2_6eba78b2a733e643e501f7f33732cc228b3de7e1/p39-mom-complete/p2-batch1-manufacturing-on-9a99c8e.patch` |
| 本报告 | 仓库根 `P39-MOM-COMPLETE-REPORT.md`，同份复制到共享目录 |
