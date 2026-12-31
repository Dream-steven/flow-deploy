<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { disableService, listServices } from '@/api/service'
import { listEnvs } from '@/api/env'
import { useUserStore } from '@/stores/user'
import ServiceFormDialog from '@/components/ServiceFormDialog.vue'
import { deployTypeLabel, statusMeta } from '@/utils/serviceStatus'
import type { Env, ServiceListItem } from '@/api/types'

const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const list = ref<ServiceListItem[]>([])
const total = ref(0)
const envs = ref<Env[]>([])

const filter = ref({
  env: '' as string,
  status: [] as string[],
  keyword: ''
})
const page = ref(1)
const size = ref(20)

const canManage = computed(() => userStore.role === 'ADMIN')

const statusOptions = [0, 2, 3, 4, 5, 6, 9].map((code) => ({
  value: String(code),
  label: statusMeta(code).text
}))

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = {
      page: page.value,
      size: size.value
    }
    if (filter.value.env) params.env = filter.value.env
    if (filter.value.status.length > 0) params.status = filter.value.status.join(',')
    if (filter.value.keyword.trim()) params.keyword = filter.value.keyword.trim()
    const res = await listServices(params)
    list.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadEnvs() {
  try {
    envs.value = await listEnvs()
  } catch {
    // 忽略
  }
}

// 自动查询：筛选条件变化即查
watch([() => filter.value.env, () => filter.value.status, () => filter.value.keyword], () => {
  page.value = 1
  load()
})
watch(page, load)

function ownerText(row: ServiceListItem): string {
  if (row.owner) return row.owner
  return row.createBy === 0 ? '系统' : '-'
}

function imageText(row: ServiceListItem): string {
  const img = row.currentImage ?? ''
  const idx = img.lastIndexOf(':')
  return idx >= 0 ? img.slice(idx + 1) : img || '-'
}

// 轮询 30s，页面隐藏时暂停，切回立即刷一次
let pollTimer: number | null = null
function startPoll() {
  stopPoll()
  pollTimer = window.setInterval(load, 30000)
}
function stopPoll() {
  if (pollTimer !== null) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
}
function onVisibility() {
  if (document.hidden) {
    stopPoll()
  } else {
    load()
    startPoll()
  }
}

// 登记 / 编辑弹窗
const formVisible = ref(false)
const editing = ref<ServiceListItem | null>(null)
function openCreate() {
  editing.value = null
  formVisible.value = true
}
function openEdit(row: ServiceListItem) {
  editing.value = row
  formVisible.value = true
}

async function onDisable(row: ServiceListItem) {
  await ElMessageBox.confirm(`确定停用服务「${row.serviceName}」吗？停用后不再采集状态。`, '停用服务', {
    type: 'warning'
  })
    .then(async () => {
      await disableService(row.id)
      ElMessage.success('已停用')
      load()
    })
    .catch(() => undefined)
}

function goDetail(row: ServiceListItem) {
  router.push(`/services/${row.id}`)
}

onMounted(() => {
  load()
  loadEnvs()
  startPoll()
  document.addEventListener('visibilitychange', onVisibility)
})

onBeforeUnmount(() => {
  stopPoll()
  document.removeEventListener('visibilitychange', onVisibility)
})
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <el-select v-model="filter.env" placeholder="全部环境" clearable style="width: 180px">
          <el-option v-for="e in envs" :key="e.envCode" :label="e.envName" :value="e.envCode" />
        </el-select>
        <el-select v-model="filter.status" multiple collapse-tags placeholder="状态" style="width: 220px">
          <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-input
          v-model="filter.keyword"
          placeholder="服务编码 / 名称"
          clearable
          style="width: 220px"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <div style="flex: 1" />
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="canManage" type="primary" :icon="Plus" @click="openCreate">登记服务</el-button>
      </div>

      <el-table v-loading="loading" :data="list" border>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <span class="status-cell">
              <span class="status-dot" :style="{ background: statusMeta(row.currentStatus).color }" />
              <span>{{ statusMeta(row.currentStatus).text }}</span>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="服务" min-width="220">
          <template #default="{ row }">
            <el-link type="primary" @click="goDetail(row)">{{ row.serviceName }}</el-link>
            <div class="text-sub mono">{{ row.serviceCode }} · {{ row.envCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="镜像" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ imageText(row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="部署" width="100">
          <template #default="{ row }">{{ deployTypeLabel(row.deployType) }}</template>
        </el-table-column>
        <el-table-column label="重启" width="80" align="center">
          <template #default="{ row }">
            <span :class="{ 'restart-warn': (row.restartCount ?? 0) > 0 }">{{ row.restartCount ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="最近采集" width="170">
          <template #default="{ row }">{{ row.lastReportTime || '-' }}</template>
        </el-table-column>
        <el-table-column label="负责人" width="110">
          <template #default="{ row }">{{ ownerText(row) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDetail(row)">详情</el-button>
            <template v-if="canManage">
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="onDisable(row)">停用</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          background
        />
      </div>
    </div>

    <ServiceFormDialog v-model="formVisible" :service="editing" @saved="load" />
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.status-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.status-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  box-shadow: 0 0 6px rgba(0, 0, 0, 0.15);
}
.restart-warn {
  color: #f56c6c;
  font-weight: 600;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
.mono {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}
.text-sub {
  color: #909399;
  font-size: 12px;
  margin-top: 2px;
}
</style>
