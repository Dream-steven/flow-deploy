import { defineStore } from 'pinia'
import type { PipelineCreateRequest, StageSchemaItem } from '@/api/types'

interface PipelineState {
  /** 当前编辑中的流水线草稿 */
  draft: PipelineCreateRequest | null
  /** 阶段配置 JSON Schema（来自 /stage-schema） */
  stageSchema: StageSchemaItem[]
  /** 当前编辑的流水线 id，null 表示新建 */
  currentId: number | null
  /** 各阶段配置数据（编辑中的表单值） */
  stageConfig: Record<string, Record<string, unknown>>
}

export const usePipelineStore = defineStore('pipeline', {
  state: (): PipelineState => ({
    draft: null,
    stageSchema: [],
    currentId: null,
    stageConfig: {}
  }),
  actions: {
    setDraft(draft: PipelineCreateRequest | null) {
      this.draft = draft
    },
    setSchema(schema: StageSchemaItem[]) {
      this.stageSchema = schema
    },
    setStageConfig(config: Record<string, Record<string, unknown>>) {
      this.stageConfig = config
    },
    setCurrentId(id: number | null) {
      this.currentId = id
    },
    reset() {
      this.draft = null
      this.stageSchema = []
      this.currentId = null
      this.stageConfig = {}
    }
  }
})
