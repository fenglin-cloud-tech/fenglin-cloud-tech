# COL-07 二期 · 实时协同编辑最小闭环验证记录

日期：2026-12-02
范围：两个浏览器会话实时同步、刷新后内容仍在、详情接口读到最新正文；落库复用现有 `content_cipher`，不新增表。

## 一、实现内容

### 1. 后端（collab-service）

- `POST /api/collab/v1/docs/{docId}/rt-ticket`
  - 复用文档数据权限：`EDIT/MANAGE → EDITOR`，`READ/COMMENT → VIEWER`。
  - 富文本（`RICH_JSON`）本轮降级为 `VIEWER`，`reason=RICH_FORMAT`，避免把富文本拍平成纯文本。
  - 票据 5 分钟内可复用，支持断线重连；HMAC-SHA256 签名，密钥独立于数据加密密钥。
- `POST /internal/v1/collab/docs/{docId}/rt/load`（内部接口）
  - 由 collab-rt 使用共享内部 token 调用，租户/用户来自已验签票据。
  - 读取现有加密正文并解密返回；纯文本文档由 collab-rt 惰性物化为 Yjs 初始 state。
- `POST /internal/v1/collab/docs/{docId}/rt/save`（内部接口）
  - 防抖写回：整体覆盖 `content_cipher`，`current_version + 1`，按现有粒度写一条 `AUTO` 版本。
  - 仍按票据用户复核 `EDIT` 权限；空正文可以真正清空（新增 `overwriteContent`，不做 `COALESCE`）。
- 保留原有 Java presence WebSocket 通道，未改动其协议。

### 2. Node 服务（backend/collab-rt）

- Hocuspocus + Yjs，独立进程，默认监听 `18120`。
- 不直连数据库、不持有数据加密密钥；只验签 rt-ticket，并通过内部 HTTP 访问 collab-service。
- `VIEWER` 连接由 Hocuspocus `connection.readOnly` 强制只读。
- `onLoadDocument`：从 collab-service 取纯文本，按行转换成 Tiptap 使用的 `Y.XmlFragment('default')`。
- `onStoreDocument`：防抖 1s（最长 3s）把 Yjs 内容还原为纯文本并写回。
- 网关新增 `fenglin-collab-rt-ws` 路由（`/ws/collab/v1/rt`，`order: -1`）。

### 3. 前端（portal-ui）

- 新增 `CollabPlainEditor.vue`：Tiptap + `@tiptap/extension-collaboration` + `@hocuspocus/provider` + Yjs。
- 文档详情抽屉中，纯文本走协同编辑器；显示连接状态、EDITOR/VIEWER、在线人数、自动保存提示。
- 富文本文档保持原有只读/整篇编辑链路不变。
- 协同模式下隐藏旧的正文保存按钮，避免用旧正文覆盖实时协作结果；标题在协同模式下只读。

## 二、真实环境启动

基础设施：本地 PostgreSQL、Redis（已有容器）。
Java：iam(18082)、auth(18081)、tenant(18083)、collab-service(18096)、gateway(18080)，dev profile。
Node：`cd backend/collab-rt && npm start`（18120）。
前端：`corepack pnpm --filter @fenglin/portal-ui dev --host 127.0.0.1`（5174）。
本地默认密钥（dev profile）：`FENGLIN_RT_TICKET_SECRET=fenglin-local-dev-rt-ticket-secret`、`FENGLIN_RT_INTERNAL_TOKEN=fenglin-local-dev-rt-internal-token`。

## 三、验证结果

测试文档：`333b95d5-75bc-446f-a04a-a75920b37bb2`（COL-07 实时协同验证，纯文本）。
工具：Playwright（headless Chromium），两个独立 BrowserContext，同一账号 admin 两个会话，从真实登录页进入文档详情。

| 检查项 | 结果 |
| --- | --- |
| 两个会话均连上实时协同 | PASS |
| A 会话输入，B 会话实时看到 | PASS |
| B 会话输入，A 会话实时看到 | PASS |
| 详情接口返回最新正文 | PASS |
| 刷新后重新打开内容仍在 | PASS |
| 原有 Java presence 仍在线 | PASS（截图显示“在线协同 我 ×2”） |
| 富文本文档降级 VIEWER | PASS（`role=VIEWER, reason=RICH_FORMAT`） |

关键结果（`evidence/e2e-result.json`）：

```json
{
  "checks": {
    "bSawA": true,
    "aSawB": true,
    "persistedBoth": true,
    "reloadKeeps": true
  },
  "persistedVersion": 5,
  "persistedContent": "协同编辑基线\n第二行：两个浏览器会话将同时编辑A端输入-1630B端输入-1640"
}
```

详情接口实测（`evidence/detail-api-after-edit.json`）：

```json
{"code":"0","data":{"doc_id":"333b95d5-75bc-446f-a04a-a75920b37bb2","content_format":"PLAIN","current_version":5,"content":"协同编辑基线\n第二行：两个浏览器会话将同时编辑A端输入-1630B端输入-1640","my_permission":"MANAGE"}}
```

数据库实测：

```text
current_version=5, content_format=PLAIN, content_cipher 非空
collab_document_version: version_no=2..5，均为 AUTO PLAIN
```

截图：

- `evidence/01-both-connected.png`：两个会话打开同一文档，均显示“实时协同已连接”。
- `evidence/02-after-both-edit.png`：A 会话看到 B 的输入，正文同时包含双方内容。
- `evidence/03-b-after-both-edit.png`：B 会话看到 A 的输入。
- `evidence/04-after-reload.png`：A 会话刷新并重新打开，正文仍包含双方输入，版本为 5。

## 四、遗留项

1. 编辑器目前只覆盖纯文本（段落）最小闭环；富文本协同、格式同步、图片/表格等未铺开，富文本暂时降级只读。
2. Yjs state 只保存在 collab-rt 内存中，持久化事实仍是 `content_cipher`；服务重启后按纯文本重新物化，未新增 Yjs 快照表。
3. 每个防抖写回都会生成一条 `AUTO` 版本（沿用现有版本粒度）；未实现 5 分钟/500 次操作级 checkpoint，后续可优化版本密度。
4. `max_concurrent_editors` 已在策略中返回但本轮未强制限流；超限降级 VIEWER 未启用。
5. rt-ticket 单张 5 分钟；前端在每次（重）连接时重新领取，因此断线重连可自动续期；但不会主动断开长连接去换票。
6. 协同会话进行中，旧版 `PUT /api/collab/v1/docs/{docId}` 未被拒绝；当前仅靠前端隐藏入口规避。
7. 协同模式标题只读；标题编辑未纳入协同。
8. 光标/选区在线展示（awareness 光标）未接入，仅显示在线人数。
