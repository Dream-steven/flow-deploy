<script setup lang="ts">
import { computed } from 'vue'
import {
  CircleCheckFilled,
  CircleCloseFilled,
  Loading,
  RemoveFilled
} from '@element-plus/icons-vue'
import type { StageCode, StageStatus } from '@/api/types'
import { STAGE_NAMES, STAGE_ORDER } from './StatusTag.vue'

export interface StageStepItem {
  stageCode: StageCode
  stageName?: string
  seq: number
  status: StageStatus
  durationMs?: number
}

const props = defineProps<{
  stages: StageStepItem[]
  currentStage?: StageCode
}>()

const steps = computed(() => {
  return STAGE_ORDER.map((code) => {
    const found = props.stages.find((s) => s.stageCode === code)
    return {
      code,
      name: found?.stageName || STAGE_NAMES[code],
      status: found?.status || 'NOT_STARTED',
      durationMs: found?.durationMs,
      isCurrent: props.currentStage === code
    }
  })
})

/** 节点整体状态类 */
function nodeClass(s: { status: StageStatus }): string {
  if (s.status === 'SUCCESS') return 'is-success'
  if (s.status === 'FAILED') return 'is-failed'
  if (s.status === 'RUNNING') return 'is-running'
  if (s.status === 'SKIPPED') return 'is-skipped'
  return 'is-wait'
}

/** 连线状态：以后一节点是否已开始为准 */
function lineClass(prev: { status: StageStatus }, next: { status: StageStatus }): string {
  if (next.status !== 'NOT_STARTED') return 'is-done'
  if (prev.status === 'RUNNING') return 'is-active'
  return 'is-pending'
}
</script>

<template>
  <div class="stage-steps">
    <template v-for="(s, i) in steps" :key="s.code">
      <div class="stage-node" :class="nodeClass(s)">
        <div class="stage-dot" :class="nodeClass(s)">
          <el-icon v-if="s.status === 'RUNNING'" class="spin"><Loading /></el-icon>
          <el-icon v-else-if="s.status === 'SUCCESS'"><CircleCheckFilled /></el-icon>
          <el-icon v-else-if="s.status === 'FAILED'"><CircleCloseFilled /></el-icon>
          <el-icon v-else-if="s.status === 'SKIPPED'"><RemoveFilled /></el-icon>
          <span v-else class="dot-idx">{{ i + 1 }}</span>
        </div>
        <div class="stage-name">{{ s.name }}</div>
      </div>
      <div v-if="i < steps.length - 1" class="stage-line" :class="lineClass(s, steps[i + 1])">
        <span v-if="s.status === 'RUNNING'" class="line-flow" />
      </div>
    </template>
  </div>
</template>

<style scoped>
.stage-steps {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}

.stage-node {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  width: 88px;
  transition: transform 0.3s ease;
}

.stage-node.is-running {
  transform: translateY(-2px);
}

.stage-dot {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  background: #f0f2f5;
  color: #c0c4cc;
  border: 2px solid #dcdfe6;
  transition: all 0.35s ease;
}

.dot-idx {
  font-size: 13px;
  font-weight: 600;
  color: #a8abb2;
}

/* 成功：绿色 */
.stage-node.is-success .stage-dot {
  background: #67c23a;
  border-color: #67c23a;
  color: #fff;
  box-shadow: 0 0 0 4px rgba(103, 194, 58, 0.14);
}

/* 失败：红色 */
.stage-node.is-failed .stage-dot {
  background: #f56c6c;
  border-color: #f56c6c;
  color: #fff;
  box-shadow: 0 0 0 4px rgba(245, 108, 108, 0.16);
}

/* 运行中：主色 + 呼吸光环 */
.stage-node.is-running .stage-dot {
  background: #fff;
  border-color: #409eff;
  color: #409eff;
  animation: breathe 1.4s ease-in-out infinite;
}

@keyframes breathe {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(64, 158, 255, 0.45);
  }
  50% {
    box-shadow: 0 0 0 9px rgba(64, 158, 255, 0);
  }
}

.spin {
  animation: rotate 1s linear infinite;
}

@keyframes rotate {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

.stage-name {
  font-size: 13px;
  color: #909399;
  white-space: nowrap;
  transition: color 0.3s ease;
}

.stage-node.is-success .stage-name {
  color: #67c23a;
}

.stage-node.is-failed .stage-name {
  color: #f56c6c;
}

.stage-node.is-running .stage-name {
  color: #409eff;
  font-weight: 600;
}

/* 连线 */
.stage-line {
  flex: 1;
  height: 3px;
  margin-top: 17px;
  background: #e4e7ed;
  border-radius: 2px;
  position: relative;
  overflow: hidden;
  min-width: 16px;
  transition: background 0.4s ease;
}

.stage-line.is-done {
  background: #67c23a;
}

.stage-line.is-active {
  background: #d9ecff;
}

/* 运行中连线的流动光带 */
.line-flow {
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, transparent, #409eff, transparent);
  animation: flow 1s linear infinite;
}

@keyframes flow {
  from {
    transform: translateX(-100%);
  }
  to {
    transform: translateX(100%);
  }
}
</style>
