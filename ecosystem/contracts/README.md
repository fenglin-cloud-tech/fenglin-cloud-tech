# 契约基线（P0）

本目录是丰麟云枢对外/对内 API 契约的唯一基线，代码实现必须与契约一致。

| 文件 | 说明 |
| --- | --- |
| `openapi/platform.yaml` | 身份、租户、权限、审计接口 |
| `openapi/expense.yaml` | 示例业务域「丰麟云财务·费用报销」 |
| `openapi/eam.yaml` | 丰麟云资产·固定资产（FL-EAM-01） |
| `openapi/grc.yaml` | 丰麟云合同·合同全生命周期（FL-GRC-01） |
| `openapi/oac.yaml` | 丰麟云协同·协同办公（FL-OAC-01） |

## 规则

1. 契约以 OpenAPI 3.1 描述，`info.version` 与服务版本同步（P0 为 0.1.0）。
2. 新增字段允许；删除字段、改类型、改语义视为破坏性变更，必须升主版本并在至少 6 个月内双版本并行。
3. 所有接口统一响应体 `{ code, message, requestId, data }`，错误码 6 位（`FL` + 模块 + 类别 + 序号）。
4. 受保护接口使用 `Authorization: Bearer <JWT>`；租户由令牌 `tid` 派生，客户端不得自行传入。
5. 后续接入 CI 的契约校验（Spectral / Redocly + 消费者契约测试），当前为人工评审基线。
