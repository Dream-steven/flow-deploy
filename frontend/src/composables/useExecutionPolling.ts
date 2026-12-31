import { onBeforeUnmount } from 'vue'

export interface ExecutionPollingOptions {
  /** 轮询间隔，默认 10s */
  interval?: number
  /** 是否应继续轮询（如：列表中存在非终态记录） */
  shouldPoll: () => boolean
  /** 每次轮询执行的动作 */
  onPoll: () => void | Promise<void>
  /** 页面隐藏时暂停，默认 true */
  pauseOnHidden?: boolean
}

/**
 * 非 WS 场景的轮询：仅当 shouldPoll 为真时持续轮询，
 * 页面隐藏时暂停，显示后恢复。
 */
export function useExecutionPolling(options: ExecutionPollingOptions) {
  const interval = options.interval ?? 10000
  const pauseOnHidden = options.pauseOnHidden ?? true
  let timer: number | null = null
  let running = false

  const stop = () => {
    if (timer !== null) {
      window.clearTimeout(timer)
      timer = null
    }
  }

  const tick = async () => {
    stop()
    if (running || !options.shouldPoll()) return
    running = true
    try {
      await options.onPoll()
    } catch {
      // 忽略轮询错误
    } finally {
      running = false
    }
    if (options.shouldPoll()) {
      timer = window.setTimeout(tick, interval)
    }
  }

  const start = () => {
    stop()
    if (options.shouldPoll()) {
      timer = window.setTimeout(tick, interval)
    }
  }

  const onVisibility = () => {
    if (document.hidden) {
      stop()
    } else {
      start()
    }
  }

  if (pauseOnHidden) {
    document.addEventListener('visibilitychange', onVisibility)
  }

  onBeforeUnmount(() => {
    stop()
    if (pauseOnHidden) {
      document.removeEventListener('visibilitychange', onVisibility)
    }
  })

  return { start, stop }
}
