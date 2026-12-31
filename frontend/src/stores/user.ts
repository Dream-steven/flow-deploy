import { defineStore } from 'pinia'
import * as authApi from '@/api/auth'
import { clearToken, getRefreshToken, getToken, setRefreshToken, setToken } from '@/api/http'
import type { LoginResult, MeResult, RoleCode } from '@/api/types'

interface UserState {
  token: string
  refreshToken: string
  user: MeResult | null
  permissions: string[]
}

export const useUserStore = defineStore('user', {
  state: (): UserState => ({
    token: getToken() ?? '',
    refreshToken: getRefreshToken() ?? '',
    user: null,
    permissions: []
  }),
  getters: {
    isLoggedIn: (state): boolean => !!state.token,
    role: (state): RoleCode | null => state.user?.roleCode ?? null,
    displayName: (state): string => state.user?.displayName ?? state.user?.username ?? '',
    mustChangePassword: (state): boolean => !!state.user?.mustChangePassword,
    hasPermission: (state) => {
      return (perm: string): boolean => {
        if (state.user?.roleCode === 'ADMIN') return true
        return state.permissions.includes(perm) || state.permissions.includes('*')
      }
    }
  },
  actions: {
    applyLogin(res: LoginResult) {
      this.token = res.accessToken
      this.refreshToken = res.refreshToken
      setToken(res.accessToken)
      setRefreshToken(res.refreshToken)
    },
    async login(username: string, password: string) {
      const res = await authApi.login(username, password)
      this.applyLogin(res)
      await this.fetchMe()
      return res
    },
    async fetchMe() {
      const me = await authApi.getMe()
      this.user = me
      this.permissions = me.permissions ?? []
      return me
    },
    async logout() {
      try {
        await authApi.logout()
      } catch {
        // 忽略登出失败
      }
      this.reset()
    },
    reset() {
      this.token = ''
      this.refreshToken = ''
      this.user = null
      this.permissions = []
      clearToken()
    }
  }
})
