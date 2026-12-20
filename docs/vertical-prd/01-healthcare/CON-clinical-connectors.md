# CON · 临床连接器契约（HIS / LIS / PACS / 医保）

> 模块：连接器（不计入 56 个业务模块）｜平台：`fl-mid-ipaas` + `fl-ipaas-worker-*`｜优先级：P0（框架）/ P1（LIS、PACS）
> 上游：`industry-matrix/05-suite-factory-connector.md` §5、`03-extension-architecture.md` §2.3｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> **红线**：LIS/PACS **不自建**。本地只保留申请、结果索引与报告元数据，检验仪器驱动、质控、DICOM 影像处理与存储一律由第三方系统承担。

---

## 1. 边界与原则

| 原则 | 说明 |
| --- | --- |
| 连接器不持 SoR | `plt_connector*` 只存注册、绑定、映射与同步状态；业务单据 SoR 在 CLN/FIN 或第三方系统 |
| 不复制业务逻辑 | 不在连接器里做计价、结算、诊断、报告结论 |
| 幂等优先 | 每条回写必须有业务幂等键；重复回写返回首次结果 |
| 可离线降级 | 连接器不可用时，主链（挂号→就诊→收费）继续；检验/影像结果允许手工补录 |
| 最小本地化 | 本地只建 `cln_lis_request`、`cln_lis_result`、`cln_pacs_study`、`cln_pacs_report` 四个索引表 |
| 数据不出域 | 患者数据不落连接器日志明文；报文摘要脱敏；私有化部署离线 Worker |

### 1.1 不自建清单（售前必须明确）

- 不做检验仪器驱动（ASTM/HL7 仪器直连由 LIS 厂商负责）。
- 不做检验质控、危急值规则引擎（只接收并转发危急值）。
- 不做 DICOM 影像接收/存储/后处理/三维重建。
- 不做影像诊断工作站。
- 不做医保政策引擎（只做目录映射与报文适配）。

---

## 2. 连接器目录

| code | 系统 | 协议 | 方向 | 认证级别 | 能力 | 幂等键 |
| --- | --- | --- | --- | --- | --- | --- |
| `his-generic` | 医院信息系统 | HL7v2 / HTTP / WebService | 双向 | C2 | 患者、挂号、收费回写、医嘱回写 | `patient_no + his_visit_no` |
| `lis-generic` | 第三方 LIS | HL7v2 / HTTP | 双向 | C2 | 检验申请、标本状态、结果、危急值 | `specimen_no + result_no` |
| `pacs-dicom` | 第三方 PACS/RIS | DICOM / DICOMweb / HTTP | 双向 | C2 | 检查申请、影像索引、报告 | `study_instance_uid` |
| `insurance-platform` | 医保平台 | HTTP / 文件 | 双向 | C3 | 目录、试算、结算、申报、回款 | `settlement_no` / `claim_no` |
| `e-invoice` | 电子票据 | HTTP | 双向 | C2 | 开票、查验、红冲 | `charge_no + invoice_type` |

### 2.1 连接器契约模板

```yaml
code: lis-generic
version: 1.5.0
system: 第三方 LIS
protocol: HL7v2 / HTTP
direction: bidirectional
auth: { type: oauth2, scopes: [lab.read, lab.write] }
endpoints: { base_url: "https://lis.example.com" }
mapping: { canonical: cln_lis_result, rules: mapping/lis-result.yaml }
schedule: { mode: webhook, interval: 60s }
idempotency: { key: "specimen_no + result_no" }
retry: { max_attempts: 5, backoff: exponential }
dlq: { enabled: true, replay: true }
rate_limit: { qps: 50 }
observability: { metrics: [success_rate, lag_seconds, error_topn] }
data_classification: PHI
```

---

## 3. 流程

### 3.1 检验（LIS）

```
CLN-V03 医嘱(LAB) --order.created--> 连接器映射为检验申请 --> LIS
LIS 采样/上机/审核 --webhook 结果--> 连接器校验/映射 --> POST /api/cln/lis/results
CLN 更新医嘱为 EXECUTED，结果索引写入 cln_lis_result，危急值触发事件与通知
```

1. 申请推送失败：连接器重试 5 次后进 DLQ，医嘱保持 `SUBMITTED`，医技可在 CLN 手工登记「已接收」。
2. 结果回写：必须携带 `specimenNo`、`resultNo`、`patientId`（或 `visitId`）、`items[]`、`reportedAt`、`criticalFlag`。
3. 危急值：`criticalFlag=true` 时，CLN 必须发布 `fl.cln.lis.critical.raised.v1` 并通知接诊医生；通知失败需电话兜底并登记。
4. 结果修改：LIS 更正结果以新 `resultNo` 回写，CLN 保留历史版本，不覆盖原结果。

### 3.2 影像（PACS/RIS）

```
CLN-V03 医嘱(EXAM) --order.created--> RIS 申请 --> PACS
PACS 检查完成 --webhook--> POST /api/cln/pacs/studies (索引)
报告发布 --> POST /api/cln/pacs/reports --> 病历附件（只读链接）
```

1. 本地只存 `study_instance_uid`、检查号、检查时间、报告状态与报告链接；**不存影像文件**。
2. 调阅：CLN 生成一次性签名链接跳转 PACS Viewer；无 PACS 时只显示「报告未就绪」。
3. 报告更正：新版本号回写，保留旧版本。

### 3.3 HIS 回写

1. 建档、挂号、收费、医嘱签名后，按客户约定回写 HIS（避免双写冲突，需明确以谁为 SoR）。
2. `BOUNDARY` 模式下 HIS 为 SoR，CLN 只读同步患者与挂号，不回写。
3. 回写失败：进入 DLQ，页面标记「未回写」，支持手工重放。

### 3.4 医保

见 [FIN-V01b](FIN-V01b-insurance-settlement.md) §3；连接器只做报文适配与文件解析，结算金额以平台返回为准。

---

## 4. 回调 API（连接器 → CLN）

| 方法 | 路径 | 鉴权 | 幂等键 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/api/cln/lis/results` | 服务间 mTLS + 服务令牌 | `specimenNo + resultNo` | 检验结果回写 |
| POST | `/api/cln/lis/specimens` | 同上 | `specimenNo` | 标本状态（采样/接收/退回） |
| POST | `/api/cln/pacs/studies` | 同上 | `studyInstanceUid` | 影像检查索引 |
| POST | `/api/cln/pacs/reports` | 同上 | `studyInstanceUid + reportVersion` | 影像报告 |
| POST | `/api/cln/his/patients` | 同上 | `hisPatientNo` | HIS 患者同步（BOUNDARY 模式） |

### 4.1 检验结果请求

```json
{
  "specimenNo": "SP20261220001", "resultNo": "R20261220001",
  "patientId": "pat_01J9...", "visitId": "vis_01J9...", "orderId": "ord_01J9...",
  "reportedAt": "2026-12-20T03:12:00Z", "criticalFlag": false,
  "items": [ { "code": "WBC", "name": "白细胞", "value": "6.2", "unit": "10^9/L", "refRange": "3.5-9.5", "abnormalFlag": "N" } ]
}
```

响应：`{ "accepted": true, "resultId": "lrs_...", "orderStatus": "EXECUTED", "duplicated": false }`

### 4.2 错误码（连接器回调）

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL210141` | 400 | 报文结构/必填字段非法 |
| `FL210241` | 409 | 重复回写且内容不一致（需人工裁决） |
| `FL210441` | 403 | 连接器未绑定/凭据无效 |
| `FL210541` | 404 | 关联患者/就诊/医嘱不存在 |
| `FL210641` | 422 | 结果与申请不匹配（项目/标本） |
| `FL210741` | 503 | CLN 内部依赖不可用（可重试） |

> 平台级连接器错误沿用 `FL110xxx`（见 `industry-matrix/05` §3.4），本节只定义临床回写业务错误。

---

## 5. 领域事件

| 事件 | 触发 | payload | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.cln.lis.result.ready.v1` | 检验结果入库 | `resultId`、`orderId`、`visitId`、`patientId`、`resultNo`、`criticalFlag`、`revision` | 医生站、病历、BI | 蓝图已列 |
| `fl.cln.lis.critical.raised.v1` | 危急值 | `resultId`、`visitId`、`patientId`、`criticalItems[]`、`reportedAt`、`revision` | 医生站、消息中心、质控 | 蓝图已列 |
| `fl.cln.pacs.study.indexed.v1` | 影像索引 | `studyId`、`studyInstanceUid`、`visitId`、`modality`、`revision` | 医生站、病历 | 蓝图已列 |
| `fl.cln.pacs.report.released.v1` | 报告发布 | `reportId`、`studyId`、`visitId`、`reportVersion`、`revision` | 医生站、病历 | 蓝图已列 |
| `fl.platform.connector.bound.v1` | 绑定成功 | 平台事件（含 `connectorCode`、`tenantId`） | 套件工厂、运维 | 蓝图已列 |
| `fl.platform.sync.failed.v1` | 同步失败 | 平台事件（含 `connectorCode`、`errorCode`、`deadLetterId`） | 运维、实施 | 蓝图已列 |

PHI 规则：事件不含检验数值明细与报告正文，只带标识与状态；医生站按权限回查详情。

---

## 6. 页面清单

| page_id | 标题 | 路由 | 权限 | 说明 |
| --- | --- | --- | --- | --- |
| `connector_binding` | 连接器绑定 | 管理端 `/admin/integration/connectors` | `TENANT_ADMIN` | 选择连接器、填写凭据、测试连通 |
| `connector_monitor` | 同步监控 | `/admin/integration/monitor` | `TENANT_ADMIN` | 成功率、延迟、错误 Top N、DLQ 重放 |
| `lis_manual_entry` | 检验结果补录 | `/apps/cln?tab=lis&lv=manual` | `cln:lis:write` | 连接器不可用时手工录入 |
| `pacs_status` | 影像状态 | `/apps/cln?tab=pacs` | `cln:pacs:read` | 检查申请与报告状态、调阅链接 |

---

## 7. 验收标准

| # | 场景 | 期望 |
| --- | --- | --- |
| C1 | LIS 正常回写 1000 条结果 | 成功率 ≥ 99%，医嘱状态正确，重复回写不产生重复结果 |
| C2 | 危急值回写 | 100% 触发事件与通知，通知失败有电话兜底记录 |
| C3 | LIS 断连 30 分钟 | 主链不受影响；恢复后自动补传，结果不丢 |
| C4 | 同一结果重复推送 10 次 | 仅一条结果，响应 `duplicated=true` |
| C5 | PACS 报告更正 | 新版本入库，旧版本可查，病历引用最新版 |
| C6 | 连接器凭据错误 | `FL210441`，不泄露内部细节，告警可见 |
| C7 | 私有化无外网 | 连接器不安装时菜单隐藏，手工补录可用 |
| C8 | 报文含患者证件号 | 日志与事件中均脱敏，审计可查访问记录 |

---

## 8. 依赖与部署

| 项 | 说明 |
| --- | --- |
| 平台 | `fl-mid-ipaas`（注册/绑定/映射/同步/监控）、`PLT-V04` 连接器框架 |
| 部署 | `fl-ipaas-worker-his`、`fl-ipaas-worker-lis`、`fl-ipaas-worker-pacs`、`fl-ipaas-worker-insurance` |
| 网络 | 出站白名单 + mTLS；私有化离线 Worker |
| 套件 | `healthcare` 的 `connectors[]` 声明；`BIND_CONNECTORS` 步骤失败可跳过但能力降级 |
| 认证 | C2 才能用于生产闭环；医保 C3（读写 + 回放 + 对账） |
| 监控 | 成功率、延迟、错误 Top N、DLQ 数量；连续 7 天错误率 > 5% 自动降级并告警 |
