<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createUser,
  listUsers,
  resetPassword,
  updateUser,
  updateUserStatus
} from '@/api/user'
import type { RoleCode, UserListItem, UserPatchRequest } from '@/api/types'
import { usePagination } from '@/composables/usePagination'
import { debounce } from '@/utils/debounce'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const list = ref<UserListItem[]>([])
const { state: pagination, setTotal } = usePagination()

const ROLE_LABEL: Record<RoleCode, string> = {
  ADMIN: '系统管理员',
  DEVELOPER: '开发者',
  APPROVER: '审批人',
  VIEWER: '只读用户'
}

const ROLE_OPTIONS: RoleCode[] = ['ADMIN', 'DEVELOPER', 'APPROVER', 'VIEWER']

const filters = reactive({
  keyword: '',
  roleCode: undefined as string | undefined,
  status: undefined as number | undefined
})

async function load() {
  loading.value = true
  try {
    const res = await listUsers({
      page: pagination.page,
      size: pagination.size,
      keyword: filters.keyword || undefined,
      roleCode: filters.roleCode,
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

// ---------- 新建 ----------
const createVisible = ref(false)
const creating = ref(false)
const createForm = reactive({
  username: '',
  displayName: '',
  password: '',
  email: '',
  phone: '',
  roleCode: 'DEVELOPER' as RoleCode
})

function passwordValid(value: string): boolean {
  return value.length >= 8 && /[a-z]/.test(value) && /[A-Z]/.test(value) && /\d/.test(value)
}

function openCreate() {
  createForm.username = ''
  createForm.displayName = ''
  createForm.password = ''
  createForm.email = ''
  createForm.phone = ''
  createForm.roleCode = 'DEVELOPER'
  createVisible.value = true
}

async function submitCreate() {
  if (!/^[a-zA-Z0-9_.-]{3,32}$/.test(createForm.username)) {
    ElMessage.warning('账号需 3-32 位，仅含字母/数字/下划线/点/连字符')
    return
  }
  if (!createForm.displayName.trim()) {
    ElMessage.warning('请填写显示名称')
    return
  }
  if (!passwordValid(createForm.password)) {
    ElMessage.warning('初始密码至少 8 位，且包含大小写字母与数字')
    return
  }
  creating.value = true
  try {
    await createUser({
      username: createForm.username,
      displayName: createForm.displayName,
      password: createForm.password,
      email: createForm.email || undefined,
      phone: createForm.phone || undefined,
      roleCode: createForm.roleCode
    })
    createVisible.value = false
    ElMessage.success('用户已创建')
    load()
  } finally {
    creating.value = false
  }
}

// ---------- 编辑 ----------
const editVisible = ref(false)
const editing = ref(false)
const editTarget = ref<UserListItem | null>(null)
const editForm = reactive({
  displayName: '',
  email: '',
  phone: '',
  roleCode: 'DEVELOPER' as RoleCode
})

function openEdit(row: UserListItem) {
  editTarget.value = row
  editForm.displayName = row.displayName
  editForm.email = row.email ?? ''
  editForm.phone = row.phone ?? ''
  editForm.roleCode = row.roleCode
  editVisible.value = true
}

async function submitEdit() {
  if (!editTarget.value) return
  if (!editForm.displayName.trim()) {
    ElMessage.warning('请填写显示名称')
    return
  }
  editing.value = true
  try {
    const payload: UserPatchRequest = {
      displayName: editForm.displayName,
      email: editForm.email || undefined,
      phone: editForm.phone || undefined,
      roleCode: editForm.roleCode
    }
    await updateUser(editTarget.value.id, payload)
    editVisible.value = false
    ElMessage.success('已保存')
    load()
  } finally {
    editing.value = false
  }
}

// ---------- 状态 ----------
async function toggle(row: UserListItem) {
  const target = row.status === 1 ? 0 : 1
  if (target === 0) {
    await ElMessageBox.confirm(`确定停用账号「${row.username}」吗？`, '提示', { type: 'warning' })
      .then(async () => {
        await updateUserStatus(row.id, 0)
        ElMessage.success('已停用')
        load()
      })
      .catch(() => undefined)
    return
  }
  await updateUserStatus(row.id, 1)
  ElMessage.success('已启用')
  load()
}

// ---------- 重置密码 ----------
const pwdVisible = ref(false)
const pwdTarget = ref<UserListItem | null>(null)
const tempPassword = ref('')

async function doReset(row: UserListItem) {
  await ElMessageBox.confirm(
    `将为「${row.displayName}（${row.username}）」生成临时密码，首次登录需修改密码。`,
    '重置密码',
    { type: 'warning' }
  )
    .then(async () => {
      const res = await resetPassword(row.id)
      pwdTarget.value = row
      tempPassword.value = res.tempPassword
      pwdVisible.value = true
    })
    .catch(() => undefined)
}

async function copyPassword() {
  try {
    await navigator.clipboard.writeText(tempPassword.value)
    ElMessage.success('已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择复制')
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="page-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="账号 / 姓名"
          clearable
          style="width: 220px"
          @input="debouncedSearch"
          @clear="search"
        />
        <el-select v-model="filters.roleCode" placeholder="角色" clearable style="width: 150px" @change="search">
          <el-option v-for="r in ROLE_OPTIONS" :key="r" :label="ROLE_LABEL[r]" :value="r" />
        </el-select>
        <el-select v-model="filters.status" placeholder="状态" clearable style="width: 120px" @change="search">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <div style="flex: 1" />
        <el-button type="primary" @click="openCreate">新建用户</el-button>
      </div>

      <el-table v-loading="loading" :data="list" border height="calc(100vh - 250px)">
        <el-table-column prop="username" label="账号" width="140" />
        <el-table-column prop="displayName" label="姓名" width="130" />
        <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.email || '-' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="130">
          <template #default="{ row }">{{ row.phone || '-' }}</template>
        </el-table-column>
        <el-table-column label="角色" width="120">
          <template #default="{ row }">
            <el-tag size="small" type="info">{{ ROLE_LABEL[row.roleCode as RoleCode] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="160">
          <template #default="{ row }">{{ formatDateTime(row.lastLoginTime) }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="warning" @click="doReset(row)">重置密码</el-button>
            <el-button link :type="row.status === 1 ? 'danger' : 'success'" @click="toggle(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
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

    <el-dialog v-model="createVisible" title="新建用户" width="520px">
      <el-form label-width="100px">
        <el-form-item label="账号" required>
          <el-input v-model="createForm.username" placeholder="3-32 位，字母/数字/下划线/点/连字符" />
        </el-form-item>
        <el-form-item label="姓名" required>
          <el-input v-model="createForm.displayName" />
        </el-form-item>
        <el-form-item label="初始密码" required>
          <el-input v-model="createForm.password" type="password" show-password />
          <div class="text-sub">至少 8 位，包含大小写字母与数字</div>
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="createForm.roleCode" style="width: 100%">
            <el-option v-for="r in ROLE_OPTIONS" :key="r" :label="ROLE_LABEL[r]" :value="r" />
          </el-select>
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="createForm.email" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="createForm.phone" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑用户" width="520px">
      <el-form label-width="100px">
        <el-form-item label="账号">
          <span class="mono">{{ editTarget?.username }}</span>
        </el-form-item>
        <el-form-item label="姓名" required>
          <el-input v-model="editForm.displayName" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="editForm.roleCode" style="width: 100%">
            <el-option v-for="r in ROLE_OPTIONS" :key="r" :label="ROLE_LABEL[r]" :value="r" />
          </el-select>
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="editForm.email" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="editForm.phone" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editing" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pwdVisible" title="临时密码" width="440px">
      <el-alert
        type="success"
        :closable="false"
        show-icon
        title="请将临时密码线下告知用户，该用户首次登录后必须修改密码"
        class="tip"
      />
      <div class="pwd-box mono">{{ tempPassword }}</div>
      <div class="text-sub">账号：{{ pwdTarget?.username }}</div>
      <template #footer>
        <el-button @click="pwdVisible = false">关闭</el-button>
        <el-button type="primary" @click="copyPassword">复制</el-button>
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
.pwd-box {
  font-size: 20px;
  letter-spacing: 2px;
  padding: 14px;
  background: #f5f7fa;
  border-radius: 6px;
  text-align: center;
  margin-bottom: 8px;
}
</style>
