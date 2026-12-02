import crypto from 'node:crypto'

/**
 * 校验 collab-service 签发的实时协同票据（HMAC-SHA256，5 分钟可复用）。
 * 票据格式：base64url(v2:tenant:user:role:docId:exp:limit:jti).base64url(hmac)
 * limit 为签发时的最大协同编辑人数，用于 Node 侧并发控制。
 */
export function verifyRtTicket(ticket, secret) {
  if (!ticket || typeof ticket !== 'string') {
    return null
  }
  const dot = ticket.indexOf('.')
  if (dot <= 0 || dot === ticket.length - 1) {
    return null
  }
  const body = ticket.slice(0, dot)
  const signature = ticket.slice(dot + 1)
  const expected = crypto.createHmac('sha256', secret).update(body).digest('base64url')
  const actualBuffer = Buffer.from(signature)
  const expectedBuffer = Buffer.from(expected)
  if (actualBuffer.length !== expectedBuffer.length
      || !crypto.timingSafeEqual(actualBuffer, expectedBuffer)) {
    return null
  }
  let parts
  try {
    parts = Buffer.from(body, 'base64url').toString('utf8').split(':')
  } catch {
    return null
  }
  if (parts.length !== 8 || parts[0] !== 'v2') {
    return null
  }
  const tenantId = Number(parts[1])
  // 雪花用户 ID 超过 Number 安全整数范围，保留字符串，避免精度丢失。
  const userId = parts[2]
  const role = parts[3]
  const docId = parts[4]
  const expiresAt = Number(parts[5])
  const limit = Number(parts[6])
  if (!Number.isSafeInteger(tenantId) || !/^\d+$/.test(userId)
      || !Number.isSafeInteger(expiresAt) || !docId
      || !Number.isInteger(limit) || limit < 1
      || (role !== 'EDITOR' && role !== 'VIEWER')) {
    return null
  }
  if (expiresAt < Math.floor(Date.now() / 1000)) {
    return null
  }
  return { tenantId, userId, role, docId, limit }
}
