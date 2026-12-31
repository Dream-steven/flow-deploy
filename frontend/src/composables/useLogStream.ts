import { ref } from 'vue'
import { getStageLogs } from '@/api/execution'
import { wsClient } from '@/ws/stomp'
import type { LogLine, StageCode, WsLogMessage, WsStatusMessage } from '@/api/types'

const TERMINAL_STATUSES: string[] = ['SUCCESS', 'FAILED', 'CANCELED']

export interface UseLogStreamOptions {
  executionId: number
  stageCode: StageCode
  /** 判断执行是否已终态（用于停止/兜底补拉） */
  isTerminal: () => boolean
  /** 状态消息回调 */
  onStatus?: (msg: WsStatusMessage) => void
  /** 非终态轮询间隔（兜底，保证后端未推送 LOG 时也能持续更新），默认 2000ms */
  pollInterval?: number
}

/**
 * 日志流：REST offset 补拉 + WS 实时追加 + 非终态轮询兜底。
 * 权威来源是分片文件，WS 仅做实时渲染；即使后端 LOG 推送缺失，轮询也能持续拉新。
 */
export function useLogStream(options: UseLogStreamOptions) {
  const lines = ref<LogLine[]>([])
  const loading = ref(false)
  const hasMore = ref(true)

  const seenSeq = new Set<number>()
  let nextOffset = 0
  let stopped = false
  let pollTimer: number | null = null
  let unsubWs: (() => void) | null = null
  let unsubReconnect: (() => void) | null = null

  const append = (list: LogLine[]) => {
    if (list.length === 0) return
    for (const line of list) {
      if (!seenSeq.has(line.seq)) {
        seenSeq.add(line.seq)
        lines.value.push(line)
      }
    }
    lines.value = [...lines.value].sort((a, b) => a.seq - b.seq)
  }

  const fetchLoop = async (): Promise<void> => {
    while (!stopped && hasMore.value) {
      const res = await getStageLogs(options.executionId, options.stageCode, {
        offset: nextOffset
      })
      if (res.lines.length > 0) {
        append(res.lines)
      }
      nextOffset = res.nextOffset
      hasMore.value = res.hasMore
      if (!res.hasMore) break
    }
  }

  /** offset 补拉直到追平 */
  const catchUp = async () => {
    if (stopped) return
    try {
      hasMore.value = true
      await fetchLoop()
    } catch {
      // 忽略补拉失败，等待下次
    }
  }

  /** 非终态时持续轮询补拉（兜底，确保日志持续更新） */
  const schedulePoll = () => {
    if (stopped || options.isTerminal()) return
    const interval = options.pollInterval ?? 2000
    pollTimer = window.setTimeout(async () => {
      try {
        await catchUp()
      } catch {
        // 忽略
      }
      schedulePoll()
    }, interval)
  }

  const start = async () => {
    stopped = false
    loading.value = true
    try {
      await catchUp()
    } finally {
      loading.value = false
    }

    unsubWs = wsClient.subscribe(`/topic/execution/${options.executionId}`, (body) => {
      const msg = body as WsLogMessage | WsStatusMessage
      if (msg.type === 'LOG' && msg.stageCode === options.stageCode) {
        append([{ seq: msg.seq, source: msg.source, ts: msg.ts, text: msg.text }])
      } else if (msg.type === 'STATUS') {
        options.onStatus?.(msg)
        if (TERMINAL_STATUSES.includes(msg.toStatus)) {
          void catchUp()
        }
      }
    })

    // 重连成功后按 nextOffset 补拉
    unsubReconnect = wsClient.onReconnect(() => {
      void catchUp()
    })

    // 轮询兜底（后端未推送 LOG 时也能实时更新）
    schedulePoll()
  }

  const stop = () => {
    stopped = true
    if (pollTimer !== null) {
      window.clearTimeout(pollTimer)
      pollTimer = null
    }
    unsubWs?.()
    unsubReconnect?.()
    unsubWs = null
    unsubReconnect = null
  }

  return { lines, loading, hasMore, start, stop, catchUp }
}
