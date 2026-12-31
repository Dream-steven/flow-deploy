<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCredential,
  deleteCredential,
  listCredentials,
  testCredential,
  updateCredential,
  updateCredentialStatus
} from '@/api/credential'
import type {
  CredentialListItem,
  CredentialTestResult,
  CredType
} from '@/api/types'
import { usePagination } from '@/composables/usePagination'
import { debounce } from '@/utils/debounce'
import PermissionButton from '@/components/PermissionButton.vue'
import { useUserStore } from '@/stores/user'
import { formatDateTime } from '@/utils/format'

const userStore = useUserStore()
const isAdmin = computed(() => userStore.role === 'ADMIN')

const loading = ref(false)
const list = ref<CredentialListItem[]>([])
const { state: pagination, setTotal } = usePagination()

const CRED_TYPES: CredType[] = [
  'GIT_SSH',
  'GIT_HTTPS',
  'REGISTRY',
  'KUBECONFIG',
  'SSH_HOST',
  'SONAR_TOKEN'
]

const CRED_TYPE_LABEL: Record<CredType, string> = {
  GIT_SSH: 'Git（SSH）',
  GIT_HTTPS: 'Git（HTTPS）',
  REGISTRY: '镜像仓库',
  KUBECONFIG: 'K8s 配置',
  SSH_HOST: 'SSH 主机',
  SONAR_TOKEN: 'Sonar Token'
}

const filters = reactive({
  credType: undefined as string | undefined,
  keyword: ''
})

async function load() {
  loading.value = true
  try {
    const res = await listCredentials({
      page: pagination.page,
      size: pagination.size,
      credType: filters.credType,
      keyword: filters.keyword || undefined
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

// ---------- 新建 ----------
const createVisible = ref(false)
const creating = ref(false)
const createForm = reactive({
  credentialRef: '',
  credType: 'GIT_HTTPS' as CredType,
  username: '',
  secret: ''
})

const REF_PATTERN = /^[a-z]{2,16}:[a-zA-Z0-9._-]{1,64}$/

function openCreate() {
  createForm.credentialRef = ''
  createForm.credType = 'GIT_HTTPS'
  createForm.username = ''
  createForm.secret = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!REF_PATTERN.test(createForm.credentialRef)) {
    ElMessage.warning('引用格式应为 类型前缀:名称，如 git:prod-repo')
    return
  }
  if (!createForm.secret.trim()) {
    ElMessage.warning('请填写凭据内容')
    return
  }
  creating.value = true
  try {
    await createCredential({
      credentialRef: createForm.credentialRef,
      credType: createForm.credType,
      username: createForm.username || undefined,
      secret: createForm.secret
    })
    createVisible.value = false
    ElMessage.success('凭证已创建')
    load()
  } finally {
    creating.value = false
  }
}

// ---------- 编辑 ----------
const editVisible = ref(false)
const editing = ref(false)
const editTarget = ref<CredentialListItem | null>(null)
const editForm = reactive({ username: '', secret: '' })

function openEdit(row: CredentialListItem) {
  editTarget.value = row
  editForm.username = row.username ?? ''
  editForm.secret = ''
  editVisible.value = true
}

async function submitEdit() {
  if (!editTarget.value) return
  editing.value = true
  try {
    await updateCredential(editTarget.value.id, {
      username: editForm.username || undefined,
      secret: editForm.secret || undefined
    })
    editVisible.value = false
    ElMessage.success('凭证已更新')
    load()
  } finally {
    editing.value = false
  }
}

// ---------- 状态 / 测试 / 删除 ----------
async function toggle(row: CredentialListItem) {
  const target = row.enabled === 1 ? 0 : 1
  await updateCredentialStatus(row.id, target)
  ElMessage.success(target === 1 ? '已启用' : '已停用')
  load()
}

const testVisible = ref(false)
const testing = ref(false)
const testTarget = ref<CredentialListItem | null>(null)
const testResult = ref<CredentialTestResult | null>(null)

async function runTest(row: CredentialListItem) {
  testTarget.value = row
  testResult.value = null
  testVisible.value = true
  testing.value = true
  try {
    testResult.value = await testCredential(row.id)
  } finally {
    testing.value = false
  }
}

async function remove(row: CredentialListItem) {
  await ElMessageBox.confirm(
    `确定删除凭证「${row.credentialRef}」吗？仍被流水线引用的凭证请先解除引用。`,
    '警告',
    { type: 'warning' }
  )
    .then(async () => {
      await deleteCredential(row.id)
      ElMessage.success('已删除')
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
          placeholder="引用 / 用户名"
          clearable
          style="width: 220px"
          @input="debouncedSearch"
          @clear="search"
        />
        <el-select v-model="filters.credType" placeholder="凭证类型" clearable style="width: 180px" @change="search">
          <el-option v-for="t in CRED_TYPES" :key="t" :label="CRED_TYPE_LABEL[t]" :value="t" />
        </el-select>
        <div style="flex: 1" />
        <PermissionButton :roles="['ADMIN']">
          <el-button type="primary" @click="openCreate">新建凭证</el-button>
        </PermissionButton>
      </div>

      <el-table v-loading="loading" :data="list" border height="calc(100vh - 250px)">
        <el-table-column label="引用" min-width="180">
          <template #default="{ row }">
            <span class="mono">{{ row.credentialRef }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="140">
          <template #default="{ row }">
            {{ CRED_TYPE_LABEL[row.credType as CredType] || row.credType }}
          </template>
        </el-table-column>
        <el-table-column prop="username" label="用户名" width="140">
          <template #default="{ row }">{{ row.username || '-' }}</template>
        </el-table-column>
        <el-table-column label="指纹" width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono text-sub">{{ row.fingerprint ? row.fingerprint.slice(0, 16) : '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="runTest(row)">测试</el-button>
            <PermissionButton :roles="['ADMIN']">
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link :type="row.enabled === 1 ? 'warning' : 'success'" @click="toggle(row)">
                {{ row.enabled === 1 ? '停用' : '启用' }}
              </el-button>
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

    <el-dialog v-model="createVisible" title="新建凭证" width="520px">
      <el-alert
        type="info"
        :closable="false"
        :show-icon="false"
        title="凭据内容加密存储，列表与详情不会返回明文"
        class="tip"
      />
      <el-form label-width="100px">
        <el-form-item label="凭证类型" required>
          <el-select v-model="createForm.credType" style="width: 100%">
            <el-option v-for="t in CRED_TYPES" :key="t" :label="CRED_TYPE_LABEL[t]" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="引用" required>
          <el-input v-model="createForm.credentialRef" placeholder="如 git:prod-repo、docker:harbor" />
        </el-form-item>
        <el-form-item label="用户名">
          <el-input v-model="createForm.username" placeholder="可选" />
        </el-form-item>
        <el-form-item label="凭据内容" required>
          <el-input
            v-model="createForm.secret"
            type="password"
            show-password
            placeholder="Token / 私钥 / kubeconfig 等"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑凭证" width="520px">
      <el-form label-width="100px">
        <el-form-item label="引用">
          <span class="mono">{{ editTarget?.credentialRef }}</span>
        </el-form-item>
        <el-form-item label="用户名">
          <el-input v-model="editForm.username" placeholder="可选" />
        </el-form-item>
        <el-form-item label="凭据内容">
          <el-input
            v-model="editForm.secret"
            type="password"
            show-password
            placeholder="留空表示不修改"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editing" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="testVisible" title="连通性测试" width="440px">
      <div v-if="testing" class="text-sub">测试中…</div>
      <el-result
        v-else-if="testResult"
        :icon="testResult.success ? 'success' : 'warning'"
        :title="testResult.success ? '连通正常' : '未能连通'"
        :sub-title="`${testResult.detail}（耗时 ${testResult.latencyMs}ms）`"
      />
      <template #footer>
        <el-button @click="testVisible = false">关闭</el-button>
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
.tip {
  margin-bottom: 12px;
}
</style>
