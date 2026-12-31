<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Edit, Tickets } from '@element-plus/icons-vue'
import {
  getServiceDetail,
  getServiceStatusHistory,
  listServiceOperations,
  submitServiceOp
} from '@/api/service'
import { listEnvs } from '@/api/env'
import { useUserStore } from '@/stores/user'
import ServiceLogPanel from '@/components/ServiceLogPanel.vue'
import ServiceFormDialog from '@/components/ServiceFormDialog.vue'
import { useChart } from '@/components/chart'
import { deployTypeLabel, operationLabel, opResultMeta, statusMeta } from '@/utils/serviceStatus'
import { uuid } from '@/utils/mask'
import type { ServiceDetail, ServiceOperationRecord, ServiceStatusPoint } from '@/api/types'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const id = Number(route.params.id)
const invalidId = !Number.isFinite(id)
const detail = ref<ServiceDetail | null>(null)
const history = ref<ServiceStatusPoint[]>([])
const ops = ref<ServiceOperationRecord[]>([])
const loading = ref(false)
const rangeHours = ref(6)

const isProduction = ref(false)
const canOperate = computed(() => userStore.role === 'ADMIN' || userStore.role === 'DEVELOPER')

const statusText = computed(() => (detail.value ? statusMeta(detail.value.currentStatus).text : ''))
const statusColor = computed(() => (detail.value ? statusMeta(detail.value.currentStatus).color : '#909399'))

function healthText(): { text: string; ok: boolean } {
  const code = detail.value?.lastSnapshot?.healthCode
  if (!code) return { text: '未配置', ok: false }
  const n = Number(code)
  if (n >= 200 && n < 400) return { text: `通过 (${code})`, ok: true }
  return { text: `异常 (${code})`, ok: false }
}

function uptimeText(): string {
  const started = detail.value?.lastSnapshot?.startedAt
  if (!started) return '-'
  const start = new Date(started).getTime()
  if (!Number.isFinite(start)) return '-'
  const diff = Math.max(0, Date.now() - start)
  const d = Math.floor(diff / 86400000)
  const h = Math.floor((diff % 86400000) / 3600000)
  const m = Math.floor((diff % 3600000) / 60000)
  if (d > 0) return `${d}天 ${h}小时`
  if (h > 0) return `${h}小时 ${m}分`
  return `${m}分钟`
}

async function loadDetail() {
  if (invalidId) return
  try {
    detail.value = await getServiceDetail(id)
  } catch {
    // 忽略
  }
}

async function loadHistory() {
  if (invalidId) return
  loading.value = true
  try {
    const to = new Date().toISOString()
    const from = new Date(Date.now() - rangeHours.value * 3600000).toISOString()
    history.value = await getServiceStatusHistory(id, { from, to })
  } finally {
    loading.value = false
  }
}

async function loadOps() {
  if (invalidId) return
  try {
    ops.value = await listServiceOperations(id)
  } catch {
    // 忽略
  }
}

async function loadEnvs() {
  try {
    const envs = await listEnvs()
    isProduction.value = envs.some((e) => e.envCode === detail.value?.envCode && e.isProduction === 1)
  } catch {
    // 忽略
  }
}

async function refreshAll() {
  await Promise.all([loadDetail(), loadHistory(), loadOps()])
}

// 状态曲线
const chartEl = ref<HTMLElement | null>(null)
const { render: renderChart } = useChart(chartEl, () => {
  const codes = [0, 2, 3, 4, 5, 6, 9]
  const names = codes.map((c) => statusMeta(c).text)
  return {
    tooltip: {
      trigger: 'axis',
      formatter: (params: unknown) => {
        const p = (params as Array<{ axisValue: string; data: number }>)[0]
        return `${p.axisValue}<br/>${statusMeta(p.data).text}`
      }
    },
    grid: { left: 60, right: 24, top: 20, bottom: 40 },
    xAxis: { type: 'category', data: history.value.map((h) => formatTime(h.time)), boundaryGap: false },
    yAxis: {
      type: 'category',
      data: names,
      axisLabel: { color: '#606266' }
    },
    series: [
      {
        type: 'line',
        step: 'end',
        data: history.value.map((h) => names.indexOf(statusMeta(h.status).text)),
        lineStyle: { color: '#409eff', width: 2 },
        itemStyle: { color: '#409eff' },
        symbol: 'circle',
        symbolSize: 5
      }
    ]
  }
})

function formatTime(t: string): string {
  const d = new Date(t)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

// 操作弹窗
const opVisible = ref(false)
const opForm = reactive({ operation: 'restart' as 'restart' | 'stop' | 'start', reason: '' })
const opSubmitting = ref(false)

function openOp(op: 'restart' | 'stop' | 'start') {
  opForm.operation = op
  opForm.reason = ''
  opVisible.value = true
}

async function submitOp() {
  if (opForm.reason.trim().length < 10) {
    ElMessage.warning('操作理由至少 10 个字符')
    return
  }
  opSubmitting.value = true
  try {
    const requestId = uuid()
    await submitServiceOp(id, opForm.operation, opForm.reason.trim(), requestId)
    ElMessage.success('操作已提交')
    opVisible.value = false
    // 每 3 秒轮询直到该 requestId 有结果
    const timer = window.setInterval(async () => {
      const list = await listServiceOperations(id)
      const rec = list.find((o) => o.requestId === requestId)
      if (rec && rec.result !== 0) {
        window.clearInterval(timer)
        await refreshAll()
      }
    }, 3000)
    await refreshAll()
  } finally {
    opSubmitting.value = false
  }
}

const editVisible = ref(false)
const opsVisible = ref(false)

// 轮询
let pollTimer: number | null = null
function startPoll() {
  pollTimer = window.setInterval(() => {
    if (!document.hidden) void refreshAll()
  }, 30000)
}
function onVisibility() {
  if (!document.hidden) void refreshAll()
}

onMounted(async () => {
  if (invalidId) {
    router.replace('/services')
    return
  }
  await refreshAll()
  loadEnvs()
  startPoll()
  document.addEventListener('visibilitychange', onVisibility)
})

onBeforeUnmount(() => {
  if (pollTimer !== null) window.clearInterval(pollTimer)
  document.removeEventListener('visibilitychange', onVisibility)
})

function watchRange(h: number) {
  rangeHours.value = h
  void loadHistory()
}

// history 变化后重绘曲线
watch(history, () => renderChart(), { deep: true })
</script>

<template>
  <div class="page-container">
    <div v-if="detail" class="detail">
      <div class="head-bar">
        <el-button link :icon="ArrowLeft" @click="router.back()">返回</el-button>
        <h2 class="svc-name">{{ detail.serviceName }}</h2>
        <span class="status-pill" :style="{ background: statusColor }">{{ statusText }}</span>
        <span class="mono sub">{{ detail.serviceCode }} · {{ detail.envCode }}</span>
        <div style="flex: 1" />
        <template v-if="canOperate">
          <el-button
            v-for="op in detail.availableOperations"
            :key="op"
            :type="op === 'stop' ? 'danger' : 'primary'"
            size="small"
            @click="openOp(op)"
          >
            {{ operationLabel(op) }}
          </el-button>
        </template>
        <el-button v-if="userStore.role === 'ADMIN'" size="small" :icon="Edit" @click="editVisible = true">
          编辑
        </el-button>
        <el-button size="small" :icon="Tickets" @click="opsVisible = true">操作记录</el-button>
      </div>

      <div class="meta-strip">
        <span>部署类型：{{ deployTypeLabel(detail.deployType) }}</span>
        <span>目标主机：<span class="mono">{{ detail.targetHost || '-' }}</span></span>
        <span>目标引用：<span class="mono">{{ detail.targetRef || '-' }}</span></span>
        <span>重启次数：{{ detail.lastSnapshot?.restartCount ?? 0 }}</span>
        <span>负责人：{{ detail.owner || (detail.createBy === 0 ? '系统' : '-') }}</span>
        <span>最近采集：{{ detail.lastReportTime || '-' }}</span>
      </div>

      <div class="cards">
        <div class="card">
          <div class="card-label">当前状态</div>
          <div class="card-value" :style="{ color: statusColor }">{{ statusText }}</div>
        </div>
        <div class="card">
          <div class="card-label">运行时长</div>
          <div class="card-value">{{ uptimeText() }}</div>
        </div>
        <div class="card">
          <div class="card-label">当前镜像</div>
          <div class="card-value mono" style="font-size: 14px">
            {{ detail.lastSnapshot?.image || detail.currentImage || '-' }}
          </div>
        </div>
        <div class="card">
          <div class="card-label">健康检查</div>
          <div class="card-value" :style="{ color: healthText().ok ? '#67c23a' : '#f56c6c' }">
            {{ healthText().text }}
          </div>
        </div>
      </div>

      <div class="page-card chart-card">
        <div class="chart-head">
          <span class="card-label" style="margin: 0">状态曲线</span>
          <el-radio-group v-model="rangeHours" size="small" @change="watchRange">
            <el-radio-button :value="6">近 6 小时</el-radio-button>
            <el-radio-button :value="24">近 24 小时</el-radio-button>
          </el-radio-group>
        </div>
        <div v-loading="loading" ref="chartEl" class="chart" />
      </div>

      <div class="log-block">
        <ServiceLogPanel :service-id="id" />
      </div>
    </div>

    <!-- 操作记录弹窗 -->
    <el-dialog v-model="opsVisible" title="操作记录" width="720px">
      <el-table :data="ops" size="small" border max-height="420">
        <el-table-column label="操作" width="90">
          <template #default="{ row }">{{ operationLabel(row.operation) }}</template>
        </el-table-column>
        <el-table-column label="结果" width="90">
          <template #default="{ row }">
            <el-tag :type="opResultMeta(row.result).type" size="small">
              {{ opResultMeta(row.result).text }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="理由" min-width="200" show-overflow-tooltip />
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ row.createTime || '-' }}</template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="opsVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 操作确认弹窗 -->
    <el-dialog
      v-model="opVisible"
      :title="`确认${operationLabel(opForm.operation)}`"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-alert
        v-if="opForm.operation === 'stop' && isProduction"
        title="生产环境停止操作"
        type="error"
        :closable="false"
        show-icon
        description="该服务处于生产环境，停止后无法自动恢复，请确认影响范围后再执行。"
        style="margin-bottom: 16px"
      />
      <el-form label-width="80px">
        <el-form-item label="服务">
          <span>{{ detail?.serviceName }}</span>
        </el-form-item>
        <el-form-item label="操作理由" required>
          <el-input
            v-model="opForm.reason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="请填写操作理由（至少 10 个字符）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="opVisible = false">取消</el-button>
        <el-button
          :type="opForm.operation === 'stop' ? 'danger' : 'primary'"
          :loading="opSubmitting"
          @click="submitOp"
        >
          确认{{ operationLabel(opForm.operation) }}
        </el-button>
      </template>
    </el-dialog>

    <ServiceFormDialog v-model="editVisible" :service="detail" @saved="refreshAll" />
  </div>
</template>

<style scoped>
.detail {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.head-bar {
  display: flex;
  align-items: center;
  gap: 12px;
}
.svc-name {
  margin: 0;
  font-size: 20px;
}
.status-pill {
  color: #fff;
  padding: 2px 12px;
  border-radius: 12px;
  font-size: 12px;
}
.sub {
  color: #909399;
  font-size: 13px;
}
.cards {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.card {
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  padding: 16px;
}
.card-label {
  color: #909399;
  font-size: 13px;
  margin-bottom: 8px;
}
.card-value {
  font-size: 20px;
  font-weight: 600;
  word-break: break-all;
}
.meta-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  padding: 10px 16px;
  font-size: 13px;
  color: #606266;
}
.chart-card {
  padding: 16px;
}
.chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.chart {
  width: 100%;
  height: 240px;
}
.log-block {
  height: calc(100vh - 430px);
  min-height: 420px;
  border-radius: 8px;
  overflow: hidden;
}
.mono {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}
</style>
