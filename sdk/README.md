# sdk/ —— 开放 API SDK

## 定位

面向第三方开发者、ISV 与私有化客户，提供丰麟云枢开放 API 的多语言 SDK、调用示例与版本兼容策略。
SDK 是「开放 API 生态」层的对外交付物，属于丰麟云枢三层架构（微服务中台 + 业务域产品矩阵 + 开放 API 生态）中的生态出口。

## 边界

- 只放客户端 SDK、示例与生成脚本，**不放服务端实现**；服务端能力在 `backend/platform/gateway`（统一入口）与 `backend/platform/integration`（连接器/开放入站）。
- 契约以 `ecosystem/contracts/openapi/*.yaml` 与 `ecosystem/contracts/events/` 为唯一事实来源，SDK 由契约生成或按契约手写，不得自行发明字段。
- 认证、限流、租户上下文由网关统一处理，SDK 只负责携带令牌与租户标识。

## 规划目录

```
sdk/
├── java/        # 服务端/客户端 Java SDK（后续）
├── node/        # Node.js / 浏览器 SDK（后续）
├── python/      # Python SDK（后续）
└── examples/    # 与契约版本对齐的最小可运行示例
```

## 版本策略

- SDK 版本与 OpenAPI 契约版本一一对应，破坏性变更必须升主版本并在 `CHANGELOG.md` 记录。
- 至少保留一个大版本的兼容期；弃用先文档标注、后移除。

## 当前状态

本分支仅建立目录与边界约定，**尚无 SDK 实现**；落地时按上表新增子目录并补充各语言 README。
