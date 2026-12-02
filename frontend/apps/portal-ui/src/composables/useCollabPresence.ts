import { onBeforeUnmount, ref, watch } from 'vue'
import { collabApi, type CollabPresenceFrame, type CollabPresenceMember } from '@fenglin/api-client'

export interface UseCollabPresenceOptions {
  /** 当前打开的文档 ID；返回空值表示离开编辑页，自动断开 */
  docId: () => string | number | null | undefined
  /** 当前登录用户 ID；登录后返回非空值 */
  userId: () => string | number | null | undefined
}

const HEARTBEAT_MS = 20000
const RECONNECT_MS = 5000

/**
 * 云协文档房间在线状态：进入文档时用一次性票据建立 WebSocket，离开/断线自动清理。
 * 消息只信任服务端下发的在线列表，客户端不携带租户或用户身份。
 */
export function useCollabPresence(options: UseCollabPresenceOptions) {
  const members = ref<CollabPresenceMember[]>([])
  const connected = ref(false)
  const error = ref('')

  let socket: WebSocket | null = null
  let heartbeat: number | undefined
  let retryTimer: number | undefined
  let disposed = false
  let activeDocId: string | null = null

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
    connected.value = false
  }

  function scheduleReconnect(docId: string): void {
    if (disposed) return
    clearTimers()
    retryTimer = window.setTimeout(() => {
      if (activeDocId === docId) void connect(docId)
    }, RECONNECT_MS)
  }

  function applyMembers(frame: CollabPresenceFrame): void {
    if (!Array.isArray(frame.members)) return
    members.value = [...frame.members].sort((a, b) => String(a.user_id).localeCompare(String(b.user_id)))
  }

  async function connect(docId: string): Promise<void> {
    if (disposed || !options.userId()) return
    closeSocket()
    activeDocId = docId
    members.value = []
    error.value = ''
    try {
      const ticket = await collabApi.docs.wsTicket(docId, 'PORTAL')
      if (disposed || activeDocId !== docId) return
      const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws'
      socket = new WebSocket(
        `${scheme}://${window.location.host}/ws/collab/v1/docs/${encodeURIComponent(docId)}`
          + `?ticket=${encodeURIComponent(ticket.ticket)}`,
      )
      socket.onopen = () => {
        connected.value = true
        error.value = ''
        heartbeat = window.setInterval(() => {
          if (socket?.readyState === WebSocket.OPEN) {
            // 周期同步在线列表，同时顺带清理崩溃实例留下的幽灵成员
            socket.send(JSON.stringify({ type: 'presence_sync' }))
          }
        }, HEARTBEAT_MS)
      }
      socket.onmessage = (event) => {
        let frame: CollabPresenceFrame
        try {
          frame = JSON.parse(String(event.data)) as CollabPresenceFrame
        } catch {
          return
        }
        if (frame.type === 'presence_snapshot' || frame.type === 'presence_update') {
          applyMembers(frame)
        } else if (frame.type === 'error') {
          error.value = frame.message || '实时通道返回错误'
        }
      }
      socket.onclose = () => {
        connected.value = false
        if (!disposed && activeDocId === docId) scheduleReconnect(docId)
      }
      socket.onerror = () => socket?.close()
    } catch (err) {
      error.value = (err as Error)?.message ?? '实时通道连接失败'
      scheduleReconnect(docId)
    }
  }

  const stop = watch(
    () => {
      const userId = options.userId()
      const docId = options.docId()
      return userId && docId ? String(docId) : null
    },
    (docId) => {
      if (!docId) {
        activeDocId = null
        members.value = []
        error.value = ''
        closeSocket()
        return
      }
      void connect(docId)
    },
    { immediate: true },
  )

  onBeforeUnmount(() => {
    disposed = true
    stop()
    activeDocId = null
    clearTimers()
    closeSocket()
  })

  return { members, connected, error }
}
