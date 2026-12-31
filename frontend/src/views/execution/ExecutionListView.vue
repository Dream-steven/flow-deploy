<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import dayjs from 'dayjs'
import {
  cancelExecution,
  createExecution,
  listExecutions,
  retryExecution
} from '@/api/execution'
import { listPipelines } from '@/api/pipeline'
import { listEnvs } from '@/api/env'
import type {
  Env,
  ExecType,
  ExecutionListItem,
  PipelineListItem,
  RefType,
  StageCode,
  TriggerType
} from '@/api/types'
import { usePagination } from '@/composables/usePagination'
import { useExecutionPolling } from '@/composables/useExecutionPolling'
import { debounce } from '@/utils/debounce'
import StatusTag from '@/components/StatusTag.vue'
import {
  NON_TERMINAL_EXEC_STATUS,
  STAGE_NAMES,
  execStatusMap
} from '@/components/StatusTag.vue'
import PermissionButton from '@/components/PermissionButton.vue'
import { formatDateTime, formatDuration } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const list = ref<ExecutionListItem[]>([])
const { state: pagination, setTotal } = usePagination()

const filters = reactive({
  pipelineKey: '',
  envCode: undefined as string | undefined,
  status: undefined as string | undefined,
  execType: undefined as string | undefined,
  dateRange: [
    dayjs().subtract(7, 'day').format('YYYY-MM-DD'),
    dayjs().format('YYYY-MM-DD')
  ] as string[]
})

const pipelines = ref<PipelineListItem[]>([])
const envs = ref<Env[]>([])

const EXEC_TYPE_LABEL: Record<ExecType, string> = { NORMAL: '正常', ROLLBACK: '回滚' }
const TRIGGER_LABEL: Record<TriggerType, string> = {
  MANUAL: '手动',
  CRON: '定时',
  WEBHOOK: 'Webhook',
  RETRY: '重试'
}

const shouldPoll = () =>
  list.value.some((item) => NON_TERMINAL_EXEC_STATUS.includes(item.status))

const { start: startPolling } = useExecutionPolling({
  interval: 10000,
  shouldPoll,
  onPoll: load
})

async function load() {
  loading.value = true
  try {
    const res = await listExecutions({
      page: pagination.page,
      size: pagination.size,
      pipelineKey: filters.pipelineKey || undefined,
      envCode: filters.envCode,
      status: filters.status,
      execType: filters.execType,
      from: filters.dateRange?.[0],
      to: filters.dateRange?.[1]
    })
    list.value = res.list
    setTotal(res.total)
  } finally {
    loading.value = false
  }
  startPolling()
}

async function loadOptions() {
  const [p, e] = await Promise.all([listPipelines({ page: 1, size: 100 }), listEnvs()])
  pipelines.value = p.list
  envs.value = e
}

function search() {
  pagination.page = 1
  load()
}

const debouncedSearch = debounce(search, 400)

function goDetail(row: ExecutionListItem) {
  router.push(`/executions/${row.id}`)
}

// ---------- 提交执行 ----------
const createVisible = ref(false)
const creating = ref(false)
const createForm = reactive({
  pipelineId: undefined as number | undefined,
  envCode: '',
  refType: 'BRANCH' as RefType,
  refValue: '',
  version: '',
  remark: ''
})

function openCreate() {
  createForm.pipelineId = undefined
  createForm.envCode = ''
  createForm.refType = 'BRANCH'
  createForm.refValue = ''
  createForm.version = ''
  createForm.remark = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!createForm.pipelineId) {
    ElMessage.warning('请选择流水线')
    return
  }
  if (!createForm.envCode) {
    ElMessage.warning('请选择环境')
    return
  }
  creating.value = true
  const pipelineId = createForm.pipelineId
  try {
    const res = await createExecution(pipelineId, {
      envCode: createForm.envCode,
      refType: createForm.refType,
      refValue: createForm.refValue || undefined,
      version: createForm.version || undefined,
      remark: createForm.remark || undefined
    })
    createVisible.value = false
    ElMessage.success(`已提交执行 #${res.executionId}`)
    router.push(`/executions/${res.executionId}`)
  } finally {
    creating.value = false
  }
}

// ---------- 取消 / 重试 ----------
async function cancel(row: ExecutionListItem) {
  await ElMessageBox.prompt('可填写取消原因（不超过 256 字）', `取消执行 #${row.id}`, {
    type: 'warning',
    inputPlaceholder: '取消原因（可选）',
    inputValidator: (value: string) => (value && value.length > 256 ? '不超过 256 字' : true)
  })
    .then(async ({ value }) => {
      await cancelExecution(row.id, value || undefined)
      ElMessage.success('已取消')
      load()
    })
    .catch(() => undefined)
}

async function retry(row: ExecutionListItem) {
  await ElMessageBox.confirm(
    `将基于执行 #${row.id} 从失败阶段创建一个新的执行，是否继续？`,
    '重试',
    { type: 'warning' }
  )
    .then(async () => {
      const res = await retryExecution(row.id)
      ElMessage.success(`已创建重试执行 #${res.newExecutionId}`)
      router.push(`/executions/${res.newExecutionId}`)
    })
    .catch(() => undefined)
}

function canCancel(row: ExecutionListItem): boolean {
  return NON_TERMINAL_EXEC_STATUS.includes(row.status)
}

function canRetry(row: ExecutionListItem): boolean {
  return row.status === 'FAILED' || row.status === 'CANCELED'
}

onMounted(async () => {
  await loadOptions()
  await load()
})
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.pipelineKey"
          placeholder="流水线标识"
          clearable
          style="width: 200px"
          @input="debouncedSearch"
          @clear="search"
        />
        <el-select v-model="filters.envCode" placeholder="环境" clearable style="width: 140px" @change="search">
          <el-option v-for="e in envs" :key="e.envCode" :label="e.envName" :value="e.envCode" />
        </el-select>
        <el-select v-model="filters.status" placeholder="状态" clearable style="width: 140px" @change="search">
          <el-option
            v-for="(item, key) in execStatusMap"
            :key="key"
            :label="item.label"
            :value="key"
          />
        </el-select>
        <el-select v-model="filters.execType" placeholder="类型" clearable style="width: 120px" @change="search">
          <el-option label="正常" value="NORMAL" />
          <el-option label="回滚" value="ROLLBACK" />
        </el-select>
        <el-date-picker
          v-model="filters.dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
          @change="search"
        />
        <div style="flex: 1" />
        <PermissionButton :roles="['ADMIN', 'DEVELOPER']">
          <el-button type="primary" @click="openCreate">提交执行</el-button>
        </PermissionButton>
      </div>

      <el-table v-loading="loading" :data="list" border height="calc(100vh - 250px)">
        <el-table-column prop="id" label="执行ID" width="90" />
        <el-table-column label="流水线" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <div>{{ row.pipelineName || row.pipelineKey }}</div>
            <div class="text-sub mono">{{ row.pipelineKey }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="envCode" label="环境" width="100" />
        <el-table-column prop="buildNo" label="构建号" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <StatusTag :status="row.status" />
          </template>
        </el-table-column>
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag :type="row.execType === 'ROLLBACK' ? 'warning' : 'info'" size="small">
              {{ EXEC_TYPE_LABEL[row.execType as ExecType] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="触发" width="130">
          <template #default="{ row }">
            <div>{{ TRIGGER_LABEL[row.triggerType as TriggerType] }}</div>
            <div class="text-sub">{{ row.triggeredByName || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="当前阶段" width="110">
          <template #default="{ row }">
            {{ row.currentStage ? STAGE_NAMES[row.currentStage as StageCode] : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="版本 / 镜像" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="mono">{{ row.version || '-' }}</div>
            <div class="text-sub mono">{{ row.image || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="100">
          <template #default="{ row }">{{ formatDuration(row.durationMs) }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDetail(row)">详情</el-button>
            <PermissionButton :roles="['ADMIN', 'DEVELOPER']">
              <el-button v-if="canCancel(row)" link type="warning" @click="cancel(row)">取消</el-button>
              <el-button v-if="canRetry(row)" link type="success" @click="retry(row)">重试</el-button>
            </PermissionButton>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap">
        <el-pagination
          v-model:current-page="pagination.page"
          v-model:page-size="pagination.size"
          :total="pagination.total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </div>

    <el-dialog v-model="createVisible" title="提交执行" width="520px">
      <el-form label-width="100px">
        <el-form-item label="流水线" required>
          <el-select v-model="createForm.pipelineId" filterable placeholder="选择流水线" style="width: 100%">
            <el-option
              v-for="p in pipelines.filter((x) => x.status === 1)"
              :key="p.id"
              :label="`${p.name} (${p.pipelineKey})`"
              :value="p.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="环境" required>
          <el-select v-model="createForm.envCode" placeholder="选择环境" style="width: 100%">
            <el-option
              v-for="e in envs.filter((x) => x.enabled === 1)"
              :key="e.envCode"
              :label="`${e.envName}${e.isProduction === 1 ? '（生产，需审批）' : ''}`"
              :value="e.envCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="引用类型">
          <el-radio-group v-model="createForm.refType">
            <el-radio-button value="BRANCH">分支</el-radio-button>
            <el-radio-button value="TAG">Tag</el-radio-button>
            <el-radio-button value="COMMIT">Commit</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="引用值">
          <el-input v-model="createForm.refValue" placeholder="留空则使用流水线默认分支" />
        </el-form-item>
        <el-form-item label="版本号">
          <el-input v-model="createForm.version" placeholder="留空由平台生成" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" type="textarea" :rows="2" maxlength="256" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
