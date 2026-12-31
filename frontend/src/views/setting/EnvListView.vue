<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listEnvs, updateEnv } from '@/api/env'
import type { DeployMode, Env } from '@/api/types'

const loading = ref(false)
const list = ref<Env[]>([])

async function load() {
  loading.value = true
  try {
    list.value = await listEnvs()
  } finally {
    loading.value = false
  }
}

const editVisible = ref(false)
const editing = ref(false)
const editTarget = ref<Env | null>(null)
const editForm = reactive({
  envName: '',
  isProduction: 0,
  deployMode: 'K8S' as DeployMode,
  sortNo: 1,
  enabled: 1,
  remark: ''
})

function openEdit(row: Env) {
  editTarget.value = row
  editForm.envName = row.envName
  editForm.isProduction = row.isProduction
  editForm.deployMode = row.deployMode
  editForm.sortNo = row.sortNo
  editForm.enabled = row.enabled
  editForm.remark = row.remark ?? ''
  editVisible.value = true
}

async function submitEdit() {
  if (!editTarget.value) return
  if (!editForm.envName.trim()) {
    ElMessage.warning('请填写环境名称')
    return
  }
  editing.value = true
  try {
    await updateEnv(editTarget.value.envCode, {
      envName: editForm.envName,
      isProduction: editForm.isProduction,
      deployMode: editForm.deployMode,
      sortNo: editForm.sortNo,
      enabled: editForm.enabled,
      remark: editForm.remark || undefined
    })
    editVisible.value = false
    ElMessage.success('已保存')
    load()
  } finally {
    editing.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <div class="text-sub">
          环境字典为固定枚举（dev / test / staging / prod 等），仅可维护展示与部署属性；生产环境仅允许一个。
        </div>
        <div style="flex: 1" />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table v-loading="loading" :data="list" border>
        <el-table-column label="环境编码" width="140">
          <template #default="{ row }">
            <span class="mono">{{ row.envCode }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="envName" label="环境名称" width="160" />
        <el-table-column label="生产环境" width="110">
          <template #default="{ row }">
            <el-tag :type="row.isProduction === 1 ? 'danger' : 'info'" size="small">
              {{ row.isProduction === 1 ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="部署方式" width="110">
          <template #default="{ row }">{{ row.deployMode }}</template>
        </el-table-column>
        <el-table-column prop="sortNo" label="排序" width="80" />
        <el-table-column label="启用" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="editVisible" title="编辑环境" width="520px">
      <el-form label-width="100px">
        <el-form-item label="环境编码">
          <span class="mono">{{ editTarget?.envCode }}</span>
        </el-form-item>
        <el-form-item label="环境名称" required>
          <el-input v-model="editForm.envName" />
        </el-form-item>
        <el-form-item label="生产环境" class="prod-item">
          <el-switch v-model="editForm.isProduction" :active-value="1" :inactive-value="0" />
          <div class="text-sub prod-tip">标记为生产环境后，部署阶段必须经过审批</div>
        </el-form-item>
        <el-form-item label="部署方式">
          <el-radio-group v-model="editForm.deployMode">
            <el-radio-button value="K8S">K8S</el-radio-button>
            <el-radio-button value="SSH">SSH</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="editForm.sortNo" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="editForm.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="editForm.remark" type="textarea" :rows="2" maxlength="256" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editing" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.prod-item :deep(.el-form-item__content) {
  flex-wrap: wrap;
}
.prod-tip {
  flex-basis: 100%;
  margin-top: 6px;
  line-height: 1.5;
}
</style>
