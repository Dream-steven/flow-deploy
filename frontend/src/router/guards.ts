import type { Router } from 'vue-router'
import { getToken } from '@/api/http'
import { useUserStore } from '@/stores/user'

export function setupGuards(router: Router) {
  router.beforeEach(async (to, _from, next) => {
    document.title = to.meta.title ? `${to.meta.title as string} · FlowDeploy` : 'FlowDeploy'

    // 公开页面（登录 / 403 / 404）
    if (to.meta.public) {
      next()
      return
    }

    // token 校验
    const token = getToken()
    if (!token) {
      next({ path: '/login', query: { redirect: to.fullPath } })
      return
    }

    const userStore = useUserStore()

    // 未加载用户信息则先拉取
    if (!userStore.user) {
      try {
        await userStore.fetchMe()
      } catch {
        userStore.reset()
        next({ path: '/login', query: { redirect: to.fullPath } })
        return
      }
    }

    // 角色校验
    const roles = to.meta.roles as string[] | undefined
    if (roles && roles.length > 0) {
      const role = userStore.role
      if (!role || !roles.includes(role)) {
        next('/403')
        return
      }
    }

    // 强制修改密码拦截
    if (userStore.mustChangePassword && to.path !== '/dashboard') {
      next('/dashboard')
      return
    }

    next()
  })
}
