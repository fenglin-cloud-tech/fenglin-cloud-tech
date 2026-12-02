import { randomUUID } from 'node:crypto'
import { Server } from '@hocuspocus/server'
import * as Y from 'yjs'
import { prosemirrorJSONToYDoc, yDocToProsemirrorJSON } from 'y-prosemirror'
import { verifyRtTicket } from './ticket.js'
import { fragmentToPlainText, seedFragmentFromPlainText } from './text.js'
import { proseMirrorToRichDoc, richDocToProseMirror } from './richdoc.js'
import { schema } from './schema.js'

const FIELD = 'default'
/** 标题与正文共用同一个 Y.Doc，保证标题编辑也走实时同步与同一防抖写回。 */
const TITLE_FIELD = 'title'

const isProduction = process.env.NODE_ENV === 'production'

function requiredEnv(name, devDefault) {
  const value = process.env[name]
  if (value) {
    return value
  }
  if (isProduction) {
    throw new Error(`缺少环境变量 ${name}（生产环境不允许使用本地默认值）`)
  }
  console.warn(`[collab-rt] ${name} 未设置，使用本地开发默认值`)
  return devDefault
}

const PORT = Number(process.env.FENGLIN_COLLAB_RT_PORT || 18120)
const COLLAB_BASE = process.env.FENGLIN_COLLAB_BASE_URL || 'http://127.0.0.1:18096'
const TICKET_SECRET = requiredEnv('FENGLIN_RT_TICKET_SECRET', 'fenglin-local-dev-rt-ticket-secret')
const INTERNAL_TOKEN = requiredEnv('FENGLIN_RT_INTERNAL_TOKEN', 'fenglin-local-dev-rt-internal-token')
const STORE_DEBOUNCE_MS = Number(process.env.FENGLIN_RT_STORE_DEBOUNCE_MS || 1000)
const STORE_MAX_DEBOUNCE_MS = Number(process.env.FENGLIN_RT_STORE_MAX_DEBOUNCE_MS || 3000)
const DOC_PATH = '/internal/v1/collab/docs'
/** 房间正文格式由加载接口决定，写回时按同一格式序列化；房间销毁即清理。 */
const roomFormats = new Map()
/** 上次写回 Yjs 状态时的 state vector，用于计算增量 update。 */
const roomVectors = new Map()
const roomKey = (room) => `${room.tenantId}_${room.docId.toLowerCase()}`

/** 每房间的 EDITOR 连接集合，用于 maxConcurrentEditors 限流。 */
const roomEditors = new Map()
/** 每房间的活跃会话心跳，房间存在 EDITOR 时每 30 秒续期一次 Redis 标记。 */
const roomHeartbeats = new Map()
const SESSION_HEARTBEAT_MS = 30000
const SESSION_TTL_SECONDS = 90

function editorsOf(room) {
  const key = roomKey(room)
  let set = roomEditors.get(key)
  if (!set) {
    set = new Set()
    roomEditors.set(key, set)
  }
  return set
}

function touchSession(room, userId) {
  callCollab(`${DOC_PATH}/${room.docId}/rt/session`, room.tenantId, userId,
    { user_id: userId, ttl_seconds: SESSION_TTL_SECONDS })
    .catch((err) => console.warn(`[collab-rt] session touch failed doc=${room.docId}: ${err.message}`))
}

function startHeartbeat(room, userId) {
  const key = roomKey(room)
  if (roomHeartbeats.has(key)) {
    return
  }
  touchSession(room, userId)
  const timer = setInterval(() => touchSession(room, userId), SESSION_HEARTBEAT_MS)
  timer.unref?.()
  roomHeartbeats.set(key, timer)
}

function stopHeartbeat(room) {
  const key = roomKey(room)
  const timer = roomHeartbeats.get(key)
  if (timer) {
    clearInterval(timer)
    roomHeartbeats.delete(key)
  }
}

/** 房间名 = ${tenantId}_${docId}，前端与票据必须一致；docId 为 UUID。 */
function parseRoom(documentName) {
  const match = /^(\d+)_([0-9a-fA-F-]{36})$/.exec(documentName || '')
  if (!match) {
    return null
  }
  return { tenantId: match[1], docId: match[2] }
}

async function callCollab(path, tenantId, userId, body) {
  const headers = {
    'Content-Type': 'application/json',
    'X-Rt-Internal-Token': INTERNAL_TOKEN,
    'X-Rt-Tenant-Id': String(tenantId),
  }
  if (userId != null) {
    headers['X-Rt-User-Id'] = String(userId)
  }
  const response = await fetch(`${COLLAB_BASE}${path}`, {
    method: 'POST',
    headers,
    body: JSON.stringify(body ?? {}),
    signal: AbortSignal.timeout(5000),
  })
  const text = await response.text()
  if (!response.ok) {
    throw new Error(`collab-service ${path} 返回 ${response.status}: ${text.slice(0, 200)}`)
  }
  const payload = JSON.parse(text)
  if (payload.code !== '0') {
    throw new Error(`collab-service ${path} 业务失败: ${payload.code} ${payload.message}`)
  }
  return payload.data
}

const server = Server.configure({
  port: PORT,
  debounce: STORE_DEBOUNCE_MS,
  maxDebounce: STORE_MAX_DEBOUNCE_MS,
  async onAuthenticate({ token, documentName, connection }) {
    const identity = verifyRtTicket(token, TICKET_SECRET)
    if (!identity) {
      throw new Error('rt-ticket 无效或已过期')
    }
    const room = parseRoom(documentName)
    if (!room || room.tenantId !== String(identity.tenantId)
        || room.docId.toLowerCase() !== identity.docId.toLowerCase()) {
      throw new Error('rt-ticket 与文档房间不匹配')
    }
    // VIEWER 只收不发：Hocuspocus 会拒绝该连接发来的文档更新。
    connection.readOnly = identity.role !== 'EDITOR'
    const connectionId = randomUUID()
    if (identity.role === 'EDITOR') {
      const editors = editorsOf(room)
      if (editors.size >= identity.limit) {
        throw new Error(`协同编辑人数已达上限（${identity.limit}），请稍后重试`)
      }
      editors.add(connectionId)
      startHeartbeat(room, identity.userId)
    }
    return {
      tenantId: identity.tenantId,
      userId: identity.userId,
      role: identity.role,
      connectionId,
    }
  },
  async onDisconnect({ documentName, context }) {
    const room = parseRoom(documentName)
    if (!room || !context || !context.connectionId) {
      return
    }
    const key = roomKey(room)
    const editors = roomEditors.get(key)
    if (!editors) {
      return
    }
    editors.delete(context.connectionId)
    if (editors.size === 0) {
      roomEditors.delete(key)
      stopHeartbeat(room)
    }
  },
  async onLoadDocument({ documentName }) {
    const room = parseRoom(documentName)
    if (!room) {
      throw new Error('非法文档房间名')
    }
    const payload = await callCollab(`${DOC_PATH}/${room.docId}/rt/load`, room.tenantId, null, {})
    // 网关/Jackson 统一 snake_case 输出，内部接口同样遵循。
    const format = payload.content_format === 'RICH_JSON' ? 'RICH_JSON' : 'PLAIN'
    const key = roomKey(room)
    roomFormats.set(key, format)

    // 优先恢复 Yjs 状态与增量；无状态或读取失败时按正文惰性物化。
    let doc = null
    let loadedFromState = false
    try {
      const view = await callCollab(`${DOC_PATH}/${room.docId}/rt/state/load`, room.tenantId, null, {})
      if (view && view.state) {
        doc = new Y.Doc()
        Y.applyUpdate(doc, Buffer.from(view.state, 'base64'))
        const updates = Array.isArray(view.updates) ? view.updates : []
        for (const item of updates) {
          if (item && item.update) {
            Y.applyUpdate(doc, Buffer.from(item.update, 'base64'))
          }
        }
        roomVectors.set(key, Y.encodeStateVector(doc))
        loadedFromState = true
        console.log(`[collab-rt] load doc=${room.docId} tenant=${room.tenantId} format=${format}`
          + ` from=yjs-state lastSeq=${view.last_seq} updates=${updates.length}`)
      }
    } catch (err) {
      console.warn(`[collab-rt] load state failed doc=${room.docId}: ${err.message}`)
    }

    if (!loadedFromState) {
      if (format === 'RICH_JSON') {
        // 存量 RichDoc 首次进入房间时惰性物化为 ProseMirror/Yjs；解析失败时退回空文档。
        let richDoc = { version: 1, blocks: [] }
        try {
          richDoc = JSON.parse(payload.content || '{}')
        } catch {
          console.warn(`[collab-rt] load doc=${room.docId}: 富文本 JSON 解析失败，按空文档打开`)
        }
        doc = prosemirrorJSONToYDoc(schema, richDocToProseMirror(richDoc), FIELD)
      } else {
        doc = new Y.Doc()
        seedFragmentFromPlainText(doc, payload.content ?? '')
      }
      console.log(`[collab-rt] load doc=${room.docId} tenant=${room.tenantId} format=${format} from=content bytes=${(payload.content ?? '').length}`)
    }
    // 标题存在同一个 Y.Doc 里；旧状态没有标题时按正文事实补齐，客户端连接后即可编辑。
    const titleText = doc.getText(TITLE_FIELD)
    if (titleText.length === 0 && payload.title) {
      titleText.insert(0, payload.title)
    }
    return doc
  },
  async onStoreDocument({ documentName, document, context }) {
    const room = parseRoom(documentName)
    if (!room) {
      return
    }
    const userId = context && context.userId ? String(context.userId) : null
    if (!userId) {
      // 没有可归属的编辑者时宁可不写库，也不以匿名身份绕过权限校验。
      console.warn(`[collab-rt] skip store doc=${room.docId}: 无写入用户上下文`)
      return
    }
    const format = roomFormats.get(roomKey(room)) || 'PLAIN'
    let content
    if (format === 'RICH_JSON') {
      content = JSON.stringify(proseMirrorToRichDoc(yDocToProsemirrorJSON(document, FIELD)))
    } else {
      content = fragmentToPlainText(document)
    }
    // 标题为空时不下发，避免把空标题覆盖到既有文档；空标题在客户端失焦时会恢复。
    const title = document.getText(TITLE_FIELD).toString().trim()
    try {
      const result = await callCollab(`${DOC_PATH}/${room.docId}/rt/save`, room.tenantId, userId,
        { content, content_format: format, title: title || undefined })
      console.log(`[collab-rt] store doc=${room.docId} format=${format} version=${result.current_version}`
        + ` bytes=${result.bytes} titleBytes=${title.length}`)
    } catch (err) {
      // 写回失败不能拖垮房间；本地 Y.Doc 仍在，下次防抖会重试。
      console.error(`[collab-rt] store failed doc=${room.docId}: ${err.message}`)
    }

    try {
      const key = roomKey(room)
      const prevVector = roomVectors.get(key)
      const state = Buffer.from(Y.encodeStateAsUpdate(document)).toString('base64')
      const update = prevVector
        ? Buffer.from(Y.encodeStateAsUpdate(document, prevVector)).toString('base64')
        : null
      const saved = await callCollab(`${DOC_PATH}/${room.docId}/rt/state/save`, room.tenantId, userId,
        { state, update })
      roomVectors.set(key, Y.encodeStateVector(document))
      console.log(`[collab-rt] store state doc=${room.docId} seq=${saved.seq} bytes=${saved.state_bytes}`)
    } catch (err) {
      // 状态写回失败时正文已落库，房间不中断；下次写回会携带完整状态重试。
      console.error(`[collab-rt] store state failed doc=${room.docId}: ${err.message}`)
    }
  },
  async onDestroyDocument({ documentName }) {
    const room = parseRoom(documentName)
    if (room) {
      const key = roomKey(room)
      roomFormats.delete(key)
      roomVectors.delete(key)
      roomEditors.delete(key)
      stopHeartbeat(room)
    }
  },
})

server.listen()
console.log(`[collab-rt] listening on :${PORT} (ticket=${TICKET_SECRET ? 'on' : 'off'}, collab=${COLLAB_BASE})`)
