<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deletePipeline, listPipelines, updatePipelineStatus } from '@/api/pipeline'
import type { PipelineListItem, StageCode } from '@/api/types'
import { usePagination } from '@/composables/usePagination'
import { debounce } from '@/utils/debounce'
import PermissionButton from '@/components/PermissionButton.vue'
import StatusTag from '@/components/StatusTag.vue'
import { STAGE_NAMES } from '@/components/StatusTag.vue'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const list = ref<PipelineListItem[]>([])
const { state: pagination, setTotal } = usePagination()

const filters = reactive({
  keyword: '',
  status: undefined as number | undefined
})

/** 模板中不能用类型注解，阶段过滤收敛到脚本里 */
function enabledStageCodes(
  summary: Array<{ stageCode: StageCode; enabled: boolean }> | undefined
): StageCode[] {
  return (summary ?? []).filter((s) => s.enabled).map((s) => s.stageCode)
}

async function load() {
  loading.value = true
  try {
    const res = await listPipelines({
      page: pagination.page,
      size: pagination.size,
      keyword: filters.keyword || undefined,
      status: filters.status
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

function goCreate() {
  router.push('/pipelines/new')
}

function goEdit(row: PipelineListItem) {
  router.push(`/pipelines/${row.id}/edit`)
}

async function toggleStatus(row: PipelineListItem) {
  const target = row.status === 1 ? 0 : 1
  const action = target === 1 ? '启用' : '停用'
  await ElMessageBox.confirm(`确定${action}流水线「${row.name}」吗？`, '提示', { type: 'warning' })
    .then(async () => {
      await updatePipelineStatus(row.id, target)
      ElMessage.success(`${action}成功`)
      load()
    })
    .catch(() => undefined)
}

async function remove(row: PipelineListItem) {
  await ElMessageBox.confirm(`确定删除流水线「${row.name}」吗？删除后不可恢复。`, '警告', {
    type: 'warning'
  })
    .then(async () => {
      await deletePipeline(row.id)
      ElMessage.success('删除成功')
      load()
    })
    .catch(() => undefined)
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="名称 / 仓库地址"
          clearable
          style="width: 240px"
          @input="debouncedSearch"
          @clear="search"
        />
        <el-select v-model="filters.status" placeholder="状态" clearable style="width: 140px" @change="search">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <div style="flex: 1" />
        <PermissionButton :roles="['ADMIN', 'DEVELOPER']">
          <el-button type="primary" @click="goCreate">新建流水线</el-button>
        </PermissionButton>
      </div>

      <el-table v-loading="loading" :data="list" border height="calc(100vh - 250px)">
        <el-table-column prop="name" label="名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="pipelineKey" label="标识" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ row.pipelineKey }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="repoType" label="仓库" width="90" />
        <el-table-column label="阶段" min-width="180">
          <template #default="{ row }">
            <el-tag
              v-for="code in enabledStageCodes(row.stageSummary)"
              :key="code"
              size="small"
              type="info"
              class="stage-tag"
            >
              {{ STAGE_NAMES[code] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ownerName" label="负责人" width="110" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近执行" width="110">
          <template #default="{ row }">
            <StatusTag v-if="row.lastExecution" :status="row.lastExecution.status" />
            <span v-else class="text-sub">-</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goEdit(row)">编辑</el-button>
            <PermissionButton :roles="['ADMIN', 'DEVELOPER']">
              <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggleStatus(row)">
                {{ row.status === 1 ? '停用' : '启用' }}
              </el-button>
            </PermissionButton>
            <PermissionButton :roles="['ADMIN']">
              <el-button link type="danger" @click="remove(row)">删除</el-button>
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
  </div>
</template>

<style scoped>
.stage-tag {
  margin-right: 4px;
}
</style>
