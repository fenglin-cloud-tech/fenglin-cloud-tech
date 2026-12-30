# packages/ —— 跨端共享包

## 定位

存放可被多个前端产物（管理端、工作台、业务微应用）或后端服务复用的共享包，以 npm workspace / Maven 模块方式发布，避免复制粘贴。

## 与 `frontend/shared` 的区别

| 目录 | 性质 | 说明 |
| --- | --- | --- |
| `frontend/shared` | 现有前端共享源码 | 直接被各微应用相对引用（如 `suite-catalog.js`），随前端构建产出 |
| `packages/` | 版本化共享包 | 独立版本、独立发布、有明确 API 边界，供前端与外部复用 |

当 `frontend/shared` 中某段逻辑需要在多个仓库或对外复用时，迁移为 `packages/` 下的独立包，并在原处保留再导出以免一次性破坏引用。

## 规划目录

```
packages/
├── ui/            # 设计体系组件库（与 docs/delivery/global/05-UIUX设计规范.md 对齐）
├── contracts/     # 由 ecosystem/contracts 生成的类型定义与常量
└── utils/         # 通用工具（日期、金额、脱敏、租户上下文）
```

## 约定

- 包名统一 `@fenglin/<name>`，私有包 `private: true`，不发布到公网 registry。
- 新增包必须登记到根 `package.json` 的 `workspaces`，并补齐 `README.md`、`package.json`、变更记录。
- 不得在共享包内直接请求后端接口；接口访问由各应用适配层负责（保持「契约 ↔ 适配层 ↔ 视图」分层）。

## 当前状态

本分支仅建立目录与边界约定，尚无共享包实现；现有共享源码仍在 `frontend/shared`。
