<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getApproval } from '@/api/approval'
import type { ApprovalDetail, Decision, StageCode } from '@/api/types'
import ApprovalDialog from '@/components/ApprovalDialog.vue'
import StatusTag from '@/components/StatusTag.vue'
import { STAGE_NAMES } from '@/components/StatusTag.vue'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const approvalId = computed(() => Number(route.params.id))

const loading = ref(false)
const detail = ref<ApprovalDetail | null>(null)

const DECISION_MAP: Record<Decision, { label: string; type: 'warning' | 'success' | 'danger' }> = {
  PENDING: { label: '待审批', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' }
}

async function load() {
  loading.value = true
  try {
    detail.value = await getApproval(approvalId.value)
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const dialogMode = ref<'approve' | 'reject'>('approve')

function openDecision(mode: 'approve' | 'reject') {
  dialogMode.value = mode
  dialogVisible.value = true
}

function onDecided() {
  load()
}

onMounted(load)
</script>

<template>
  <div class="page-container" v-loading="loading">
    <div class="page-card">
      <div class="page-head">
        <div>
          <h2>审批单 #{{ detail?.id ?? '-' }}</h2>
          <div class="text-sub">
            {{ detail?.pipelineName || detail?.pipelineKey }}
            <span v-if="detail" class="mono"> · {{ detail.pipelineKey }}</span>
          </div>
        </div>
        <div class="head-actions">
          <el-button @click="router.push('/approvals')">返回列表</el-button>
          <el-button
            v-if="detail"
            @click="router.push(`/executions/${detail.executionId}`)"
          >
            查看执行
          </el-button>
          <el-button
            v-if="detail && detail.canDecide"
            type="success"
            @click="openDecision('approve')"
          >
            通过
          </el-button>
          <el-button
            v-if="detail && detail.canDecide"
            type="danger"
            @click="openDecision('reject')"
          >
            驳回
          </el-button>
        </div>
      </div>

      <el-alert
        v-if="detail && !detail.canDecide"
        type="info"
        :closable="false"
        show-icon
        :title="detail.blockReason || '该审批单当前不可操作（已处理或已超时）'"
        class="block-tip"
      />

      <el-descriptions v-if="detail" :column="2" border>
        <el-descriptions-item label="审批状态">
          <el-tag :type="DECISION_MAP[detail.decision].type" size="small">
            {{ DECISION_MAP[detail.decision].label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="审批阶段">
          {{ STAGE_NAMES[detail.thresholdStage as StageCode] || detail.thresholdStage }}
        </el-descriptions-item>
        <el-descriptions-item label="流水线">{{ detail.pipelineName || detail.pipelineKey }}</el-descriptions-item>
        <el-descriptions-item label="流水线标识">
          <span class="mono">{{ detail.pipelineKey }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="环境">{{ detail.envCode }}</el-descriptions-item>
        <el-descriptions-item label="构建号">#{{ detail.buildNo }}</el-descriptions-item>
        <el-descriptions-item label="版本">{{ detail.version || '-' }}</el-descriptions-item>
        <el-descriptions-item label="执行状态">
          <StatusTag
            v-if="detail.executionSummary"
            :status="detail.executionSummary.status"
          />
          <span v-else class="text-sub">-</span>
        </el-descriptions-item>
        <el-descriptions-item label="申请人">{{ detail.applicantName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="申请时间">{{ formatDateTime(detail.applyTime) }}</el-descriptions-item>
        <el-descriptions-item label="审批时间">{{ formatDateTime(detail.decideTime) }}</el-descriptions-item>
        <el-descriptions-item label="超时时间">{{ formatDateTime(detail.expireTime) }}</el-descriptions-item>
        <el-descriptions-item label="审批意见" :span="2">
          {{ detail.comment || '-' }}
        </el-descriptions-item>
      </el-descriptions>
    </div>

    <ApprovalDialog
      v-if="detail"
      v-model="dialogVisible"
      :approval-id="detail.id"
      :mode="dialogMode"
      :execution-id="detail.executionId"
      @success="onDecided"
    />
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h2 {
  margin: 0 0 6px;
  font-size: 18px;
}
.head-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.block-tip {
  margin-bottom: 12px;
}
</style>
