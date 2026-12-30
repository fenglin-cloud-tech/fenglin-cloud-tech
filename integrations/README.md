# integrations/ —— 第三方系统集成

## 定位

沉淀丰麟云枢与外部系统（协同办公、ERP、银行、税务、电子签、身份源、行业设备等）的集成方案、契约样例与联调记录。
面向交付与实施团队，回答「接什么、怎么接、字段怎么映射、失败怎么补偿」。

## 边界

- 运行时连接器、Webhook、字段映射与死信重试的实现仍在 `backend/platform/integration`（`adapter` / `mapping` / `webhook` / `deadletter` 等子包），本目录**不复制实现代码**。
- 集成产生的领域事件契约归 `ecosystem/contracts/events/`，接口契约归 `ecosystem/contracts/openapi/`。
- 不允许在本目录存放任何真实第三方凭据；凭据通过 `config/env/.env.example` 的变量名占位，实际值由部署注入。

## 规划目录

```
integrations/
├── connectors/
│   ├── dingtalk/        # 钉钉（组织同步、消息、审批）
│   ├── wecom/           # 企业微信
│   ├── feishu/          # 飞书
│   ├── bank/            # 银行代发与回单
│   ├── tax/             # 税务/发票查验
│   └── esign/           # 电子签
└── templates/           # 集成方案模板（目标系统、字段映射、错误码、补偿策略）
```

每个连接器目录建议包含：`README.md`（接入步骤与限流约束）、`mapping.md`（字段映射）、`samples/`（请求响应样例，脱敏）。

## 当前状态

本分支仅建立目录与边界约定；现有连接器平台能力见 `backend/platform/integration` 与 `docs/design/03-跨域链路与事件契约.md`。
