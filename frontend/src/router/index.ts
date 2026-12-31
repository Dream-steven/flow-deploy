import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { public: true, title: '登录' }
  },
  {
    path: '/',
    redirect: '/dashboard'
  },
  {
    path: '/dashboard',
    name: 'Dashboard',
    component: () => import('@/views/dashboard/DashboardView.vue'),
    meta: { title: '总览' }
  },
  {
    path: '/pipelines',
    name: 'PipelineList',
    component: () => import('@/views/pipeline/PipelineListView.vue'),
    meta: { title: '流水线' }
  },
  {
    path: '/pipelines/new',
    name: 'PipelineCreate',
    component: () => import('@/views/pipeline/PipelineEditView.vue'),
    meta: { title: '新建流水线', roles: ['ADMIN', 'DEVELOPER'], hidden: true }
  },
  {
    path: '/pipelines/:id/edit',
    name: 'PipelineEdit',
    component: () => import('@/views/pipeline/PipelineEditView.vue'),
    meta: { title: '编辑流水线', roles: ['ADMIN', 'DEVELOPER'], hidden: true }
  },
  {
    path: '/executions',
    name: 'ExecutionList',
    component: () => import('@/views/execution/ExecutionListView.vue'),
    meta: { title: '执行记录' }
  },
  {
    path: '/executions/:id',
    name: 'ExecutionDetail',
    component: () => import('@/views/execution/ExecutionDetailView.vue'),
    meta: { title: '执行详情', hidden: true }
  },
  {
    path: '/approvals',
    name: 'ApprovalList',
    component: () => import('@/views/approval/ApprovalListView.vue'),
    meta: { title: '审批中心', roles: ['ADMIN', 'APPROVER'] }
  },
  {
    path: '/approvals/:id',
    name: 'ApprovalDetail',
    component: () => import('@/views/approval/ApprovalDetailView.vue'),
    meta: { title: '审批详情', roles: ['ADMIN', 'APPROVER'], hidden: true }
  },
  {
    path: '/releases',
    name: 'ReleaseList',
    component: () => import('@/views/release/ReleaseListView.vue'),
    meta: { title: '版本历史' }
  },
  {
    path: '/services',
    name: 'ServiceList',
    component: () => import('@/views/service/ServiceListView.vue'),
    meta: { title: '服务运行' }
  },
  {
    path: '/services/:id',
    name: 'ServiceDetail',
    component: () => import('@/views/service/ServiceDetailView.vue'),
    meta: { title: '服务详情', hidden: true }
  },
  {
    path: '/credentials',
    name: 'CredentialList',
    component: () => import('@/views/credential/CredentialListView.vue'),
    meta: { title: '凭证管理', roles: ['ADMIN', 'DEVELOPER'] }
  },
  {
    path: '/settings/users',
    name: 'UserList',
    component: () => import('@/views/setting/UserListView.vue'),
    meta: { title: '用户管理', roles: ['ADMIN'], hidden: true }
  },
  {
    path: '/settings/envs',
    name: 'EnvList',
    component: () => import('@/views/setting/EnvListView.vue'),
    meta: { title: '环境管理', roles: ['ADMIN'], hidden: true }
  },
  {
    path: '/settings/configs',
    name: 'ConfigList',
    component: () => import('@/views/setting/ConfigListView.vue'),
    meta: { title: '平台配置', roles: ['ADMIN'], hidden: true }
  },
  {
    path: '/settings/help',
    name: 'Help',
    component: () => import('@/views/setting/HelpView.vue'),
    meta: { title: '使用说明', hidden: true }
  },
  {
    path: '/403',
    name: 'Forbidden',
    component: () => import('@/views/error/ForbiddenView.vue'),
    meta: { public: true, title: '无权限' }
  },
  {
    path: '/404',
    name: 'NotFound',
    component: () => import('@/views/error/NotFoundView.vue'),
    meta: { public: true, title: '页面不存在' }
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/404'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

export default router
