<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getRelease, listReleases, rollback } from '@/api/release'
import { listEnvs } from '@/api/env'
import { listPipelines } from '@/api/pipeline'
import type { Env, PipelineListItem, ReleaseDetail, ReleaseListItem } from '@/api/types'
import { usePagination } from '@/composables/usePagination'
import { debounce } from '@/utils/debounce'
import PermissionButton from '@/components/PermissionButton.vue'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const list = ref<ReleaseListItem[]>([])
const { state: pagination, setTotal } = usePagination()

const pipelines = ref<PipelineListItem[]>([])
const envs = ref<Env[]>([])

const filters = reactive({
  pipelineId: undefined as number | undefined,
  envCode: undefined as string | undefined,
  version: ''
})

async function loadOptions() {
  const [p, e] = await Promise.all([listPipelines({ page: 1, size: 100 }), listEnvs()])
  pipelines.value = p.list
  envs.value = e
}

async function load() {
  loading.value = true
  try {
    const res = await listReleases({
      page: pagination.page,
      size: pagination.size,
      pipelineId: filters.pipelineId,
      envCode: filters.envCode,
      version: filters.version || undefined
    })
    list.value = res.list
    setTotal(res.total)
  } finally {
    loading.value = false
  }
}

function search() {
  pagination.page = 1
  load()
}

const debouncedSearch = debounce(search, 400)

// ---------- 详情抽屉 ----------
const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<ReleaseDetail | null>(null)

async function openDetail(row: ReleaseListItem) {
  drawerVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getRelease(row.id)
  } finally {
    detailLoading.value = false
  }
}

// ---------- 回滚 ----------
const rollbackVisible = ref(false)
const rollbackTarget = ref<ReleaseListItem | null>(null)
const rollbackForm = reactive({ envCode: '' })
const rollingBack = ref(false)

function openRollback(row: ReleaseListItem) {
  rollbackTarget.value = row
  rollbackForm.envCode = row.envCode
  rollbackVisible.value = true
}

async function submitRollback() {
  if (!rollbackTarget.value) return
  if (!rollbackForm.envCode) {
    ElMessage.warning('请选择目标环境')
    return
  }
  const target = rollbackTarget.value
  await ElMessageBox.confirm(
    `确认将版本 ${target.version}（镜像 ${target.imageTag}）回滚到环境 ${rollbackForm.envCode}？`,
    '回滚确认',
    { type: 'warning' }
  )
    .then(async () => {
      rollingBack.value = true
      try {
        const res = await rollback(target.id, { envCode: rollbackForm.envCode })
        rollbackVisible.value = false
        ElMessage.success(`已创建回滚执行 #${res.executionId}`)
        router.push(`/executions/${res.executionId}`)
      } finally {
        rollingBack.value = false
      }
    })
    .catch(() => undefined)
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
        <el-select
          v-model="filters.pipelineId"
          placeholder="流水线"
          clearable
          filterable
          style="width: 220px"
          @change="search"
        >
          <el-option v-for="p in pipelines" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
        <el-select v-model="filters.envCode" placeholder="环境" clearable style="width: 140px" @change="search">
          <el-option v-for="e in envs" :key="e.envCode" :label="e.envName" :value="e.envCode" />
        </el-select>
        <el-input
          v-model="filters.version"
          placeholder="版本号"
          clearable
          style="width: 160px"
          @input="debouncedSearch"
          @clear="search"
        />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table v-loading="loading" :data="list" border height="calc(100vh - 250px)">
        <el-table-column prop="id" label="快照ID" width="90" />
        <el-table-column label="版本" width="150">
          <template #default="{ row }">
            <span class="mono">{{ row.version }}</span>
            <el-tag v-if="row.sourceReleaseId" size="small" type="warning" class="rollback-tag">回滚</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="流水线" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <div>{{ row.pipelineKey }}</div>
            <div class="text-sub">构建号 {{ row.buildNo }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="envCode" label="环境" width="100" />
        <el-table-column label="镜像" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="mono">{{ row.imageTag }}</div>
            <div class="text-sub mono">{{ row.imageDigest || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="执行记录" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/executions/${row.executionId}`)">
              #{{ row.executionId }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column prop="releasedByName" label="发布人" width="110" />
        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.releaseTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <PermissionButton :roles="['ADMIN', 'DEVELOPER']">
              <el-button link type="warning" @click="openRollback(row)">回滚</el-button>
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

    <el-drawer v-model="drawerVisible" title="版本快照详情" size="480px">
      <div v-loading="detailLoading">
        <el-descriptions v-if="detail" :column="1" border size="small">
          <el-descriptions-item label="快照ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="版本">{{ detail.version }}</el-descriptions-item>
          <el-descriptions-item label="流水线">{{ detail.pipelineKey }}</el-descriptions-item>
          <el-descriptions-item label="环境">{{ detail.envCode }}</el-descriptions-item>
          <el-descriptions-item label="构建号">{{ detail.buildNo }}</el-descriptions-item>
          <el-descriptions-item label="镜像">{{ detail.image }}</el-descriptions-item>
          <el-descriptions-item label="镜像 Tag">{{ detail.imageTag }}</el-descriptions-item>
          <el-descriptions-item label="Digest">
            <span class="mono">{{ detail.imageDigest || '-' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="来源快照">{{ detail.sourceReleaseId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="执行记录">
            <el-button link type="primary" @click="router.push(`/executions/${detail.executionId}`)">
              #{{ detail.executionId }}
            </el-button>
          </el-descriptions-item>
          <el-descriptions-item label="发布人">{{ detail.releasedByName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="发布时间">{{ formatDateTime(detail.releaseTime) }}</el-descriptions-item>
          <el-descriptions-item label="备注">{{ detail.remark || '-' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="detail" class="chain">
          <div class="card-title">快照链</div>
          <el-timeline>
            <el-timeline-item
              v-for="(node, idx) in detail.chain"
              :key="node.releaseId"
              :timestamp="formatDateTime(node.releaseTime)"
              :type="idx === 0 ? 'primary' : 'info'"
            >
              版本 {{ node.version }}（快照 #{{ node.releaseId }}）
              <el-tag v-if="idx === 0" size="small" type="primary">当前</el-tag>
            </el-timeline-item>
          </el-timeline>
        </div>
      </div>
    </el-drawer>

    <el-dialog v-model="rollbackVisible" title="回滚" width="480px">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="回滚会创建一个新的回滚类型执行，镜像存在性校验在部署前进行"
        class="rollback-tip"
      />
      <el-form label-width="100px">
        <el-form-item label="目标版本">
          <span class="mono">{{ rollbackTarget?.version }}</span>
        </el-form-item>
        <el-form-item label="镜像">
          <span class="mono">{{ rollbackTarget?.imageTag }}</span>
        </el-form-item>
        <el-form-item label="目标环境" required>
          <el-select v-model="rollbackForm.envCode" placeholder="选择环境" style="width: 100%">
            <el-option
              v-for="e in envs.filter((x) => x.enabled === 1)"
              :key="e.envCode"
              :label="`${e.envName}${e.isProduction === 1 ? '（生产，需审批）' : ''}`"
              :value="e.envCode"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rollbackVisible = false">取消</el-button>
        <el-button type="warning" :loading="rollingBack" @click="submitRollback">确认回滚</el-button>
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
.rollback-tag {
  margin-left: 6px;
}
.card-title {
  font-size: 15px;
  font-weight: 600;
  margin: 20px 0 12px;
}
.rollback-tip {
  margin-bottom: 12px;
}
</style>
