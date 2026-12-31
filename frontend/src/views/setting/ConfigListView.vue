<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listConfigs, updateConfig } from '@/api/config'
import type { SysConfig } from '@/api/types'
import { formatDateTime } from '@/utils/format'
import { debounce } from '@/utils/debounce'

const loading = ref(false)
const list = ref<SysConfig[]>([])
const keyword = ref('')

const groups = computed(() => {
  const map = new Map<string, SysConfig[]>()
  for (const item of list.value) {
    const prefix = item.configKey.includes('.') ? item.configKey.split('.')[0] : 'other'
    const arr = map.get(prefix) ?? []
    arr.push(item)
    map.set(prefix, arr)
  }
  return Array.from(map.entries()).map(([prefix, items]) => ({ prefix, items }))
})

async function load() {
  loading.value = true
  try {
    list.value = await listConfigs({ keyword: keyword.value || undefined })
  } finally {
    loading.value = false
  }
}

const debouncedLoad = debounce(load, 400)

const editVisible = ref(false)
const saving = ref(false)
const editTarget = ref<SysConfig | null>(null)
const editForm = reactive({ configValue: '' })

function openEdit(row: SysConfig) {
  if (row.editable === 0) {
    ElMessage.warning('该配置项只读，不允许修改')
    return
  }
  editTarget.value = row
  editForm.configValue = row.configValue
  editVisible.value = true
}

const valueHint = computed(() => {
  const target = editTarget.value
  if (!target) return ''
  if (target.valueType === 'JSON') return '请输入合法 JSON，如 [60,300,900] 或 {"a":1}'
  if (target.valueType === 'INT') return '请输入整数'
  if (target.valueType === 'BOOLEAN') return '请输入 true 或 false'
  return ''
})

function validateValue(): string | null {
  const target = editTarget.value
  if (!target) return '未选择配置项'
  const value = editForm.configValue
  if (target.valueType === 'INT' && !/^-?\d+$/.test(value)) return '必须为整数'
  if (target.valueType === 'BOOLEAN' && value !== 'true' && value !== 'false') {
    return '必须为 true 或 false'
  }
  if (target.valueType === 'JSON') {
    try {
      JSON.parse(value)
    } catch {
      return '不是合法的 JSON'
    }
  }
  return null
}

async function save() {
  if (!editTarget.value) return
  const err = validateValue()
  if (err) {
    ElMessage.warning(err)
    return
  }
  saving.value = true
  try {
    await updateConfig(editTarget.value.configKey, editForm.configValue)
    editVisible.value = false
    ElMessage.success('配置已更新并生效')
    load()
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <el-input
          v-model="keyword"
          placeholder="配置键 / 说明"
          clearable
          style="width: 260px"
          @input="debouncedLoad"
          @clear="load"
        />
        <div style="flex: 1" />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="并发上限、超时、日志分片大小、重试间隔等运行参数均以本页配置为准，代码中不保留魔法数字"
        class="tip"
      />

      <div v-loading="loading">
        <div v-for="group in groups" :key="group.prefix" class="config-group">
          <div class="group-title mono">{{ group.prefix }}.*</div>
          <el-table :data="group.items" border size="small">
            <el-table-column label="配置键" min-width="220">
              <template #default="{ row }">
                <span class="mono">{{ row.configKey }}</span>
              </template>
            </el-table-column>
            <el-table-column label="值" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="mono">{{ row.configValue }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="valueType" label="类型" width="90" />
            <el-table-column prop="description" label="说明" min-width="240" show-overflow-tooltip />
            <el-table-column label="可编辑" width="90">
              <template #default="{ row }">
                <el-tag :type="row.editable === 1 ? 'success' : 'info'" size="small">
                  {{ row.editable === 1 ? '可编辑' : '只读' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="更新时间" width="160">
              <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" :disabled="row.editable === 0" @click="openEdit(row)">
                  编辑
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <el-empty v-if="!loading && groups.length === 0" description="没有匹配的配置项" />
      </div>
    </div>

    <el-dialog v-model="editVisible" title="编辑配置" width="520px">
      <el-form label-width="90px">
        <el-form-item label="配置键">
          <span class="mono">{{ editTarget?.configKey }}</span>
        </el-form-item>
        <el-form-item label="说明">
          <span class="text-sub">{{ editTarget?.description }}</span>
        </el-form-item>
        <el-form-item label="类型">
          <el-tag size="small" type="info">{{ editTarget?.valueType }}</el-tag>
        </el-form-item>
        <el-form-item label="值" required>
          <el-input
            v-model="editForm.configValue"
            :type="editTarget && editTarget.valueType === 'JSON' ? 'textarea' : 'text'"
            :rows="4"
          />
          <div v-if="valueHint" class="text-sub">{{ valueHint }}</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.tip {
  margin-bottom: 12px;
}
.config-group {
  margin-bottom: 20px;
}
.group-title {
  font-size: 13px;
  color: #606266;
  margin-bottom: 8px;
}
</style>
