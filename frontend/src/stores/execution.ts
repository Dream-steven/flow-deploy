import { defineStore } from 'pinia'
import type { ExecutionDetail, WsStatusMessage } from '@/api/types'

interface ExecutionState {
  /** 执行详情缓存：executionId -> detail */
  cache: Record<number, ExecutionDetail>
}

export const useExecutionStore = defineStore('execution', {
  state: (): ExecutionState => ({
    cache: {}
  }),
  getters: {
    getExecution: (state) => {
      return (id: number): ExecutionDetail | undefined => state.cache[id]
    }
  },
  actions: {
    setExecution(detail: ExecutionDetail) {
      this.cache[detail.id] = detail
    },
    removeExecution(id: number) {
      delete this.cache[id]
    },
    /** WS 状态消息合并到缓存 */
    applyStatus(msg: WsStatusMessage) {
      const ex = this.cache[msg.executionId]
      if (!ex) return
      ex.status = msg.toStatus
      if (msg.currentStage) {
        ex.currentStage = msg.currentStage
      }
      if (msg.errorCode !== undefined) ex.errorCode = msg.errorCode
      if (msg.errorMsg !== undefined) ex.errorMsg = msg.errorMsg
      const stage = ex.stages.find((s) => s.stageCode === msg.stageCode)
      if (stage && msg.stageCode) {
        stage.status = msg.toStatus as never
      }
    },
    clear() {
      this.cache = {}
    }
  }
})
