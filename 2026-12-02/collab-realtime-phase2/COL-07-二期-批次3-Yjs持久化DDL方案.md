# COL-07 二期 · 批次 3：Yjs 状态持久化 DDL 方案（待确认）

日期：2026-12-02
状态：**方案稿，尚未执行任何 DDL，也未新增 Flyway 迁移文件。**
范围：为实时协同引入 Yjs 文档状态持久化，使 Node 重启后仍能恢复协同状态；不改动现有业务表。

## 一、目标与边界

### 目标

1. Node `collab-rt` 重启后，重新打开文档能恢复 Yjs 状态（格式、结构、未落快照的增量），不再只依赖 `collab_document.content_cipher` 重新物化。
2. 保留现有 `collab_document` / `collab_document_version` 主链：正文密文仍用于详情、导出、回滚与旧客户端。
3. 状态按租户隔离，落库为密文，沿用现有 `fl_collab_app` + RLS + 内部 token 的访问模型。

### 不做的事

- 不修改 `collab_document`、`collab_document_version`、`collab_doc_image` 等既有表。
- 不改动既有版本/回滚语义；Yjs 状态是协同恢复用的辅助事实，不是新版本体系。
- 不引入数据库大对象（LOB）以外的二进制扩展；Yjs 状态以 Base64 文本密文存储，复用 `CollabCrypto`。

## 二、表设计

### 2.1 `collab_doc_state`（每文档一份最新状态）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `bigint` PK | 雪花 ID |
| `tenant_id` | `bigint` NOT NULL | 租户 |
| `document_id` | `uuid` NOT NULL | 文档 ID |
| `state_cipher` | `text` NOT NULL | `Y.encodeStateAsUpdate` 的 Base64 明文的 AES-256-GCM 密文 |
| `state_hash` | `char(64)` | 明文状态的租户盐 SHA-256，用于完整性校验 |
| `state_bytes` | `bigint` NOT NULL | 明文状态字节数（上限校验） |
| `last_seq` | `bigint` NOT NULL DEFAULT 0 | 已合并进状态的最大增量序号 |
| `created_by` / `created_at` | `bigint` / `timestamptz` | 审计字段，沿用平台约定 |
| `updated_by` / `updated_at` | `bigint` / `timestamptz` | 审计字段 |
| `deleted` | `smallint` NOT NULL DEFAULT 0 | 逻辑删除 |
| `version` | `int` NOT NULL DEFAULT 0 | 乐观锁 |

约束与索引：

- `UNIQUE (tenant_id, document_id)`：每个文档仅一份状态。
- `CHECK (state_bytes > 0 AND state_bytes <= 4 * 1024 * 1024)`：明文状态上限 4 MiB（RichDoc 正文上限为 2 MiB，Yjs 状态允许略大）。
- `CHECK (last_seq >= 0)`。

### 2.2 `collab_doc_update`（状态快照之后的增量，可回收）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `bigint` PK | 雪花 ID |
| `tenant_id` | `bigint` NOT NULL | 租户 |
| `document_id` | `uuid` NOT NULL | 文档 ID |
| `seq` | `bigint` NOT NULL | 文档内单调递增序号 |
| `update_cipher` | `text` NOT NULL | 单次 `Y.encodeStateAsUpdate` 增量的 Base64 密文 |
| `update_bytes` | `int` NOT NULL | 明文增量字节数 |
| `author_id` | `bigint` | 触发写回的编辑者 |
| `created_at` | `timestamptz` NOT NULL DEFAULT now() | 写入时间 |
| `deleted` | `smallint` NOT NULL DEFAULT 0 | 逻辑删除 |

约束与索引：

- `UNIQUE (tenant_id, document_id, seq)`。
- `CREATE INDEX idx_doc_update_doc_seq ON collab_doc_update (tenant_id, document_id, seq)`。
- `CREATE INDEX idx_doc_update_created ON collab_doc_update (tenant_id, document_id, created_at)`，用于按时间/条数回收。
- `CHECK (update_bytes > 0 AND update_bytes <= 1024 * 1024)`：单条增量上限 1 MiB。

### 2.3 回收策略（应用层，不建定时任务表）

- Node 每次防抖写回：`seq + 1` 写入 `collab_doc_update`；同时把最新完整状态 upsert 到 `collab_doc_state`。
- 状态写入成功后，删除 `seq <= state.last_seq - KEEP_UPDATES` 的增量（建议 `KEEP_UPDATES=50`）。
- 单文档增量超过 500 条或总字节超过 8 MiB 时，强制合并为完整状态并清理。
- 文档逻辑删除时同步逻辑删除两张表的行。

## 三、迁移 SQL 草案（V1_0_18，尚未创建/执行）

文件建议路径：
`backend/platform/fenglin-collab-migrations/src/main/resources/db/collab-migration/V1_0_18__create_collab_doc_rt_state.sql`

```sql
-- COL-07 二期批次 3：Yjs 协同状态持久化
-- 只新增两张表；不改动 collab_document / collab_document_version。
-- 回滚：DROP TABLE IF EXISTS collab_doc_update; DROP TABLE IF EXISTS collab_doc_state;
SET search_path TO fenglin_collab, public;

CREATE TABLE collab_doc_state (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    document_id uuid NOT NULL,
    state_cipher text NOT NULL,
    state_hash char(64),
    state_bytes bigint NOT NULL,
    last_seq bigint NOT NULL DEFAULT 0,
    created_by bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT uk_doc_state UNIQUE (tenant_id, document_id),
    CONSTRAINT ck_doc_state_bytes CHECK (state_bytes > 0 AND state_bytes <= 4 * 1024 * 1024),
    CONSTRAINT ck_doc_state_seq CHECK (last_seq >= 0)
);

CREATE TABLE collab_doc_update (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    document_id uuid NOT NULL,
    seq bigint NOT NULL,
    update_cipher text NOT NULL,
    update_bytes int NOT NULL,
    author_id bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT uk_doc_update_seq UNIQUE (tenant_id, document_id, seq),
    CONSTRAINT ck_doc_update_bytes CHECK (update_bytes > 0 AND update_bytes <= 1024 * 1024),
    CONSTRAINT ck_doc_update_seq CHECK (seq > 0)
);

CREATE INDEX idx_doc_update_doc_seq ON collab_doc_update (tenant_id, document_id, seq);
CREATE INDEX idx_doc_update_created ON collab_doc_update (tenant_id, document_id, created_at);

ALTER TABLE collab_doc_state ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_doc_state FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_collab_doc_state_tenant ON collab_doc_state;
CREATE POLICY p_collab_doc_state_tenant ON collab_doc_state
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

ALTER TABLE collab_doc_update ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_doc_update FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_collab_doc_update_tenant ON collab_doc_update;
CREATE POLICY p_collab_doc_update_tenant ON collab_doc_update
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

DROP TRIGGER IF EXISTS trg_collab_doc_state_updated ON collab_doc_state;
CREATE TRIGGER trg_collab_doc_state_updated BEFORE UPDATE ON collab_doc_state
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE, DELETE ON collab_doc_state TO fl_collab_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON collab_doc_update TO fl_collab_app;

COMMENT ON TABLE collab_doc_state IS
    'COL-07 二期：每文档一份最新 Yjs 状态（Base64 明文经 AES-256-GCM 加密），用于服务重启恢复';
COMMENT ON COLUMN collab_doc_state.state_cipher IS
    'AAD = tenantId:collab_doc_state:state；明文为 Y.encodeStateAsUpdate 的 Base64';
COMMENT ON TABLE collab_doc_update IS
    'COL-07 二期：Yjs 增量（状态快照之后、尚未合并的 update），按 seq 顺序回放';
```

## 四、安全与权限

- **加密**：Node 不持有数据密钥；把 Yjs 状态/增量 Base64 后通过内部接口交给 Java，由 `CollabCrypto.encrypt(tenantId, "collab_doc_state", "state", base64)` 加密；读取时 Java 解密后返回 Base64。
  - AAD 绑定租户与表名，密文不能跨租户/跨表搬运。
  - `state_hash` 使用现有租户盐 SHA-256，读取后可校验明文完整性。
- **RLS**：两张表均 `ENABLE + FORCE ROW LEVEL SECURITY`，策略复用 `current_tenant_id()`。
- **授权**：仅 `fl_collab_app` 读写；不授予其他角色。
- **接口**：仅内部 token 可调用的 `/internal/v1/collab/docs/{docId}/rt/state` 读写；浏览器不可直连。
- **大小限制**：状态 4 MiB、单增量 1 MiB；超限拒绝写回并保留本地 Y.Doc，等待下次合并。

## 五、服务改造范围（确认 DDL 后再实施）

1. Java `DocMapper`：新增 `upsertDocState`、`findDocState`、`insertDocUpdate`、`listDocUpdatesSince`、`deleteDocUpdatesBefore`。
2. Java 内部接口：
   - `POST /internal/v1/collab/docs/{docId}/rt/state/load`：返回 `state` + 之后按 seq 排序的 `updates`。
   - `POST /internal/v1/collab/docs/{docId}/rt/state/save`：写入 `state` 与可选 `update`，并执行回收。
3. Node：
   - `onLoadDocument` 优先读取 Yjs 状态；无状态时回退现有 `RichDoc/PLAIN` 物化，并在首次写回时落状态。
   - `onStoreDocument` 在现有正文写回成功后，写 Yjs 状态与增量。
   - 增加状态大小/异常降级：读取失败或超限时回退正文物化并告警，不阻塞编辑。
4. 前端：无需改动。

## 六、锁与性能影响

- 仅对新表取 `ACCESS EXCLUSIVE`；索引建在空表上。
- 不触达既有大表，不产生存量表长事务等待。
- 单文档写回为一次 upsert + 一次 insert；回收为按索引删除，单文档最多保留约 50 条增量。
- 预估容量：`collab_doc_state` 每文档一行（通常 < 200 KiB 密文）；`collab_doc_update` 每文档 ≤ 50 行常态。

## 七、回滚方案

```sql
DROP TABLE IF EXISTS fenglin_collab.collab_doc_update;
DROP TABLE IF EXISTS fenglin_collab.collab_doc_state;
```

- 两张表均为新增表，回滚不影响既有文档、版本、图片与主链接口。
- 回滚后 Node 自动退回“按 `content_cipher` 物化”的批次 1 行为；无需数据回填。
- 如已写入状态数据，回滚即丢弃协同恢复缓存；正文事实仍在 `collab_document.content_cipher`。

## 八、数据回填

- 不需要批量回填。存量文档首次进入协同房间时惰性物化：
  - 若 `collab_doc_state` 无记录，按现有 `RICH_JSON` / `PLAIN` 正文播种 Y.Doc；
  - 首次防抖写回时写入状态与 `seq=1` 增量；
  - `state_hash`、`state_bytes` 随首次写入补齐。

## 九、验证计划（DDL 执行后）

1. 迁移在本地 dev 库执行，确认 Flyway 版本 `V1_0_18` 成功、两表 RLS/触发器/授权生效。
2. 打开存量富文本与纯文本文档，确认首次落状态；双会话编辑后重启 Node，重新打开仍能恢复内容与格式。
3. 制造多次防抖写回，确认 `seq` 递增、`last_seq` 前移、旧增量按策略回收。
4. 状态密文抽查：数据库中无可读明文；`state_hash` 校验通过。
5. 回滚演练：删除两表后服务仍可打开文档（退回正文物化）。

## 十、需要确认的事项

1. 是否同意新增 `collab_doc_state` / `collab_doc_update` 两张表及上述字段/索引/RLS/授权。
2. 状态上限 4 MiB、单增量上限 1 MiB、保留增量 50 条是否合适。
3. 是否同意迁移文件编号使用 `V1_0_18`。
4. 确认后我再创建 Flyway 迁移文件并在本地 dev 库执行；**未确认前不会执行任何 DDL。**
