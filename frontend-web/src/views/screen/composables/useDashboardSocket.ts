import { onMounted, onUnmounted, ref } from 'vue'
import type { DashboardWsMessage } from '@/api/dashboard'
import { isMockSession, TOKEN_STORAGE_KEY } from '@/utils/request'

export type SocketStatus = 'CONNECTING' | 'CONNECTED' | 'RECONNECTING' | 'DISCONNECTED' | 'DEMO'

interface UseDashboardSocketOptions {
  onMessage: (message: DashboardWsMessage) => void
}

const BACKOFF_DELAYS_MS = [2000, 5000, 10000]
const HEARTBEAT_INTERVAL_MS = 25000

/**
 * 原生 WebSocket (/ws/dashboard) 客户端：
 * - 携带 ?token=... 鉴权
 * - 每 25 秒发送 PING 心跳，兼容服务端 PONG
 * - 断线指数退避重连（2s -> 5s -> 10s），标签页隐藏时暂停重连
 * - 演示会话自动进入 DEMO 模式，不发真实网络握手
 */
export function useDashboardSocket(options: UseDashboardSocketOptions) {
  const status = ref<SocketStatus>('DISCONNECTED')
  const lastPushAt = ref<string>('')

  let socket: WebSocket | null = null
  let heartbeatTimer: number | null = null
  let reconnectTimer: number | null = null
  let retryAttempt = 0
  let disposed = false

  function clearTimers() {
    if (heartbeatTimer !== null) {
      window.clearInterval(heartbeatTimer)
      heartbeatTimer = null
    }
    if (reconnectTimer !== null) {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  function closeSocket() {
    clearTimers()
    if (socket) {
      socket.onopen = null
      socket.onmessage = null
      socket.onerror = null
      socket.onclose = null
      if (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING) {
        socket.close()
      }
      socket = null
    }
  }

  function scheduleReconnect() {
    if (disposed || isMockSession() || document.hidden) {
      return
    }
    if (reconnectTimer !== null) {
      return
    }
    status.value = 'RECONNECTING'
    const delay = BACKOFF_DELAYS_MS[Math.min(retryAttempt, BACKOFF_DELAYS_MS.length - 1)]
    retryAttempt += 1
    reconnectTimer = window.setTimeout(() => {
      reconnectTimer = null
      connect()
    }, delay)
  }

  function startHeartbeat() {
    if (heartbeatTimer !== null) {
      window.clearInterval(heartbeatTimer)
    }
    heartbeatTimer = window.setInterval(() => {
      if (socket && socket.readyState === WebSocket.OPEN) {
        socket.send('PING')
      }
    }, HEARTBEAT_INTERVAL_MS)
  }

  function connect() {
    if (disposed) return
    if (isMockSession()) {
      status.value = 'DEMO'
      return
    }
    const token = localStorage.getItem(TOKEN_STORAGE_KEY) ?? ''
    if (!token) {
      status.value = 'DISCONNECTED'
      return
    }

    closeSocket()
    status.value = retryAttempt > 0 ? 'RECONNECTING' : 'CONNECTING'
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const wsUrl = `${protocol}//${window.location.host}/ws/dashboard?token=${encodeURIComponent(token)}`

    try {
      socket = new WebSocket(wsUrl)
    } catch {
      scheduleReconnect()
      return
    }

    socket.onopen = () => {
      retryAttempt = 0
      status.value = 'CONNECTED'
      startHeartbeat()
    }

    socket.onmessage = (event: MessageEvent<string>) => {
      const raw = typeof event.data === 'string' ? event.data.trim() : ''
      if (!raw || raw === 'PONG') {
        return
      }
      try {
        const parsed = JSON.parse(raw) as DashboardWsMessage
        lastPushAt.value = parsed.serverTime ?? ''
        options.onMessage(parsed)
      } catch {
        // 忽略非 JSON 控制帧
      }
    }

    socket.onerror = () => {
      // 错误后通常伴随 onclose，由 onclose 统一触发退避重连
    }

    socket.onclose = () => {
      clearTimers()
      if (!disposed) {
        status.value = 'DISCONNECTED'
        scheduleReconnect()
      }
    }
  }

  function handleVisibilityChange() {
    if (!document.hidden && !disposed && !isMockSession() && status.value !== 'CONNECTED') {
      retryAttempt = 0
      connect()
    }
  }

  onMounted(() => {
    document.addEventListener('visibilitychange', handleVisibilityChange)
    connect()
  })

  onUnmounted(() => {
    disposed = true
    document.removeEventListener('visibilitychange', handleVisibilityChange)
    closeSocket()
  })

  return {
    status,
    lastPushAt,
    reconnect: connect,
  }
}
