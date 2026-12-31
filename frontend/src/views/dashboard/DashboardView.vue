<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import dayjs from 'dayjs'
import {
  CircleCheckFilled,
  CircleCloseFilled,
  Odometer,
  Stamp,
  Timer,
  WarningFilled
} from '@element-plus/icons-vue'
import {
  getDurationDistribution,
  getStageFailure,
  getSuccessTrend,
  getSummary
} from '@/api/dashboard'
import { listEnvs } from '@/api/env'
import { listPipelines } from '@/api/pipeline'
import type {
  DashboardSummary,
  DurationDistributionResult,
  Env,
  PipelineListItem,
  StageFailureResult,
  SuccessTrendResult
} from '@/api/types'
import SuccessTrendChart from '@/components/SuccessTrendChart.vue'
import DurationChart from '@/components/DurationChart.vue'
import StageFailureChart from '@/components/StageFailureChart.vue'
import { useExecutionPolling } from '@/composables/useExecutionPolling'
import { formatDuration, formatPercent } from '@/utils/format'

const filters = reactive({
  dateRange: [dayjs().subtract(30, 'day').format('YYYY-MM-DD'), dayjs().format('YYYY-MM-DD')] as string[],
  pipelineId: undefined as number | undefined,
  envCode: undefined as string | undefined,
  granularity: 'DAY' as 'DAY' | 'WEEK',
  dimension: 'PIPELINE' as 'PIPELINE' | 'ENV' | 'STAGE'
})

const loading = ref(false)
const summary = ref<DashboardSummary | null>(null)
const trend = ref<SuccessTrendResult | null>(null)
const duration = ref<DurationDistributionResult | null>(null)
const stageFailure = ref<StageFailureResult | null>(null)

const pipelines = ref<PipelineListItem[]>([])
const envs = ref<Env[]>([])

const metrics = [
  { key: 'totalExecutions', label: '总执行次数', icon: Odometer, color: '#409eff' },
  { key: 'successRate', label: '成功率', icon: CircleCheckFilled, color: '#67c23a', percent: true },
  { key: 'failedCount', label: '失败次数', icon: CircleCloseFilled, color: '#f56c6c' },
  { key: 'avgDurationMs', label: '平均耗时', icon: Timer, color: '#909399', duration: true },
  { key: 'waitingApprovalCount', label: '待审批', icon: Stamp, color: '#e6a23c' },
  { key: 'needManualCount', label: '待人工处理', icon: WarningFilled, color: '#e6a23c' }
]

async function loadOptions() {
  const [p, e] = await Promise.all([
    listPipelines({ page: 1, size: 100 }),
    listEnvs()
  ])
  pipelines.value = p.list
  envs.value = e
}

function baseQuery() {
  return {
    pipelineId: filters.pipelineId,
    envCode: filters.envCode,
    from: filters.dateRange[0],
    to: filters.dateRange[1]
  }
}

async function load() {
  loading.value = true
  try {
    const [s, t, d, f] = await Promise.all([
      getSummary(baseQuery()),
      getSuccessTrend({ ...baseQuery(), granularity: filters.granularity }),
      getDurationDistribution({ ...baseQuery(), dimension: filters.dimension }),
      getStageFailure(baseQuery())
    ])
    summary.value = s
    trend.value = t
    duration.value = d
    stageFailure.value = f
  } finally {
    loading.value = false
  }
}

// 自动刷新：30s 一次，页面隐藏时暂停
const { start: startAuto, stop: stopAuto } = useExecutionPolling({
  interval: 30000,
  shouldPoll: () => true,
  onPoll: () => load()
})

function metricValue(key: string): string {
  if (!summary.value) return '-'
  if (key === 'successRate') return formatPercent(summary.value.successRate)
  if (key === 'avgDurationMs') return formatDuration(summary.value.avgDurationMs)
  return String((summary.value as unknown as Record<string, number>)[key] ?? 0)
}

function metricTone(key: string): string {
  if (key === 'successRate') return 'success'
  if (key === 'failedCount') return 'danger'
  if (key === 'waitingApprovalCount' || key === 'needManualCount') return 'warning'
  return ''
}

onMounted(async () => {
  await loadOptions()
  await load()
  startAuto()
})

onBeforeUnmount(stopAuto)
</script>

<template>
  <div class="page-container" v-loading="loading">
    <div class="page-card filter-card">
      <div class="filter-bar">
        <el-date-picker
          v-model="filters.dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          @change="load"
        />
        <el-select
          v-model="filters.pipelineId"
          placeholder="流水线"
          clearable
          filterable
          style="width: 220px"
          @change="load"
        >
          <el-option v-for="p in pipelines" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
        <el-select v-model="filters.envCode" placeholder="环境" clearable style="width: 160px" @change="load">
          <el-option v-for="e in envs" :key="e.envCode" :label="e.envName" :value="e.envCode" />
        </el-select>
        <el-radio-group v-model="filters.granularity" @change="load">
          <el-radio-button value="DAY">按日</el-radio-button>
          <el-radio-button value="WEEK">按周</el-radio-button>
        </el-radio-group>
        <el-select v-model="filters.dimension" style="width: 150px" @change="load">
          <el-option label="按流水线" value="PIPELINE" />
          <el-option label="按环境" value="ENV" />
          <el-option label="按阶段" value="STAGE" />
        </el-select>
      </div>
    </div>

    <el-row :gutter="16" class="metric-row">
      <el-col v-for="m in metrics" :key="m.key" :span="4">
        <div class="metric-card">
          <div class="metric-icon" :style="{ background: m.color + '1a', color: m.color }">
            <el-icon><component :is="m.icon" /></el-icon>
          </div>
          <div class="metric-value" :class="metricTone(m.key)">{{ metricValue(m.key) }}</div>
          <div class="metric-label">{{ m.label }}</div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="chart-row">
      <el-col :span="16">
        <div class="page-card">
          <div class="card-title">成功率趋势</div>
          <SuccessTrendChart :points="trend?.points ?? []" />
        </div>
      </el-col>
      <el-col :span="8">
        <div class="page-card">
          <div class="card-title">耗时分布</div>
          <DurationChart :series="duration?.series ?? []" />
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="chart-row">
      <el-col :span="12">
        <div class="page-card">
          <div class="card-title">阶段失败分布</div>
          <StageFailureChart :items="stageFailure?.items ?? []" />
        </div>
      </el-col>
      <el-col :span="12">
        <div class="page-card">
          <div class="card-title">阶段失败明细</div>
          <el-table :data="stageFailure?.items ?? []" size="small" border>
            <el-table-column prop="stageName" label="阶段" />
            <el-table-column prop="failedCount" label="失败次数" width="100" />
            <el-table-column label="失败率" width="120">
              <template #default="{ row }">{{ formatPercent(row.failureRate) }}</template>
            </el-table-column>
          </el-table>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.filter-card {
  margin-bottom: 16px;
}
.filter-card .filter-bar {
  margin-bottom: 0;
}
.metric-row {
  margin-bottom: 16px;
}
.metric-card {
  background: #fff;
  border-radius: 10px;
  padding: 18px 16px;
  text-align: center;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.06), 0 4px 14px rgba(16, 24, 40, 0.04);
  transition: transform 0.25s ease, box-shadow 0.25s ease;
}
.metric-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 6px 16px rgba(16, 24, 40, 0.1);
}
.metric-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  margin: 0 auto 10px;
}
.metric-value {
  font-size: 26px;
  font-weight: 700;
  color: #303133;
}
.metric-value.success {
  color: #67c23a;
}
.metric-value.danger {
  color: #f56c6c;
}
.metric-value.warning {
  color: #e6a23c;
}
.metric-label {
  margin-top: 6px;
  color: #909399;
  font-size: 13px;
}
.chart-row {
  margin-bottom: 16px;
}
.chart-row :deep(.el-col) > .page-card {
  height: 100%;
}
.card-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
}
</style>
