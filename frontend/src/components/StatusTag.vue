<script lang="ts">
import type { ExecStatus, StageCode, StageStatus } from '@/api/types'

export interface StatusMapEntry {
  label: string
  type: 'success' | 'info' | 'warning' | 'danger' | 'primary'
}

/** 执行状态 → 标签（唯一实现） */
export const execStatusMap: Record<ExecStatus, StatusMapEntry> = {
  PENDING: { label: '待执行', type: 'info' },
  QUEUED: { label: '排队中', type: 'info' },
  RUNNING: { label: '运行中', type: 'primary' },
  WAITING_APPROVAL: { label: '待审批', type: 'warning' },
  SUCCESS: { label: '成功', type: 'success' },
  FAILED: { label: '失败', type: 'danger' },
  CANCELED: { label: '已取消', type: 'info' }
}

/** 阶段状态 → 标签（唯一实现） */
export const stageStatusMap: Record<StageStatus, StatusMapEntry> = {
  NOT_STARTED: { label: '未开始', type: 'info' },
  RUNNING: { label: '运行中', type: 'primary' },
  SUCCESS: { label: '成功', type: 'success' },
  SKIPPED: { label: '已跳过', type: 'info' },
  FAILED: { label: '失败', type: 'danger' }
}

/** 六阶段固定顺序 */
export const STAGE_ORDER: StageCode[] = [
  'FETCH',
  'REVIEW',
  'PACKAGE',
  'IMAGE_BUILD',
  'IMAGE_PUSH',
  'DEPLOY'
]

/** 阶段中文名（与后端 StageCode.displayName 唯一字典保持一致） */
export const STAGE_NAMES: Record<StageCode, string> = {
  FETCH: '代码拉取',
  REVIEW: '代码评审',
  PACKAGE: '构建打包',
  IMAGE_BUILD: '镜像构建',
  IMAGE_PUSH: '镜像推送',
  DEPLOY: '部署发布'
}

/** 终态执行状态 */
export const TERMINAL_EXEC_STATUS: ExecStatus[] = ['SUCCESS', 'FAILED', 'CANCELED']

/** 非终态执行状态（列表轮询判定） */
export const NON_TERMINAL_EXEC_STATUS: ExecStatus[] = [
  'PENDING',
  'QUEUED',
  'RUNNING',
  'WAITING_APPROVAL'
]
</script>

<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    status: string
    kind?: 'exec' | 'stage'
  }>(),
  { kind: 'exec' }
)

const entry = computed<StatusMapEntry>(() => {
  const map = props.kind === 'stage' ? stageStatusMap : execStatusMap
  const hit = (map as Record<string, StatusMapEntry>)[props.status]
  return hit ?? { label: props.status || '-', type: 'info' }
})
</script>

<template>
  <el-tag :type="entry.type" size="small" effect="light">{{ entry.label }}</el-tag>
</template>
