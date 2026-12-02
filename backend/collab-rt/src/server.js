import { Server } from '@hocuspocus/server'
import * as Y from 'yjs'
import { verifyRtTicket } from './ticket.js'
import { fragmentToPlainText, seedFragmentFromPlainText } from './text.js'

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
    return {
      tenantId: identity.tenantId,
      userId: identity.userId,
      role: identity.role,
    }
  },
  async onLoadDocument({ documentName }) {
    const room = parseRoom(documentName)
    if (!room) {
      throw new Error('非法文档房间名')
    }
    const payload = await callCollab(`${DOC_PATH}/${room.docId}/rt/load`, room.tenantId, null, {})
    const doc = new Y.Doc()
    // 存量纯文本文档首次进入房间时惰性物化为 Yjs state，正文原样保留。
    seedFragmentFromPlainText(doc, payload.content ?? '')
    console.log(`[collab-rt] load doc=${room.docId} tenant=${room.tenantId} bytes=${(payload.content ?? '').length}`)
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
    const content = fragmentToPlainText(document)
    const result = await callCollab(`${DOC_PATH}/${room.docId}/rt/save`, room.tenantId, userId, { content })
    console.log(`[collab-rt] store doc=${room.docId} version=${result.currentVersion} bytes=${result.bytes}`)
  },
})

server.listen()
console.log(`[collab-rt] listening on :${PORT} (ticket=${TICKET_SECRET ? 'on' : 'off'}, collab=${COLLAB_BASE})`)
