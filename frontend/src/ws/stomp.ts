import { Client } from '@stomp/stompjs'
import type { IMessage, StompSubscription } from '@stomp/stompjs'

export type WsMessageHandler = (body: unknown) => void

/**
 * STOMP over WebSocket 客户端（单例）
 * - 心跳 10s
 * - 重连指数退避 2/4/8/16/30s（上限 30s）
 * - 重连成功后自动重订阅已登记的 topic
 */
class StompWsClient {
  private client: Client | null = null
  /** 一个 topic 允许多个订阅者（如执行详情页状态与日志面板同时订阅） */
  private handlers = new Map<string, Set<WsMessageHandler>>()
  private subscriptions = new Map<string, StompSubscription>()
  private reconnectCallbacks: Array<() => void> = []
  private attempts = 0
  private readonly backoffMs = [2000, 4000, 8000, 16000, 30000]

  connect(token: string) {
    if (this.client && this.client.active) return
    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
    const brokerURL = `${protocol}://${window.location.host}/ws?token=${encodeURIComponent(token)}`
    this.client = new Client({
      brokerURL,
      connectHeaders: { Authorization: `Bearer ${token}` },
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      reconnectDelay: this.backoffMs[0],
      onConnect: () => {
        this.attempts = 0
        this.resubscribe()
        this.reconnectCallbacks.forEach((cb) => {
          try {
            cb()
          } catch (e) {
            console.error('[WS] reconnect callback error', e)
          }
        })
      },
      onWebSocketClose: () => {
        // 断线后调整下一次重连间隔（2/4/8/16/30s 指数退避）
        if (this.client) {
          this.client.reconnectDelay = this.nextDelay()
        }
      },
      onDisconnect: () => {
        // 连接断开，等待自动重连
      },
      onStompError: (frame) => {
        console.error('[WS] stomp error', frame.headers, frame.body)
      }
    })
    this.client.activate()
  }

  private nextDelay(): number {
    const idx = Math.min(this.attempts, this.backoffMs.length - 1)
    const delay = this.backoffMs[idx]
    this.attempts += 1
    return delay
  }

  get connected(): boolean {
    return !!this.client && this.client.connected
  }

  subscribe(topic: string, handler: WsMessageHandler): () => void {
    const set = this.handlers.get(topic) ?? new Set<WsMessageHandler>()
    set.add(handler)
    this.handlers.set(topic, set)
    this.doSubscribe(topic)
    return () => this.removeHandler(topic, handler)
  }

  private doSubscribe(topic: string) {
    const set = this.handlers.get(topic)
    if (!set || set.size === 0) return
    if (!this.client || !this.client.connected) return
    if (this.subscriptions.has(topic)) return
    const sub = this.client.subscribe(topic, (msg: IMessage) => {
      let body: unknown = msg.body
      try {
        body = JSON.parse(msg.body)
      } catch {
        // 非 JSON，保持字符串
      }
      set.forEach((handler) => {
        try {
          handler(body)
        } catch (e) {
          console.error('[WS] handler error', topic, e)
        }
      })
    })
    this.subscriptions.set(topic, sub)
  }

  private removeHandler(topic: string, handler: WsMessageHandler) {
    const set = this.handlers.get(topic)
    if (!set) return
    set.delete(handler)
    if (set.size === 0) {
      this.handlers.delete(topic)
      this.unsubscribe(topic)
    }
  }

  private resubscribe() {
    this.subscriptions.forEach((sub) => {
      try {
        sub.unsubscribe()
      } catch {
        // 忽略
      }
    })
    this.subscriptions.clear()
    this.handlers.forEach((_, topic) => this.doSubscribe(topic))
  }

  private unsubscribe(topic: string) {
    this.handlers.delete(topic)
    const sub = this.subscriptions.get(topic)
    if (sub) {
      try {
        sub.unsubscribe()
      } catch {
        // 忽略
      }
      this.subscriptions.delete(topic)
    }
  }

  /** 注册连接/重连成功回调，返回取消函数 */
  onReconnect(cb: () => void): () => void {
    this.reconnectCallbacks.push(cb)
    return () => {
      const idx = this.reconnectCallbacks.indexOf(cb)
      if (idx >= 0) this.reconnectCallbacks.splice(idx, 1)
    }
  }

  disconnect() {
    if (this.client) {
      try {
        this.client.deactivate()
      } catch {
        // 忽略
      }
    }
    this.client = null
    this.handlers.clear()
    this.subscriptions.clear()
    this.reconnectCallbacks = []
  }
}

export const wsClient = new StompWsClient()
