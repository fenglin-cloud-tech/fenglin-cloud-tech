import { onBeforeUnmount, watch } from 'vue'
import { ElNotification } from 'element-plus'
import { messageApi } from '@/api'
import { useAuthStore } from '@/stores/auth'

/**
 * 站内信实时通道：用一次性票据建立 /ws/messages 长连接。
 * 收到消息后弹通知并派发 fenglin:station-message 事件，消息中心页面可监听刷新列表。
 */
export function useStationMessageSocket(): void {
  const auth = useAuthStore()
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
    if (disposed || !auth.user) return
    closeSocket()
    try {
      const ticket = await messageApi.wsTicket()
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
        let payload: Record<string, unknown>
        try {
          payload = JSON.parse(String(event.data)) as Record<string, unknown>
        } catch {
          return
        }
        const title = typeof payload.title === 'string' ? payload.title : ''
        const content = typeof payload.content === 'string' ? payload.content : ''
        ElNotification({
          title: title || '新站内信',
          message: content || title || '您有一条新消息',
          type: 'info',
          duration: 6000,
        })
        window.dispatchEvent(new CustomEvent('fenglin:station-message', { detail: payload }))
      }
      socket.onclose = () => scheduleReconnect()
      socket.onerror = () => socket?.close()
    } catch {
      scheduleReconnect()
    }
  }

  const stop = watch(
    // /sso/userinfo 实际以 sub 返回用户 ID，user_id 仅在部分网关返回，二者取其一
    () => auth.user?.user_id ?? auth.user?.sub,
    (userId) => {
      if (userId) {
        void connect()
      } else {
        closeSocket()
      }
    },
    { immediate: true },
  )

  onBeforeUnmount(() => {
    disposed = true
    stop()
    clearTimers()
    closeSocket()
  })
}
