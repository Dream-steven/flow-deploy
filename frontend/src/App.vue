<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { Component } from 'vue'
import {
  Connection,
  Cpu,
  Fold,
  Expand,
  Key,
  List,
  Monitor,
  Odometer,
  Promotion,
  Reading,
  Setting,
  Stamp,
  Tickets,
  Tools,
  User
} from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { wsClient } from '@/ws/stomp'
import { changePassword } from '@/api/auth'
import type { RoleCode } from '@/api/types'

interface MenuItem {
  path: string
  title: string
  icon: Component
  roles?: RoleCode[]
}

const menus: MenuItem[] = [
  { path: '/dashboard', title: '总览', icon: Odometer },
  { path: '/pipelines', title: '流水线', icon: Cpu },
  { path: '/executions', title: '执行记录', icon: List },
  { path: '/approvals', title: '审批中心', icon: Stamp, roles: ['ADMIN', 'APPROVER'] },
  { path: '/releases', title: '版本历史', icon: Tickets },
  { path: '/services', title: '服务运行', icon: Connection },
  { path: '/credentials', title: '凭证管理', icon: Key, roles: ['ADMIN', 'DEVELOPER'] }
]

const settingMenus: MenuItem[] = [
  { path: '/settings/users', title: '用户管理', icon: User, roles: ['ADMIN'] },
  { path: '/settings/envs', title: '环境管理', icon: Monitor, roles: ['ADMIN'] },
  { path: '/settings/configs', title: '平台配置', icon: Tools, roles: ['ADMIN'] },
  { path: '/settings/help', title: '使用说明', icon: Reading }
]

const roleNames: Record<RoleCode, string> = {
  ADMIN: '系统管理员',
  DEVELOPER: '开发者',
  APPROVER: '审批人',
  VIEWER: '只读用户'
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const collapsed = ref(false)

const isPublic = computed(() => !!route.meta.public)

function allowed(item: MenuItem): boolean {
  if (!item.roles || item.roles.length === 0) return true
  const role = userStore.role
  return !!role && item.roles.includes(role)
}

const visibleMenus = computed(() => menus.filter(allowed))
const visibleSettings = computed(() => settingMenus.filter(allowed))

// WS 连接：token 变化时连接/断开
watch(
  () => userStore.token,
  (token) => {
    if (token) {
      wsClient.connect(token)
    } else {
      wsClient.disconnect()
    }
  },
  { immediate: true }
)

// 修改密码
const pwdVisible = ref(false)
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const pwdSubmitting = ref(false)

watch(
  () => userStore.mustChangePassword,
  (val) => {
    if (val) pwdVisible.value = true
  },
  { immediate: true }
)

function openPwd() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdVisible.value = true
}

async function submitPwd() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    ElMessage.warning('请填写完整')
    return
  }
  if (pwdForm.newPassword.length < 8 || !/[a-z]/.test(pwdForm.newPassword) || !/[A-Z]/.test(pwdForm.newPassword) || !/\d/.test(pwdForm.newPassword)) {
    ElMessage.warning('新密码至少 8 位，且包含大小写字母与数字')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  pwdSubmitting.value = true
  try {
    await changePassword(pwdForm.oldPassword, pwdForm.newPassword)
    ElMessage.success('密码已修改，请重新登录')
    pwdVisible.value = false
    await userStore.logout()
    router.push('/login')
  } finally {
    pwdSubmitting.value = false
  }
}

async function handleLogout() {
  await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
    .then(async () => {
      await userStore.logout()
      router.push('/login')
    })
    .catch(() => undefined)
}
</script>

<template>
  <div v-if="isPublic" class="public-layout">
    <router-view />
  </div>
  <el-container v-else class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="sidebar">
      <div class="logo">
        <el-icon class="logo-icon"><Promotion /></el-icon>
        <span v-if="!collapsed" class="logo-text">FlowDeploy</span>
      </div>
      <el-menu
        :default-active="route.path"
        :collapse="collapsed"
        :collapse-transition="false"
        router
        background-color="transparent"
        text-color="#a3a8b8"
        active-text-color="#ffffff"
      >
        <el-menu-item v-for="m in visibleMenus" :key="m.path" :index="m.path">
          <el-icon><component :is="m.icon" /></el-icon>
          <template #title>{{ m.title }}</template>
        </el-menu-item>
        <el-sub-menu v-if="visibleSettings.length > 0" index="settings">
          <template #title>
            <el-icon><Setting /></el-icon>
            <span>系统设置</span>
          </template>
          <el-menu-item v-for="m in visibleSettings" :key="m.path" :index="m.path">
            <el-icon><component :is="m.icon" /></el-icon>
            <template #title>{{ m.title }}</template>
          </el-menu-item>
        </el-sub-menu>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-icon class="collapse-btn" @click="collapsed = !collapsed">
            <Expand v-if="collapsed" />
            <Fold v-else />
          </el-icon>
          <span class="page-title">{{ route.meta.title }}</span>
        </div>
        <el-dropdown trigger="click">
          <span class="user-entry">
            <el-avatar :size="28">{{ userStore.displayName.slice(0, 1) }}</el-avatar>
            <span class="user-name">{{ userStore.displayName }}</span>
            <el-tag size="small" type="info">{{ roleNames[userStore.role ?? 'VIEWER'] }}</el-tag>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="openPwd">修改密码</el-dropdown-item>
              <el-dropdown-item divided @click="handleLogout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>

    <el-dialog
      v-model="pwdVisible"
      :title="userStore.mustChangePassword ? '首次登录请修改密码' : '修改密码'"
      width="440px"
      :close-on-click-modal="false"
      :show-close="!userStore.mustChangePassword"
    >
      <el-form label-width="90px">
        <el-form-item label="原密码">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwdForm.newPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          v-if="!userStore.mustChangePassword"
          @click="pwdVisible = false"
        >
          取消
        </el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="submitPwd">确认修改</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
}
.sidebar {
  background: linear-gradient(180deg, #1a2440 0%, #10172a 100%);
  transition: width 0.2s;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.logo {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 1px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  flex-shrink: 0;
}
.logo-icon {
  font-size: 24px;
  color: #409eff;
  filter: drop-shadow(0 0 6px rgba(64, 158, 255, 0.6));
}
.logo-text {
  background: linear-gradient(90deg, #fff, #9cc8ff);
  -webkit-background-clip: text;
  background-clip: text;
  -webkit-text-fill-color: transparent;
}
.sidebar :deep(.el-menu) {
  border-right: none;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-hover-bg-color: rgba(255, 255, 255, 0.06);
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
}
.header {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}
.collapse-btn {
  cursor: pointer;
  font-size: 18px;
}
.page-title {
  font-size: 16px;
  font-weight: 600;
}
.user-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}
.user-name {
  font-size: 14px;
}
.main {
  padding: 16px;
  overflow: auto;
}
.public-layout {
  height: 100%;
}
</style>
