<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { listApprovals } from '@/api/approval'
import type { ApprovalListItem, Decision, StageCode } from '@/api/types'
import ApprovalDialog from '@/components/ApprovalDialog.vue'
import { usePagination } from '@/composables/usePagination'
import { useExecutionPolling } from '@/composables/useExecutionPolling'
import { STAGE_NAMES } from '@/components/StatusTag.vue'
import { formatDateTime } from '@/utils/format'
import { wsClient } from '@/ws/stomp'

const router = useRouter()
const loading = ref(false)
const list = ref<ApprovalListItem[]>([])
const { state: pagination, setTotal } = usePagination()

const filters = reactive({
  decision: 'PENDING' as string | undefined,
  scope: 'MINE' as 'MINE' | 'ALL',
  dateRange: [
    dayjs().subtract(30, 'day').format('YYYY-MM-DD'),
    dayjs().format('YYYY-MM-DD')
  ] as string[]
})

const DECISION_MAP: Record<Decision, { label: string; type: 'warning' | 'success' | 'danger' }> = {
  PENDING: { label: '待审批', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' }
}

const { start: startPolling } = useExecutionPolling({
  interval: 60000,
  shouldPoll: () => true,
  onPoll: load
})

let unsubscribeWs: (() => void) | null = null

async function load() {
  loading.value = true
  try {
    const res = await listApprovals({
      page: pagination.page,
      size: pagination.size,
      decision: filters.decision || undefined,
      scope: filters.scope,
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

function search() {
  pagination.page = 1
  load()
}

function goDetail(row: ApprovalListItem) {
  router.push(`/approvals/${row.id}`)
}

// ---------- 审批动作 ----------
const dialogVisible = ref(false)
const dialogMode = ref<'approve' | 'reject'>('approve')
const activeApproval = ref<ApprovalListItem | null>(null)

function openDecision(row: ApprovalListItem, mode: 'approve' | 'reject') {
  activeApproval.value = row
  dialogMode.value = mode
  dialogVisible.value = true
}

function onDecided() {
  load()
}

onMounted(async () => {
  await load()
  unsubscribeWs = wsClient.subscribe('/user/queue/approval', () => {
    load()
  })
})

onBeforeUnmount(() => {
  unsubscribeWs?.()
})
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <el-select v-model="filters.decision" placeholder="审批状态" clearable style="width: 140px" @change="search">
          <el-option label="待审批" value="PENDING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已驳回" value="REJECTED" />
        </el-select>
        <el-radio-group v-model="filters.scope" @change="search">
          <el-radio-button value="MINE">我的</el-radio-button>
          <el-radio-button value="ALL">全部</el-radio-button>
        </el-radio-group>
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
      </div>

      <el-table v-loading="loading" :data="list" border height="calc(100vh - 250px)">
        <el-table-column prop="id" label="审批单" width="90" />
        <el-table-column label="流水线" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <div>{{ row.pipelineName || row.pipelineKey }}</div>
            <div class="text-sub mono">{{ row.pipelineKey }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="envCode" label="环境" width="100" />
        <el-table-column label="构建号" width="90">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/executions/${row.executionId}`)">
              #{{ row.buildNo }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ row.version || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="审批阶段" width="110">
          <template #default="{ row }">
            {{ STAGE_NAMES[row.thresholdStage as StageCode] || row.thresholdStage }}
          </template>
        </el-table-column>
        <el-table-column prop="applicantName" label="申请人" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="DECISION_MAP[row.decision as Decision].type" size="small">
              {{ DECISION_MAP[row.decision as Decision].label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.applyTime) }}</template>
        </el-table-column>
        <el-table-column label="超时时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.expireTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDetail(row)">详情</el-button>
            <el-button
              v-if="row.decision === 'PENDING'"
              link
              type="success"
              @click="openDecision(row, 'approve')"
            >
              通过
            </el-button>
            <el-button
              v-if="row.decision === 'PENDING'"
              link
              type="danger"
              @click="openDecision(row, 'reject')"
            >
              驳回
            </el-button>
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

    <ApprovalDialog
      v-if="activeApproval"
      v-model="dialogVisible"
      :approval-id="activeApproval.id"
      :mode="dialogMode"
      :execution-id="activeApproval.executionId"
      @success="onDecided"
    />
  </div>
</template>

<style scoped>
.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
