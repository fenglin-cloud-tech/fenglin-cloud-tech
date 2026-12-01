import { onBeforeUnmount, watch } from 'vue'
import { messageApi } from '@fenglin/api-client'

export interface StationMessagePayload {
  type?: string
  message_id?: number | string
  title?: string
  content?: string
  [key: string]: unknown
}

const LEADER_LOCK_NAME = 'fenglin:station-message-leader'
const LEASE_KEY = 'fenglin:station-message-leader-lease'
const LEASE_TTL_MS = 6000
const LEASE_RENEW_MS = 2000

/**
 * 主标签选举：同一浏览器同时打开多个标签时，只让主标签弹提示，避免一条消息重复提醒。
 * 优先使用 Web Locks（标签关闭即释放，其它标签立刻接管）；不支持时退回 localStorage 租约。
 */
let leadershipStarted = false
let isLeader = false

function startLeaderElection(): void {
  if (leadershipStarted) return
  leadershipStarted = true
  const locks = (navigator as Navigator & { locks?: LockManager }).locks
  if (locks) {
    locks
      .request(LEADER_LOCK_NAME, () => new Promise<void>(() => {
        isLeader = true
      }))
      .catch(() => startLeaseElection())
    return
  }
  startLeaseElection()
}

function startLeaseElection(): void {
  const leaseId = `${Date.now()}-${Math.random().toString(36).slice(2)}`
  const tick = () => {
    const now = Date.now()
    let current: { id: string; at: number } | null = null
    try {
      const raw = window.localStorage.getItem(LEASE_KEY)
      current = raw ? (JSON.parse(raw) as { id: string; at: number }) : null
    } catch {
      current = null
    }
    if (!current || current.id === leaseId || now - current.at > LEASE_TTL_MS) {
      try {
        window.localStorage.setItem(LEASE_KEY, JSON.stringify({ id: leaseId, at: now }))
      } catch {
        // localStorage 不可用时退化为每个标签各自提示
      }
      isLeader = true
    } else {
      isLeader = false
    }
  }
  tick()
  window.setInterval(tick, LEASE_RENEW_MS)
  window.addEventListener('storage', (event) => {
    if (event.key === LEASE_KEY) tick()
  })
  window.addEventListener('beforeunload', () => {
    try {
      const raw = window.localStorage.getItem(LEASE_KEY)
      const current = raw ? (JSON.parse(raw) as { id: string }) : null
      if (current?.id === leaseId) window.localStorage.removeItem(LEASE_KEY)
    } catch {
      // 忽略退出清理失败
    }
  })
}

export interface StationMessageSocketOptions {
  /** 当前登录用户 ID；登录后返回非空值，登出后返回空值即自动断开 */
  userId: () => string | number | null | undefined
  /** 当前端别，决定票据用途；服务端会与登录身份携带的端别比对 */
  clientType: 'ADMIN' | 'PORTAL'
  /** 收到推送时的提示逻辑，由各端按自身视觉实现 */
  onMessage: (payload: StationMessagePayload) => void
}

/**
 * 站内信实时通道：向已鉴权接口领取一次性票据，再建立 /ws/messages 长连接。
 * 管理端、员工门户、开发者门户共用这一套票据与连接逻辑，不各自维护协议实现。
 * 断线后每 5 秒重连；登出（userId 变为空）或组件卸载时主动断开。
 */
export function useStationMessageSocket(options: StationMessageSocketOptions): void {
  startLeaderElection()
  let socket: WebSocket | null = null
  let heartbeat: number | undefined
  let retryTimer: number | undefined
  let disposed = false

  function clearTimers(): void {
    if (heartbeat !== undefined) {
      window.clearInterval(heartbeat)
      heartbeat = undefined
    }
    if (retryTimer !== undefined) {
      window.clearTimeout(retryTimer)
      retryTimer = undefined
    }
  }

  function closeSocket(): void {
    clearTimers()
    if (socket) {
      socket.onopen = null
      socket.onmessage = null
      socket.onclose = null
      socket.onerror = null
      socket.close()
      socket = null
    }
  }

  function scheduleReconnect(): void {
    if (disposed) return
    clearTimers()
    retryTimer = window.setTimeout(() => void connect(), 5000)
  }

  async function connect(): Promise<void> {
    if (disposed || !options.userId()) return
    closeSocket()
    try {
      const ticket = await messageApi.wsTicket(options.clientType)
      if (disposed) return
      const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws'
      socket = new WebSocket(
        `${scheme}://${window.location.host}/ws/messages?ticket=${encodeURIComponent(ticket.ticket)}`,
      )
      socket.onopen = () => {
        heartbeat = window.setInterval(() => {
          if (socket?.readyState === WebSocket.OPEN) socket.send('ping')
        }, 30000)
      }
      socket.onmessage = (event) => {
        if (event.data === 'pong') return
        let payload: StationMessagePayload
        try {
          payload = JSON.parse(String(event.data)) as StationMessagePayload
        } catch {
          return
        }
        // 仅主标签弹提示；所有标签仍派发数据事件，供未读角标等使用
        if (isLeader) options.onMessage(payload)
        window.dispatchEvent(new CustomEvent('fenglin:station-message', { detail: payload }))
      }
      socket.onclose = () => scheduleReconnect()
      socket.onerror = () => socket?.close()
    } catch {
      scheduleReconnect()
    }
  }

  const stop = watch(options.userId, (userId) => {
    if (userId) {
      void connect()
    } else {
      closeSocket()
    }
  }, { immediate: true })

  onBeforeUnmount(() => {
    disposed = true
    stop()
    clearTimers()
    closeSocket()
  })
}
