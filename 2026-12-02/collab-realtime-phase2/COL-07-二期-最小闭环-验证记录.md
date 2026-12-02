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
   - 状态：富文本与格式同步已由批次 1 关闭；图片/表格已在协同 schema 与富文本工具栏实现，未单独做双会话验证，不属于未实现项。
2. Yjs state 只保存在 collab-rt 内存中，持久化事实仍是 `content_cipher`；服务重启后按纯文本重新物化，未新增 Yjs 快照表。
   - 状态：已由批次 3 关闭（新增状态与增量表，重启可恢复）。
3. 每个防抖写回都会生成一条 `AUTO` 版本（沿用现有版本粒度）；未实现 5 分钟/500 次操作级 checkpoint，后续可优化版本密度。
   - 状态：已由批次 4 关闭（默认 300 秒时间 checkpoint）。
4. `max_concurrent_editors` 已在策略中返回但本轮未强制限流；超限降级 VIEWER 未启用。
   - 状态：已由批次 5 关闭（超限拒绝连接）。
5. rt-ticket 单张 5 分钟；前端在每次（重）连接时重新领取，因此断线重连可自动续期；但不会主动断开长连接去换票。
   - 状态：设计取舍，不改。票据只在 WebSocket 握手时使用，已建立的连接不依赖票据过期；每次（重）连接都会重新领票。
6. 协同会话进行中，旧版 `PUT /api/collab/v1/docs/{docId}` 未被拒绝；当前仅靠前端隐藏入口规避。
   - 状态：已由批次 5 关闭（活跃标记期间返回 409）。
7. 协同模式标题只读；标题编辑未纳入协同。
   - 状态：未实现，本次补齐（见第十节）。
8. 光标/选区在线展示（awareness 光标）未接入，仅显示在线人数。
   - 状态：已由批次 2 关闭。

另：分享页仅同租户只读访问属于产品设计取舍，不在本记录遗留范围内，不改动。

## 五、批次 1 追加：富文本实时协同验证

日期：2026-12-02
范围：`RICH_JSON` 文档进入实时协同，结构化富文本（段落/列表/加粗等）双向同步并写回，不新增表。

### 1. 实现内容

- Node（`backend/collab-rt`）
  - 新增 `src/schema.js`：Tiptap/ProseMirror schema（StarterKit 关闭 history，含 Underline、Link、Image（扩展 fileId/width/height）、Table/Row/Header/Cell）。
  - 新增 `src/richdoc.js`：`RichDoc ↔ ProseMirror` 双向转换。
  - `server.js`：`onLoadDocument` 对 `RICH_JSON` 用 ProseMirror 文档播种 Y.Doc；`onStoreDocument` 按房间格式序列化，富文本写回 `RichDoc` JSON。
- Java（collab-service）
  - `rt-ticket` 不再把富文本降级为 `VIEWER`；`saveRtDocument` 接受文档自身格式并校验，`overwriteContent` 写入真实 `content_format`。
  - `RtSaveRequest(content, contentFormat)`，内部控制器透传格式；格式不一致返回 `STATE_CONFLICT`。
- 前端（portal-ui）
  - 新增 `CollabRichEditor.vue`：Tiptap + Yjs + Hocuspocus 工具栏（标题/加粗/斜体/下划线/列表/引用/代码/表格/图片/链接）。
  - `DocsView`：`PLAIN` 走 `CollabPlainEditor`，`RICH_JSON` 走 `CollabRichEditor`；协同模式下标题只读。

### 2. 验证环境

- Java：iam(18082)、auth(18081)、tenant(18083)、collab-service(18096，重新打包)、gateway(18080)。
- Node：collab-rt(18120，新代码)。
- 前端：portal-ui dev(5174)。
- 依赖：新增 tiptap 2.27.3 相关包及 `y-prosemirror`。

### 3. 验证结果

测试文档：`0caf31fe-5f7f-4b29-a574-c51064e5a9f5`（COL-07 富文本协同验证，`content_format=RICH_JSON`，初值 `current_version=2`）。
工具：Playwright（headless Chromium），两个独立 BrowserContext，同一账号 admin 两个会话。

| 检查项 | 结果 |
| --- | --- |
| 富文本正常进入协同（不再降级 VIEWER） | PASS |
| A 全选加粗，B 端实时看到 `strong` | PASS（B 端 `strong` 数 2） |
| A 输入，B 实时看到 | PASS |
| B 输入，A 实时看到 | PASS |
| 详情接口格式仍为 `RICH_JSON` | PASS |
| 落库内容为 `RichDoc` 结构（含 `blocks` 数组） | PASS |
| 双方文本均持久化 | PASS |
| 刷新重开后内容与格式仍在 | PASS（重载后 `strong` 数 2） |

关键结果（`evidence/b1-rich-e2e-result.json`）：

```json
{
  "contentFormat": "RICH_JSON",
  "bStrong": 2,
  "persistedVersion": 3,
  "persistedIsRichDoc": true,
  "checks": {
    "formatSynced": true,
    "bSawA": true,
    "aSawB": true,
    "persistedRichDoc": true,
    "persistedBoth": true,
    "reloadKeeps": true,
    "reloadFormat": true
  }
}
```

落库内容（详情接口 `content`）：

```json
{"version":1,"blocks":[{"type":"paragraph","runs":[{"text":"富文本协同基线","bold":true}]},{"type":"bullet","level":0,"runs":[{"text":"列表项A端富文本-1700B端富文本-1701","bold":true}]}]}
```

数据库实测：

```text
collab_document: current_version=3, content_format=RICH_JSON, status=DRAFT
collab_document_version: version_no=2..3, version_type=AUTO, content_format=RICH_JSON, editor_id=9101
```

截图：

- `evidence/b1-01-both-connected.png`：两个会话打开富文本文档，均连接成功。
- `evidence/b1-02-after-both-edit.png`：A 会话看到双方文本与加粗格式。
- `evidence/b1-03-b-after-both-edit.png`：B 会话看到双方文本与加粗格式。
- `evidence/b1-04-after-reload.png`：A 刷新重开后正文与加粗格式仍在。

### 4. 本批次结论

- 遗留项 1 中“富文本协同暂不支持”已在本批次关闭；纯文本与富文本均进入实时协同。
- 富文本首次进入房间时由存量 `RichDoc` 惰性物化为 Y.Doc；解析失败按空文档打开并告警。
- 版本密度问题（遗留项 3）仍未处理，批次 4 将按时间 checkpoint 收敛。
- awareness 光标仍未接入（遗留项 8），批次 2 处理。
- 并发上限与活跃协同期旧 PUT 拒绝（遗留项 4/6）批次 5 处理。
- Yjs 快照持久化（遗留项 2）批次 3 处理，需先确认 DDL 方案。

## 六、批次 2 追加：协同光标与在线用户（awareness）

日期：2026-12-02
范围：两个会话可见彼此的彩色光标/选区与在线用户列表；不改后端协议，不新增表。

### 1. 实现内容

- 前端两个协同编辑器（`CollabPlainEditor.vue`、`CollabRichEditor.vue`）接入 `@tiptap/extension-collaboration-cursor@2.27.3`。
- awareness `user` 字段携带 `name` 与随机 `color`（6 色候选），远端光标与标签按用户颜色渲染。
- 顶栏在“在线 N 人”旁展示在线用户列表（彩色圆点 + 用户名），随 awareness `change` 事件实时更新。
- 补充 `.collaboration-cursor__caret` / `.collaboration-cursor__label` 样式。

### 2. 验证结果

工具：Playwright（headless Chromium），两个独立 BrowserContext，同一账号 admin 两个会话，打开富文本文档 `0caf31fe-5f7f-4b29-a574-c51064e5a9f5`。

| 检查项 | 结果 |
| --- | --- |
| A 会话在线人数显示 2 | PASS |
| B 会话在线人数显示 2 | PASS |
| 双方在线用户列表各有 2 个条目 | PASS |
| 两个用户颜色不同 | PASS（`rgb(230,162,60)` / `rgb(245,108,108)`） |
| A 聚焦后 B 看到 A 的彩色光标与名字 | PASS |
| B 聚焦后 A 看到 B 的彩色光标与名字 | PASS |

关键结果（`evidence/b2-awareness-e2e-result.json`）：

```json
{
  "checks": {
    "onlineTwoOnA": true,
    "onlineTwoOnB": true,
    "peerChipsTwoOnA": true,
    "peerChipsTwoOnB": true,
    "coloredPeerDots": true,
    "bSeesACursor": true,
    "aSeesBCursor": true,
    "cursorLabeled": true,
    "cursorColored": true
  }
}
```

截图：

- `evidence/b2-01-a-sees-b-cursor.png`：A 会话中看到 B 的彩色光标。
- `evidence/b2-02-b-sees-a-cursor.png`：B 会话中看到 A 的彩色光标。

### 3. 本批次结论

- 遗留项 8（awareness 光标）已关闭；在线人数、用户列表与远端光标均实时可见。
- 同一账号多开时用户名相同，依靠颜色区分；如需显示“谁在编辑”的更强标识，后续可将会话短标识并入 awareness 用户名。

## 七、批次 4 追加：版本收敛（时间 checkpoint）

日期：2026-12-02
范围：实时协同每次写回仍推进 `current_version`，但仅按时间间隔生成快照版本；不新增表、不改表结构。

### 1. 实现内容

- `DocService.saveRtDocument`：写回后查询最近一条 `collab_document_version.created_at`。
  - 距上次快照 ≥ `fenglin.collab.rt.checkpoint-interval-seconds`（默认 300 秒）或尚无快照时，插入一条 `AUTO` 版本。
  - 间隔内的写回只更新正文与 `current_version`，不插入版本行。
- `DocMapper.latestVersionCreatedAt`：按 `version_no DESC LIMIT 1` 取最近快照毫秒时间。
- 间隔通过配置项覆盖，默认 300 秒，无需改库。

### 2. 验证结果

测试文档：`0caf31fe-5f7f-4b29-a574-c51064e5a9f5`（`RICH_JSON`）。
方式：直接调用内部写回接口；验证时临时将间隔覆盖为 10 秒（默认仍为 300 秒）。

| 检查项 | 结果 |
| --- | --- |
| 连续 4 次写回每次都推进 `current_version` | PASS（3 → 4 → 5 → 6 → 7） |
| 4 次写回只新增 1 条快照 | PASS（新增 `version_no=4`） |
| 间隔前不再新增快照 | PASS（`5/6/7` 无版本行） |
| 超过间隔后再写回新增 1 条快照 | PASS（`version_no=8`） |

关键结果（`evidence/b4-checkpoint-result.json`）：

```json
{
  "before": { "currentVersion": 3, "versions": ["2|AUTO", "3|AUTO"] },
  "burst": { "saves": 4, "currentVersions": [4, 5, 6, 7], "versions": ["2|AUTO", "3|AUTO", "4|AUTO"] },
  "checkpoint": { "version": 8, "afterVersion": 8, "versions": ["2|AUTO", "3|AUTO", "4|AUTO", "8|AUTO"] },
  "checks": {
    "everySaveAdvancesVersion": true,
    "burstAddsSingleSnapshot": true,
    "checkpointAddsSingleSnapshot": true,
    "burstSnapshotIsFirstBurstVersion": true,
    "checkpointSnapshotIsCheckpointVersion": true
  }
}
```

### 3. 本批次结论

- 遗留项 3（每次防抖写回都生成版本）已关闭；版本密度由时间 checkpoint 控制。
- 快照版本号可能不连续（如 4 之后直接 8），版本列表按快照展示，回滚语义不变。
- 手动版本、回滚等既有链路未改动。

## 八、批次 5 追加：并发编辑上限与活跃协同期拒绝旧版 PUT

日期：2026-12-02
范围：`max_concurrent_editors` 在协同侧强制生效；活跃协同期间拒绝旧版整篇 PUT；不新增表。

### 1. 实现内容

- rt-ticket 升级为 v2：`v2:tenant:user:role:docId:exp:limit:jti`，`limit` 随签名票据下发。
  - Java `RtTicketService` 签发与校验同步升级；Node `ticket.js` 只验签并读取 `limit`。
- Node 并发控制：
  - `onAuthenticate` 对 `EDITOR` 按房间维护连接集合，集合大小达到 `limit` 时抛错拒绝连接；`VIEWER` 不占名额。
  - `onDisconnect` / `onDestroyDocument` 清理连接与心跳。
- 活跃会话标记：
  - 新增内部接口 `POST /internal/v1/collab/docs/{docId}/rt/session`，写入 Redis key `collab:rt:active:{tenant}:{docId}`，TTL 默认 90 秒。
  - Node 在房间存在 EDITOR 时每 30 秒续期一次；Redis 不可用时 Java 侧退回旧链路，不阻塞协同写回。
- 旧版 PUT 防护：`DocService.update` 在写入正文前检查活跃标记，命中时返回 `STATE_CONFLICT`。

### 2. 验证结果

测试文档：`0caf31fe-5f7f-4b29-a574-c51064e5a9f5`（`RICH_JSON`）。
方式：临时将文档策略 `max_concurrent_editors` 调为 1，Playwright 两个独立会话打开同一文档；验证后恢复原值 50。

| 检查项 | 结果 |
| --- | --- |
| rt-ticket 载荷携带 limit=1 | PASS（解码 `v2:9001:9101:EDITOR:...:1:...`） |
| 第一个会话以 EDITOR 正常连接 | PASS（在线 1 人） |
| 第二个会话被拒绝 | PASS（显示“实时协同不可用”） |
| Node 记录超限原因 | PASS（`[onAuthenticate] 协同编辑人数已达上限（1）`） |
| 房间内 EDITOR 仍为 1 | PASS |
| 活跃协同期间旧版 PUT 被拒绝 | PASS（HTTP 409，`2000004`） |
| Redis 标记过期后旧版 PUT 恢复可用 | PASS（等待 TTL 后 HTTP 200，版本 12） |
| 验证后策略恢复原值 | PASS（`max_concurrent_editors=50`） |

关键结果（`evidence/b5-concurrency-result.json`）：

```json
{
  "ticketPayload": "v2:9001:9101:EDITOR:0caf31fe-...:1:...",
  "limitRejectLog": "[onAuthenticate] 协同编辑人数已达上限（1），请稍后重试",
  "putWhileActive": { "status": 409, "code": "2000004", "message": "文档正在实时协同编辑中，请关闭协同会话后再整篇保存" },
  "checks": {
    "ticketCarriesLimit": true,
    "firstEditorConnected": true,
    "secondEditorRejected": true,
    "secondEditorErrorMentionsLimit": true,
    "activeRoomShowsOneEditor": true,
    "putRejectedWhileActive": true,
    "putAllowedAfterTtl": true,
    "policyRestored": true
  }
}
```

截图：

- `evidence/b5-01-limit-reject.png`：A 会话以 EDITOR 连接，在线 1 人。
- `evidence/b5-02-limit-reject-b.png`：B 会话被拒绝，显示“实时协同不可用”。

### 3. 本批次结论

- 遗留项 4（并发上限未强制）与遗留项 6（活跃协同期旧 PUT 未拒绝）已关闭。
- 超限客户端由 Hocuspocus 统一回落为 `permission-denied`，具体“人数已达上限”原因记录在 Node 日志；如需在界面展示具体原因，可在后续版本由服务端下发错误码。
- 活跃标记 TTL 为 90 秒，关闭协同后最迟约 90 秒恢复旧版 PUT；期间前端仍以协同编辑器为唯一写入入口。

## 九、批次 3 追加：Yjs 状态持久化（已执行 DDL）

日期：2026-12-02
范围：新增 `collab_doc_state` / `collab_doc_update`，Node 重启后可恢复协同状态并回放增量；不改动既有表。
前置：DDL 方案已经确认，迁移编号核对为 `V1_0_18`（dev 库最大版本 `1.0.17`）。

### 1. 实现内容

- 迁移：`V1_0_18__create_collab_doc_rt_state.sql`
  - 两张新表、唯一约束、大小/序号 CHECK、增量序号与时间索引。
  - 两表 `ENABLE + FORCE ROW LEVEL SECURITY`，策略复用 `current_tenant_id()`；授权 `fl_collab_app` 读写；状态表更新时间触发器。
  - SQL 使用 `IF NOT EXISTS` / `DROP ... IF EXISTS`，可重复执行。
- Java：
  - `DocMapper` 新增状态 upsert、增量写入、按 seq 回放查询、旧增量回收、最大 seq 查询。
  - `DocService` 新增 `loadRtState` / `saveRtState`：状态与增量 Base64 后加密（AAD 绑定租户与表名），状态上限 4 MiB、单增量上限 1 MiB、保留最近 50 条增量；写回复核 EDIT 权限。
  - 内部接口：`POST /rt/state/load`、`POST /rt/state/save`。
- Node：
  - `onLoadDocument` 优先读取 Yjs 状态并回放增量；无状态时回退正文惰性物化。
  - `onStoreDocument` 在正文写回后写完整状态与增量（用上次 state vector 计算 diff），失败只告警、下次自愈。
  - 房间销毁时清理 state vector。

### 2. 迁移执行与结构核对

| 检查项 | 结果 |
| --- | --- |
| Flyway `V1_0_18` 执行 | PASS（`success=t`） |
| 迁移 SQL 连续执行两次 | PASS（无报错，幂等） |
| 两表 RLS 启用与强制 | PASS（`relrowsecurity=t`, `relforcerowsecurity=t`） |
| 租户策略 | PASS（`p_collab_doc_state_tenant`、`p_collab_doc_update_tenant`） |
| `fl_collab_app` 授权 | PASS（SELECT/INSERT/UPDATE/DELETE） |
| 唯一约束与 CHECK | PASS（`uk_doc_state`、`uk_doc_update_seq`、大小/序号约束） |

### 3. 重启恢复验证

测试文档：`faade62d-82ca-4752-a65c-28b1c495c531`（新建，`doc_type=RICH`，实际 `content_format=PLAIN`，状态持久化与格式无关）。

第一阶段（重启前）：

| 步骤 | 结果 |
| --- | --- |
| 编辑一后首次写回 | `state last_seq=0, 71B`（首次只落完整状态） |
| 编辑二后写回 | `state last_seq=1, 90B`；增量 `seq=1` 36B |
| 编辑三后写回 | `state last_seq=2, 109B`；增量 `seq=2` 36B |
| 正文版本 | `current_version=4`，正文含三段编辑 |

为验证增量回放，将状态行回退到编辑二后的快照 `S2`（`last_seq=1`），保留增量 `seq=1,2`，随后重启 Java 与 Node。

第二阶段（重启后）：

| 检查项 | 结果 |
| --- | --- |
| Node 从 Yjs 状态加载 | PASS（`from=yjs-state lastSeq=1 updates=1`） |
| 快照滞后检测 | PASS（加载 `S2` 并回放 `seq=2`） |
| 恢复后的编辑器正文 | PASS（“批次三-编辑一/二/三”全部存在） |
| 正文事实仍完整 | PASS（详情 `content` 含三段编辑，版本 4） |
| 状态与增量行 | PASS（`state=1|90`，增量 `1:36`、`2:36`） |
| 密文无明文泄漏 | PASS（状态/增量均不含“批次”，`state_hash` 长度 64） |

证据：

- `evidence/b3-phase1.json`：编辑、状态快照与增量。
- `evidence/b3-phase2.json`：重启后加载日志、恢复文本与库内状态。
- `evidence/b3-01-before-restart.png`：重启前编辑结果。
- `evidence/b3-02-after-restart.png`：重启后恢复结果。

### 4. 本批次结论

- 遗留项 2（Yjs 快照持久化）已关闭；Node 重启后可以同时恢复完整状态与滞后增量，不丢内容。
- 状态滞后时按 `last_seq` 回放增量；无状态时自动回退正文物化，兼容存量数据。
- 保留最近 50 条增量，下一批不涉及；后续如需按容量动态调整，只需改 `KEEP_RT_UPDATES`。
- 回滚仅需删除两张新表，正文与版本主链不受影响（见方案文档第七节）。

## 十、批次 6 追加：协同标题编辑（遗留项 7）

日期：2026-12-02
范围：标题纳入同一 Y.Doc 的 `Y.Text('title')`，与正文一起实时同步、防抖写回；不新增表、不改接口协议版本。

### 1. 遗留项盘点与处理

| 序号 | 记录中的遗留项 | 当前状态 | 本次处理 |
| --- | --- | --- | --- |
| 1 | 富文本/格式同步/图片/表格未铺开 | 富文本与格式已由批次 1 关闭；图片/表格已在 schema 与工具栏实现 | 不改；未单独双会话验证，不属于未实现 |
| 2 | Yjs state 只在内存 | 已由批次 3 关闭 | 不改 |
| 3 | 每次写回都生成版本 | 已由批次 4 关闭 | 不改 |
| 4 | 并发上限未强制 | 已由批次 5 关闭 | 不改 |
| 5 | 长连接不主动换票 | 票据仅用于握手，重连自动续期 | 设计取舍，不改 |
| 6 | 活跃期旧版 PUT 未拒绝 | 已由批次 5 关闭 | 不改 |
| 7 | 协同模式标题只读 | 未实现 | 本次补齐 |
| 8 | awareness 光标未接入 | 已由批次 2 关闭 | 不改 |

另：分享页只读属于产品设计取舍，不改动。

### 2. 实现内容

- Node（`backend/collab-rt/src/server.js`）
  - `onLoadDocument`：从状态或正文恢复后，若 `Y.Text('title')` 为空则用文档标题补齐，旧房间无需迁移。
  - `onStoreDocument`：读取标题并随正文一起提交；空标题不下发，避免覆盖既有标题。
- Java（collab-service）
  - `RtSaveRequest` 增加可选 `title`；内部控制器透传。
  - `saveRtDocument` 对标题 trim、空串视为不修改、上限 256 字符；`overwriteContent` 用 `COALESCE` 写标题，正文仍整体覆盖。
- 前端（portal-ui）
  - 新增 `CollabTitleBar.vue`：绑定 `Y.Text('title')`，按前后缀 diff 写入，VIEWER 只读，失焦时恢复最近一次非空标题。
  - `CollabPlainEditor` / `CollabRichEditor` 接入标题栏；`DocsView` 移除原只读标题输入，更新协同提示文案。

### 3. 验证结果

测试文档：`faade62d-82ca-4752-a65c-28b1c495c531`（`content_format=PLAIN`）。
工具：Playwright（headless Chromium），两个独立 BrowserContext，同一账号 admin 两个会话。

| 检查项 | 结果 |
| --- | --- |
| 标题在协同模式下可编辑 | PASS（初始标题正确回显） |
| A 改名，B 实时看到 | PASS（`标题协同-A-1796201936276`） |
| B 改名，A 实时看到 | PASS（`标题协同-B-1796201936276`） |
| 详情接口返回最新标题 | PASS |
| 数据库标题已落库 | PASS |
| 写回请求携带标题 | PASS（`titleBytes=20`） |
| 正文在标题编辑过程中未丢失 | PASS（三段编辑仍在，版本 6） |

关键结果（`evidence/b6-title-result.json`）：

```json
{
  "checks": {
    "titleEditableByA": true,
    "bSeesATitle": true,
    "aSeesBTitle": true,
    "persistedTitle": true,
    "dbTitle": true,
    "storeCarriesTitle": true
  },
  "titleSeenByB": "标题协同-A-1796201936276",
  "titleSeenByA": "标题协同-B-1796201936276"
}
```

截图：

- `evidence/b6-01-title-a.png`：A 会话改名，B 会话标题已同步。
- `evidence/b6-02-title-b.png`：B 会话改名，A 会话标题已同步。

### 4. 本批次结论

- 遗留项 7 关闭；记录中的功能性遗留项已全部处理。
- 剩余第 5 项为设计取舍：票据只用于握手，长连接期间不需要换票；断线重连会重新领票。
- 标题与正文共用同一 Y.Doc 与同一次防抖写回，不新增版本行；标题不参与版本快照，回滚仍只针对正文。
