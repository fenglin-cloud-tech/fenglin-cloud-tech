import { onBeforeUnmount, watch } from 'vue'
import { messageApi } from '@fenglin/api-client'

export interface StationMessagePayload {
  type?: string
  message_id?: number | string
  title?: string
  content?: string
  [key: string]: unknown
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
        options.onMessage(payload)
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
