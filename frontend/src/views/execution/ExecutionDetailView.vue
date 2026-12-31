<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cancelExecution,
  getExecution,
  getSnapshot,
  getStages,
  retryExecution
} from '@/api/execution'
import type {
  ExecutionDetail,
  ExecutionStage,
  SnapshotInfo,
  StageCode,
  WsStatusMessage
} from '@/api/types'
import StageSteps from '@/components/StageSteps.vue'
import StatusTag from '@/components/StatusTag.vue'
import LogViewer from '@/components/LogViewer.vue'
import PermissionButton from '@/components/PermissionButton.vue'
import { STAGE_NAMES, TERMINAL_EXEC_STATUS } from '@/components/StatusTag.vue'
import { useExecutionPolling } from '@/composables/useExecutionPolling'
import { wsClient } from '@/ws/stomp'
import { formatBytes, formatDateTime, formatDuration } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const executionId = computed(() => Number(route.params.id))
const invalidId = computed(() => !Number.isFinite(executionId.value))

const loading = ref(false)
const detail = ref<ExecutionDetail | null>(null)
const stages = ref<ExecutionStage[]>([])
const snapshot = ref<SnapshotInfo | null>(null)
const selectedStage = ref<StageCode | null>(null)
const snapshotVisible = ref(false)
const logVisible = ref(false)

// 窄屏下 4 列会挤压成竖排单字，按视口宽度降列
const descColumns = ref(4)
function syncDescColumns() {
  const w = window.innerWidth
  descColumns.value = w >= 1200 ? 4 : w >= 768 ? 3 : 2
}

const selectedStageName = computed(() =>
  selectedStage.value ? STAGE_NAMES[selectedStage.value] : ''
)

const isTerminal = computed(() =>
  detail.value ? TERMINAL_EXEC_STATUS.includes(detail.value.status) : true
)

const stepItems = computed(() =>
  stages.value.map((s) => ({
    stageCode: s.stageCode,
    stageName: s.stageName,
    seq: s.seq,
    status: s.status,
    durationMs: s.durationMs
  }))
)

const { start: startPolling, stop: stopPolling } = useExecutionPolling({
  interval: 5000,
  shouldPoll: () => !isTerminal.value,
  onPoll: () => refresh(false)
})

let unsubscribeWs: (() => void) | null = null

async function refresh(showLoading = true) {
  if (invalidId.value) return
  if (showLoading) loading.value = true
  try {
    const [d, s] = await Promise.all([getExecution(executionId.value), getStages(executionId.value)])
    detail.value = d
    stages.value = s
    if (!selectedStage.value) {
      // 默认选中当前阶段，其次第一个失败/运行中阶段
      selectedStage.value =
        d.currentStage ??
        s.find((x) => x.status === 'FAILED')?.stageCode ??
        s.find((x) => x.status === 'RUNNING')?.stageCode ??
        s[0]?.stageCode ??
        null
    }
  } finally {
    loading.value = false
  }
  if (isTerminal.value) {
    stopPolling()
    if (!snapshot.value) {
      snapshot.value = await getSnapshot(executionId.value).catch(() => null)
    }
  } else {
    startPolling()
  }
}

function subscribeWs() {
  if (invalidId.value) return
  unsubscribeWs = wsClient.subscribe(`/topic/execution/${executionId.value}`, (body) => {
    const msg = body as WsStatusMessage
    if (msg.type !== 'STATUS') return
    void refresh(false)
  })
}

async function cancel() {
  if (!detail.value) return
  await ElMessageBox.prompt('可填写取消原因（不超过 256 字）', `取消执行 #${detail.value.id}`, {
    type: 'warning',
    inputPlaceholder: '取消原因（可选）'
  })
    .then(async ({ value }) => {
      await cancelExecution(detail.value!.id, value || undefined)
      ElMessage.success('已取消')
      refresh()
    })
    .catch(() => undefined)
}

async function retry() {
  if (!detail.value) return
  await ElMessageBox.confirm(
    `将基于执行 #${detail.value.id} 从失败阶段创建新的执行，是否继续？`,
    '重试',
    { type: 'warning' }
  )
    .then(async () => {
      const res = await retryExecution(detail.value!.id)
      ElMessage.success(`已创建重试执行 #${res.newExecutionId}`)
      router.push(`/executions/${res.newExecutionId}`)
    })
    .catch(() => undefined)
}

function viewLogs(stage: ExecutionStage) {
  selectedStage.value = stage.stageCode
  logVisible.value = true
}

function goPipeline() {
  if (detail.value) router.push(`/pipelines/${detail.value.pipelineId}/edit`)
}

// 弹窗打开时锁定背景滚动（body + main 均锁定），关闭后恢复
function setLogScrollLock(lock: boolean) {
  document.body.style.overflow = lock ? 'hidden' : ''
  const main = document.querySelector('.main') as HTMLElement | null
  if (main) main.style.overflow = lock ? 'hidden' : 'auto'
}

watch(
  () => route.params.id,
  () => {
    if (invalidId.value) {
      router.replace('/executions')
      return
    }
    selectedStage.value = null
    snapshot.value = null
    refresh()
  }
)

onMounted(async () => {
  if (invalidId.value) {
    router.replace('/executions')
    return
  }
  syncDescColumns()
  window.addEventListener('resize', syncDescColumns)
  await refresh()
  subscribeWs()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', syncDescColumns)
  unsubscribeWs?.()
  stopPolling()
})
</script>

<template>
  <div class="page-container" v-loading="loading">
    <div class="page-card head-card">
      <div class="page-head">
        <div>
          <h2>
            执行 #{{ detail?.id ?? '-' }}
            <StatusTag v-if="detail" :status="detail.status" />
          </h2>
          <div class="text-sub">
            {{ detail?.pipelineName || detail?.pipelineKey }}
            <span v-if="detail" class="mono"> · {{ detail.pipelineKey }} · 构建号 {{ detail.buildNo }}</span>
          </div>
        </div>
        <div class="head-actions">
          <el-button @click="router.push('/executions')">返回列表</el-button>
          <PermissionButton :roles="['ADMIN', 'DEVELOPER']">
            <el-button @click="goPipeline">查看流水线</el-button>
            <el-button v-if="detail && !isTerminal" type="warning" @click="cancel">取消执行</el-button>
            <el-button
              v-if="detail && (detail.status === 'FAILED' || detail.status === 'CANCELED')"
              type="success"
              @click="retry"
            >
              重试
            </el-button>
          </PermissionButton>
          <el-button @click="() => refresh()">刷新</el-button>
        </div>
      </div>

      <el-alert
        v-if="detail && detail.status === 'WAITING_APPROVAL'"
        type="warning"
        :closable="false"
        show-icon
        title="生产环境部署等待审批，审批通过后执行会自动继续"
        class="approval-tip"
      >
        <el-button link type="primary" @click="router.push('/approvals')">前往审批中心</el-button>
      </el-alert>

      <el-alert
        v-if="detail && detail.needManual"
        type="error"
        :closable="false"
        show-icon
        title="该执行已被标记为需要人工处理"
        class="approval-tip"
      />

      <StageSteps :stages="stepItems" :current-stage="detail?.currentStage" class="steps" />

      <el-descriptions v-if="detail" :column="descColumns" border size="small">
        <el-descriptions-item label="流水线">{{ detail.pipelineName || detail.pipelineKey }}</el-descriptions-item>
        <el-descriptions-item label="环境">{{ detail.envCode }}</el-descriptions-item>
        <el-descriptions-item label="构建号">{{ detail.buildNo }}</el-descriptions-item>
        <el-descriptions-item label="类型">
          {{ detail.execType === 'ROLLBACK' ? '回滚' : '正常' }}
        </el-descriptions-item>
        <el-descriptions-item label="触发方式">
          {{ detail.triggerType }}
          <span v-if="detail.triggeredByName" class="text-sub"> / {{ detail.triggeredByName }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="版本">{{ detail.version || '-' }}</el-descriptions-item>
        <el-descriptions-item label="镜像" :span="2">
          <span class="mono">{{ detail.image || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="开始时间">{{ formatDateTime(detail.startTime) }}</el-descriptions-item>
        <el-descriptions-item label="结束时间">{{ formatDateTime(detail.endTime) }}</el-descriptions-item>
        <el-descriptions-item label="耗时">{{ formatDuration(detail.durationMs) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.parentExecutionId" label="父执行">
          <el-button link type="primary" @click="router.push(`/executions/${detail.parentExecutionId}`)">
            #{{ detail.parentExecutionId }}
          </el-button>
        </el-descriptions-item>
        <el-descriptions-item v-if="detail.errorCode" label="错误" :span="2">
          <span class="error-text">{{ detail.errorCode }}: {{ detail.errorMsg || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item v-if="detail.cancelReason" label="取消原因" :span="2">
          {{ detail.cancelReason }}
        </el-descriptions-item>
        <el-descriptions-item v-if="snapshot" label="版本快照" :span="2">
          <el-button link type="primary" @click="snapshotVisible = true">
            {{ snapshot.version }} / {{ snapshot.image || '-' }}
          </el-button>
        </el-descriptions-item>
      </el-descriptions>
    </div>

    <div class="page-card stage-card">
      <div class="card-title">阶段详情</div>
      <el-table :data="stages" border size="small">
        <el-table-column prop="seq" label="#" width="50" />
        <el-table-column label="阶段" min-width="110">
          <template #default="{ row }">
            {{ row.stageName || STAGE_NAMES[row.stageCode as StageCode] }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <StatusTag :status="row.status" kind="stage" />
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="100">
          <template #default="{ row }">{{ formatDuration(row.durationMs) }}</template>
        </el-table-column>
        <el-table-column label="退出码" width="80">
          <template #default="{ row }">{{ row.exitCode ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="日志" width="130">
          <template #default="{ row }">
            {{ row.logLines ?? 0 }} 行 / {{ formatBytes(row.logSize) }}
            <span v-if="row.shardCount" class="text-sub">（{{ row.shardCount }} 分片）</span>
          </template>
        </el-table-column>
        <el-table-column label="错误" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.errorCode" class="error-text">
              {{ row.errorCode }}: {{ row.errorMsg || '-' }}
            </span>
            <span v-else class="text-sub">-</span>
          </template>
        </el-table-column>
        <el-table-column label="开始时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :disabled="row.status === 'NOT_STARTED'"
              @click="viewLogs(row)"
            >
              查看日志
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog
      v-model="logVisible"
      :title="`执行日志${selectedStageName ? ' · ' + selectedStageName : ''}`"
      width="min(1000px, 94vw)"
      top="5vh"
      destroy-on-close
      lock-scroll
      append-to-body
      class="log-dialog"
      @opened="setLogScrollLock(true)"
      @closed="setLogScrollLock(false)"
    >
      <div class="log-dialog-body">
        <div class="log-dialog-head">
          <el-radio-group v-model="selectedStage" size="small">
            <el-radio-button
              v-for="s in stages"
              :key="s.stageCode"
              :value="s.stageCode"
              :disabled="s.status === 'NOT_STARTED'"
            >
              {{ STAGE_NAMES[s.stageCode] }}
            </el-radio-button>
          </el-radio-group>
        </div>
        <div class="log-dialog-terminal">
          <LogViewer
            v-if="selectedStage"
            :key="selectedStage"
            :execution-id="executionId"
            :stage-code="selectedStage"
            :is-terminal="isTerminal"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="logVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="snapshotVisible" title="版本快照" width="520px" append-to-body>
      <el-descriptions v-if="snapshot" :column="1" border size="small">
        <el-descriptions-item label="快照ID">{{ snapshot.releaseId }}</el-descriptions-item>
        <el-descriptions-item label="版本">{{ snapshot.version }}</el-descriptions-item>
        <el-descriptions-item label="镜像">{{ snapshot.image }}</el-descriptions-item>
        <el-descriptions-item label="Digest">
          <span class="mono">{{ snapshot.imageDigest || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="发布时间">{{ formatDateTime(snapshot.releaseTime) }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="snapshotVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head-card {
  margin-bottom: 16px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h2 {
  margin: 0 0 6px;
  font-size: 18px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.head-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.approval-tip {
  margin-bottom: 12px;
}
.steps {
  margin: 8px 0 20px;
}
.stage-card {
  margin-bottom: 16px;
}
.log-dialog-head {
  margin-bottom: 12px;
  flex-shrink: 0;
}
.log-dialog-body {
  display: flex;
  flex-direction: column;
  height: 72vh;
  min-height: 340px;
}
.log-dialog-terminal {
  flex: 1;
  min-height: 0;
}
.card-title {
  font-size: 15px;
  font-weight: 600;
}
.error-text {
  color: #f56c6c;
}
.stage-status {
  font-size: 12px;
}
</style>
